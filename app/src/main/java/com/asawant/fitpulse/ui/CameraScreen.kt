package com.asawant.fitpulse.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.*
import androidx.camera.view.PreviewView
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.asawant.fitpulse.Alerts
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

fun has(c: Context, p: String) = ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED

@Composable
fun PermissionWall(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, body: String, perms: Array<String>, onResult: () -> Unit) {
    val l = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onResult() }
    LaunchedEffect(Unit) { l.launch(perms) }
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        IconBubble(icon, cs.primaryContainer, cs.onPrimaryContainer, 96)
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(body, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Button({ l.launch(perms) }) { Text("Allow") }
    }
}

/** Pixel-style camera: photo + video, zoom chips, flip, flash, timer, grid, tap to focus. */
@SuppressLint("MissingPermission")
@Composable
fun CameraScreen(back: () -> Unit, go: (String) -> Unit) {
    val ctx = LocalContext.current
    var ok by remember { mutableStateOf(has(ctx, Manifest.permission.CAMERA)) }
    if (!ok) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).systemBarsPadding()) {
            PermissionWall(Icons.Rounded.PhotoCamera, "Camera access", "Allow the camera to take photos and videos inside FitPulse.",
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) { ok = has(ctx, Manifest.permission.CAMERA) }
        }
        return
    }
    val owner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    var front by remember { mutableStateOf(false) }
    var mode by remember { mutableIntStateOf(0) }          // 0 photo, 1 video, 2 QR
    val video = mode == 1
    var filter by remember { mutableIntStateOf(0) }
    var qrText by remember { mutableStateOf<String?>(null) }
    val qrExec = remember { Executors.newSingleThreadExecutor() }
    var flash by remember { mutableIntStateOf(0) }       // 0 off 1 auto 2 on
    var timer by remember { mutableIntStateOf(0) }       // 0, 3, 10
    var grid by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var recSecs by remember { mutableIntStateOf(0) }
    var lastUri by remember { mutableStateOf<Uri?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var focus by remember { mutableStateOf<Offset?>(null) }
    var countdown by remember { mutableIntStateOf(0) }
    val shutterFlash = remember { Animatable(0f) }
    val flipRot by animateFloatAsState(if (front) 180f else 0f, tween(450), label = "flip")
    var flashTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(filter) {
        val f = CamFilters[filter].second
        if (f == null) previewView.setLayerType(android.view.View.LAYER_TYPE_NONE, null)
        else previewView.setLayerType(android.view.View.LAYER_TYPE_HARDWARE, android.graphics.Paint().apply { colorFilter = android.graphics.ColorMatrixColorFilter(f) })
    }
    LaunchedEffect(front, mode) {
        val provider = ProcessCameraProvider.getInstance(ctx).get()
        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
        val sel = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        provider.unbindAll()
        runCatching {
            if (mode == 2) {
                val reader = com.google.zxing.MultiFormatReader()
                val an = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                an.setAnalyzer(qrExec) { img ->
                    runCatching {
                        val pl = img.planes[0]; val b = pl.buffer; val d = ByteArray(b.remaining()); b.get(d)
                        val src = com.google.zxing.PlanarYUVLuminanceSource(d, pl.rowStride, img.height, 0, 0, img.width, img.height, false)
                        val r = reader.decodeWithState(com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(src)))
                        ContextCompat.getMainExecutor(ctx).execute { if (qrText != r.text) { qrText = r.text; Alerts.vibrate(ctx, longArrayOf(0, 60)) } }
                    }
                    reader.reset(); img.close()
                }
                imageCapture = null; videoCapture = null
                camera = provider.bindToLifecycle(owner, sel, preview, an)
            } else if (video) {
                val rec = Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.FHD, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD))).build()
                val vc = VideoCapture.withOutput(rec)
                videoCapture = vc; imageCapture = null
                camera = provider.bindToLifecycle(owner, sel, preview, vc)
            } else {
                val ic = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                imageCapture = ic; videoCapture = null
                camera = provider.bindToLifecycle(owner, sel, preview, ic)
            }
        }
        zoom = 1f
    }
    LaunchedEffect(flash, imageCapture) {
        imageCapture?.flashMode = when (flash) { 1 -> ImageCapture.FLASH_MODE_AUTO; 2 -> ImageCapture.FLASH_MODE_ON; else -> ImageCapture.FLASH_MODE_OFF }
        if (video) camera?.cameraControl?.enableTorch(flash == 2)
    }
    LaunchedEffect(recording) { recSecs = 0; while (recording != null) { delay(1000); recSecs++ } }
    LaunchedEffect(focus) { if (focus != null) { delay(1200); focus = null } }
    LaunchedEffect(flashTrigger) { if (flashTrigger > 0) { shutterFlash.snapTo(1f); shutterFlash.animateTo(0f, tween(350)) } }
    DisposableEffect(Unit) { onDispose { recording?.stop(); runCatching { ProcessCameraProvider.getInstance(ctx).get().unbindAll() } } }

    val zr = camera?.cameraInfo?.zoomState?.value
    val minZ = zr?.minZoomRatio ?: 1f; val maxZ = zr?.maxZoomRatio ?: 1f

    fun takePhoto() {
        val ic = imageCapture ?: return
        val name = "FitPulse_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name); put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/FitPulse")
        }
        val out = ImageCapture.OutputFileOptions.Builder(ctx.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv).build()
        flashTrigger++; Alerts.tick(ctx)
        val matrix = CamFilters[filter].second
        if (matrix != null) {
            ic.takePicture(ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val rot = image.imageInfo.rotationDegrees
                    val raw = image.toBitmap(); image.close()
                    Thread {
                        val m = android.graphics.Matrix().apply { postRotate(rot.toFloat()); if (front) postScale(-1f, 1f) }
                        val rotated = android.graphics.Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                        val outBmp = android.graphics.Bitmap.createBitmap(rotated.width, rotated.height, android.graphics.Bitmap.Config.ARGB_8888)
                        android.graphics.Canvas(outBmp).drawBitmap(rotated, 0f, 0f, android.graphics.Paint().apply { colorFilter = android.graphics.ColorMatrixColorFilter(matrix) })
                        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)
                        uri?.let { u -> ctx.contentResolver.openOutputStream(u)?.use { outBmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, it) } }
                        ContextCompat.getMainExecutor(ctx).execute { lastUri = uri }
                    }.start()
                }
                override fun onError(e: ImageCaptureException) {}
            })
            return
        }
        ic.takePicture(out, ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(o: ImageCapture.OutputFileResults) { lastUri = o.savedUri }
            override fun onError(e: ImageCaptureException) {}
        })
    }

    fun toggleVideo() {
        val vc = videoCapture ?: return
        recording?.let { it.stop(); recording = null; Alerts.vibrate(ctx, longArrayOf(0, 60, 60, 60)); return }
        val name = "FitPulse_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name); put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/FitPulse")
        }
        val opts = MediaStoreOutputOptions.Builder(ctx.contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI).setContentValues(cv).build()
        var pending = vc.output.prepareRecording(ctx, opts)
        if (has(ctx, Manifest.permission.RECORD_AUDIO)) pending = pending.withAudioEnabled()
        Alerts.vibrate(ctx, longArrayOf(0, 80))
        recording = pending.start(ContextCompat.getMainExecutor(ctx)) { ev ->
            if (ev is VideoRecordEvent.Finalize && !ev.hasError()) lastUri = ev.outputResults.outputUri
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // Viewfinder with rounded corners like Pixel
        Box(
            Modifier.fillMaxWidth().aspectRatio(3f / 4f).align(Alignment.Center).offset(y = (-40).dp)
                .clip(RoundedCornerShape(24.dp))
                .pointerInput(camera) {
                    detectTransformGestures { _, _, z, _ ->
                        val nz = (zoom * z).coerceIn(minZ, maxZ); zoom = nz; camera?.cameraControl?.setZoomRatio(nz)
                    }
                }
                .pointerInput(camera) {
                    detectTapGestures { pos ->
                        focus = pos
                        val pt = previewView.meteringPointFactory.createPoint(pos.x, pos.y)
                        camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(pt).build())
                    }
                }
        ) {
            AndroidView({ previewView }, Modifier.fillMaxSize())
            if (grid) Canvas(Modifier.fillMaxSize()) {
                val c = Color.White.copy(alpha = 0.45f)
                for (i in 1..2) {
                    drawLine(c, Offset(size.width * i / 3, 0f), Offset(size.width * i / 3, size.height), 1.5f)
                    drawLine(c, Offset(0f, size.height * i / 3), Offset(size.width, size.height * i / 3), 1.5f)
                }
            }
            focus?.let { f ->
                val s = remember(f) { Animatable(1.6f) }
                LaunchedEffect(f) { s.animateTo(1f, spring(0.5f, 300f)) }
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(Color.White, 36.dp.toPx() * s.value, f, style = Stroke(2.dp.toPx()))
                    drawCircle(Color.White, 4.dp.toPx(), f)
                }
            }
            if (countdown > 0) Text("$countdown", Modifier.align(Alignment.Center), color = Color.White, fontSize = 120.sp, fontWeight = FontWeight.Light)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = shutterFlash.value)))
        }

        // Top bar
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CamIcon(Icons.Rounded.Close) { back() }
            Spacer(Modifier.weight(1f))
            AnimatedVisibility(recording != null) {
                Surface(color = Color(0xFFE53935), shape = RoundedCornerShape(50)) {
                    Text("● " + fmtTime(recSecs.toLong()), Modifier.padding(12.dp, 6.dp), color = Color.White)
                }
            }
            Spacer(Modifier.weight(1f))
            CamIcon(when (flash) { 1 -> Icons.Rounded.FlashAuto; 2 -> Icons.Rounded.FlashOn; else -> Icons.Rounded.FlashOff }) { flash = (flash + 1) % 3 }
            if (!video) CamIcon(when (timer) { 3 -> Icons.Rounded.Timer3; 10 -> Icons.Rounded.Timer10; else -> Icons.Rounded.TimerOff }) {
                timer = when (timer) { 0 -> 3; 3 -> 10; else -> 0 }
            }
            CamIcon(if (grid) Icons.Rounded.GridOn else Icons.Rounded.GridOff) { grid = !grid }
        }

        // Bottom controls
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // QR result
            AnimatedVisibility(mode == 2 && qrText != null) {
                val t = qrText ?: ""
                Surface(color = Color(0xFF1F1F1F), shape = RoundedCornerShape(20.dp), modifier = Modifier.padding(16.dp).fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("QR code found", color = Color(0xFFA8C7FA), fontWeight = FontWeight.Medium)
                        Text(t, color = Color.White, maxLines = 4)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (t.startsWith("http")) TextButton({ runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(t))) } }) { Text("Open link") }
                            TextButton({
                                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                                    .setPrimaryClip(android.content.ClipData.newPlainText("QR", t))
                            }) { Text("Copy") }
                            TextButton({ qrText = null }) { Text("Scan again") }
                        }
                    }
                }
            }
            // Filters
            if (mode == 0) androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.padding(bottom = 14.dp)) {
                items(CamFilters.size) { i ->
                    val sel = filter == i
                    Box(Modifier.clip(RoundedCornerShape(50)).background(if (sel) Color.White else Color.White.copy(alpha = 0.12f))
                        .clickable { filter = i; Alerts.tick(ctx) }.padding(14.dp, 7.dp)) {
                        Text(CamFilters[i].first, color = if (sel) Color.Black else Color.White, fontSize = 13.sp)
                    }
                }
            }
            // Zoom chips
            Row(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f)).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(0.5f, 1f, 2f, 5f).filter { it in minZ..maxZ.coerceAtLeast(1f) }.forEach { z ->
                    val sel = kotlin.math.abs(zoom - z) < 0.25f || (z == 1f && zoom < 1.5f && zoom >= 0.9f)
                    val sz by animateFloatAsState(if (sel) 1f else 0.82f, label = "z")
                    Box(Modifier.size(42.dp).scale(sz).clip(CircleShape).background(if (sel) Color.White.copy(alpha = 0.3f) else Color.Transparent)
                        .clickable { zoom = z; camera?.cameraControl?.setZoomRatio(z); Alerts.tick(ctx) }, contentAlignment = Alignment.Center) {
                        Text(if (sel && kotlin.math.abs(zoom - z) > 0.05f) "%.1fx".format(zoom) else if (z < 1) ".5x" else "${z.toInt()}x",
                            color = if (sel) Color(0xFFFFE082) else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            // Mode switch
            Row(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f)).padding(4.dp)) {
                listOf(0 to "Photo", 1 to "Video", 2 to "QR scan").forEach { (v, n) ->
                    val sel = mode == v
                    Box(Modifier.clip(RoundedCornerShape(50)).background(if (sel) Color(0xFFD3E3FD) else Color.Transparent)
                        .clickable(enabled = recording == null) { mode = v; qrText = null }.padding(18.dp, 8.dp)) {
                        Text(n, color = if (sel) Color(0xFF041E49) else Color.White, fontWeight = FontWeight.Medium)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                // Thumbnail
                Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f)).border(2.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                    .clickable { go("gallery") }, contentAlignment = Alignment.Center) {
                    AnimatedContent(lastUri, label = "thumb", transitionSpec = { scaleIn() + fadeIn() togetherWith fadeOut() }) { u ->
                        if (u != null) AsyncImage(u, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Icon(Icons.Rounded.PhotoLibrary, null, tint = Color.White)
                    }
                }
                Spacer(Modifier.weight(1f))
                Shutter(video, recording != null) {
                    if (mode == 2) { qrText = null }
                    else if (video) toggleVideo()
                    else if (timer == 0) takePhoto()
                    else if (countdown == 0) countdown = timer
                }
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f))
                    .clickable(enabled = recording == null) { front = !front; Alerts.tick(ctx) }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Cached, "Flip", tint = Color.White, modifier = Modifier.size(30.dp).rotate(flipRot))
                }
            }
        }
    }
    LaunchedEffect(countdown) {
        if (countdown > 0) { Alerts.tick(ctx); delay(1000); countdown--; if (countdown == 0) takePhoto() }
    }
}

@Composable
private fun CamIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    IconButton(onClick) { Icon(icon, null, tint = Color.White) }
}

@Composable
private fun Shutter(video: Boolean, recording: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.85f else 1f, spring(0.4f, 600f), label = "sh")
    val inner by animateFloatAsState(if (recording) 0.45f else 1f, spring(0.6f), label = "in")
    val corner by animateIntAsState(if (recording) 25 else 50, label = "c")
    Box(Modifier.size(84.dp).scale(s).border(4.dp, Color.White, CircleShape).padding(8.dp)
        .clickable(src, null, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize(inner).clip(RoundedCornerShape(corner)).background(if (video) Color(0xFFE53935) else Color.White))
    }
}

// ---------------- Heart rate via camera (PPG) ----------------

@Composable
fun HeartRateScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val cs = MaterialTheme.colorScheme
    var ok by remember { mutableStateOf(has(ctx, Manifest.permission.CAMERA)) }
    var measuring by remember { mutableStateOf(false) }
    val samples = remember { mutableStateListOf<Float>() }
    var bpm by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    var fingerOn by remember { mutableStateOf(false) }
    val times = remember { ArrayList<Long>() }
    val vals = remember { ArrayList<Float>() }
    val exec = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(measuring, ok) {
        if (!measuring || !ok) return@DisposableEffect onDispose {}
        val provider = ProcessCameraProvider.getInstance(ctx).get()
        times.clear(); vals.clear(); samples.clear(); bpm = 0
        val start = System.currentTimeMillis()
        val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        analysis.setAnalyzer(exec) { img ->
            val buf = img.planes[0].buffer
            val data = ByteArray(buf.remaining()); buf.get(data)
            var sum = 0L; var i = 0
            while (i < data.size) { sum += (data[i].toInt() and 0xFF); i += 16 }
            val avg = sum / (data.size / 16f)
            val now = System.currentTimeMillis()
            img.close()
            ContextCompat.getMainExecutor(ctx).execute {
                fingerOn = avg in 40f..230f
                times.add(now); vals.add(avg)
                samples.add(avg); if (samples.size > 150) samples.removeAt(0)
                val t = (now - start) / 20000f
                progress = t.coerceAtMost(1f)
                if (vals.size > 60) bpm = estimateBpm(times, vals)
                if (t >= 1f) { measuring = false; Alerts.vibrate(ctx, longArrayOf(0, 150, 100, 150)) }
            }
        }
        val cam = runCatching { provider.unbindAll(); provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, analysis) }.getOrNull()
        cam?.cameraControl?.enableTorch(true)
        onDispose { cam?.cameraControl?.enableTorch(false); provider.unbindAll() }
    }

    SubScaffold("Heart rate", back) { p ->
        if (!ok) { Box(Modifier.padding(top = p.calculateTopPadding())) {
            PermissionWall(Icons.Rounded.MonitorHeart, "Camera needed", "Your pulse is read by the camera and flashlight through your fingertip.",
                arrayOf(Manifest.permission.CAMERA)) { ok = has(ctx, Manifest.permission.CAMERA) } }
            return@SubScaffold
        }
        Column(Modifier.fillMaxSize().padding(top = p.calculateTopPadding()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val inf = rememberInfiniteTransition(label = "hb")
            val beat by inf.animateFloat(1f, 1.15f, infiniteRepeatable(tween(if (bpm > 0) 60000 / bpm / 2 else 500), RepeatMode.Reverse), label = "b")
            Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator({ progress }, Modifier.fillMaxSize(), strokeWidth = 10.dp, strokeCap = StrokeCap.Round, trackColor = cs.surfaceContainerHighest, color = Color(0xFFE53935))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Favorite, null, tint = Color(0xFFE53935), modifier = Modifier.size(48.dp).scale(if (measuring) beat else 1f))
                    Text(if (bpm > 0) "$bpm" else "--", style = BigNumber)
                    Text("BPM", color = cs.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(20.dp))
            Canvas(Modifier.fillMaxWidth().height(100.dp).clip(MaterialTheme.shapes.medium).background(cs.surfaceContainer)) {
                if (samples.size > 2) {
                    val mn = samples.min(); val mx = samples.max().coerceAtLeast(mn + 0.5f)
                    val path = Path()
                    samples.forEachIndexed { i, v ->
                        val x = i / 150f * size.width; val y = size.height - (v - mn) / (mx - mn) * size.height * 0.8f - size.height * 0.1f
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, Color(0xFFE53935), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                when { !measuring && bpm > 0 -> "Result: $bpm BPM. Normal resting rate is 60–100."
                    measuring && !fingerOn -> "Cover the back camera and flash fully with your fingertip"
                    measuring -> "Hold still… measuring"
                    else -> "Gently place your fingertip over the back camera and flashlight, then press start." },
                textAlign = TextAlign.Center, color = cs.onSurfaceVariant
            )
            Spacer(Modifier.weight(1f))
            Text("Estimate only — not a medical device.", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Button({ measuring = !measuring }, Modifier.fillMaxWidth().height(60.dp)) { Text(if (measuring) "Stop" else "Start measuring") }
        }
    }
}

/** Counts pulse peaks in a brightness signal (detrended with a moving average). */
fun estimateBpm(t: List<Long>, v: List<Float>): Int {
    val n = v.size; if (n < 30) return 0
    val win = 15
    val d = FloatArray(n) { i ->
        var s = 0f; var c = 0
        for (j in (i - win).coerceAtLeast(0)..(i + win).coerceAtMost(n - 1)) { s += v[j]; c++ }
        v[i] - s / c
    }
    // smooth
    val sm = FloatArray(n) { i -> (d[(i - 1).coerceAtLeast(0)] + d[i] + d[(i + 1).coerceAtMost(n - 1)]) / 3f }
    val peaks = ArrayList<Long>()
    for (i in 2 until n - 2) {
        if (sm[i] > 0 && sm[i] > sm[i - 1] && sm[i] >= sm[i + 1] && sm[i] > sm[i - 2] && sm[i] >= sm[i + 2]) {
            if (peaks.isEmpty() || t[i] - peaks.last() > 330) peaks.add(t[i])
        }
    }
    if (peaks.size < 3) return 0
    val intervals = peaks.zipWithNext { a, b -> (b - a).toFloat() }.sorted()
    val med = intervals[intervals.size / 2]
    val bpm = (60000f / med).toInt()
    return if (bpm in 40..200) bpm else 0
}


/** Name to colour matrix (null = no filter). */
val CamFilters: List<Pair<String, FloatArray?>> = listOf(
    "Normal" to null,
    "Vivid" to android.graphics.ColorMatrix().apply { setSaturation(1.6f) }.array,
    "Mono" to android.graphics.ColorMatrix().apply { setSaturation(0f) }.array,
    "Sepia" to floatArrayOf(0.393f, 0.769f, 0.189f, 0f, 0f, 0.349f, 0.686f, 0.168f, 0f, 0f, 0.272f, 0.534f, 0.131f, 0f, 0f, 0f, 0f, 0f, 1f, 0f),
    "Cool" to floatArrayOf(0.9f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1.2f, 0f, 15f, 0f, 0f, 0f, 1f, 0f),
    "Warm" to floatArrayOf(1.2f, 0f, 0f, 0f, 15f, 0f, 1.05f, 0f, 0f, 5f, 0f, 0f, 0.85f, 0f, 0f, 0f, 0f, 0f, 1f, 0f),
    "Fade" to floatArrayOf(0.8f, 0f, 0f, 0f, 40f, 0f, 0.8f, 0f, 0f, 40f, 0f, 0f, 0.8f, 0f, 40f, 0f, 0f, 0f, 1f, 0f),
    "Noir" to android.graphics.ColorMatrix().apply { setSaturation(0f); postConcat(android.graphics.ColorMatrix(floatArrayOf(1.5f, 0f, 0f, 0f, -60f, 0f, 1.5f, 0f, 0f, -60f, 0f, 0f, 1.5f, 0f, -60f, 0f, 0f, 0f, 1f, 0f))) }.array,
)
