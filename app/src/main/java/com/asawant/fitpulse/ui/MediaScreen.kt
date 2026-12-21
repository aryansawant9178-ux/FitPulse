package com.asawant.fitpulse.ui

import android.Manifest
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.view.KeyEvent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import com.asawant.fitpulse.Alerts
import kotlinx.coroutines.delay

// ---------- Phone-wide music controller ----------

data class NowPlaying(val title: String, val artist: String, val app: String, val art: Bitmap?, val playing: Boolean,
                      val pos: Long, val dur: Long, val controller: MediaController?)

fun listenerEnabled(c: Context) = false

fun readNowPlaying(c: Context): NowPlaying? {
    if (!listenerEnabled(c)) return null
    val msm = c.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    val list = runCatching { msm.getActiveSessions(null) }.getOrNull() ?: return null
    val mc = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list.firstOrNull() ?: return null
    val md = mc.metadata
    val st = mc.playbackState
    var pos = st?.position ?: 0
    if (st?.state == PlaybackState.STATE_PLAYING) pos += ((android.os.SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong()
    val appName = runCatching { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(mc.packageName, 0)).toString() }.getOrDefault(mc.packageName)
    return NowPlaying(
        md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Unknown",
        md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: "",
        appName,
        md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART),
        st?.state == PlaybackState.STATE_PLAYING, pos, md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0, mc
    )
}

fun mediaKey(c: Context, code: Int) {
    val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
}

@Composable
fun PhoneMusicCard(full: Boolean = false) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var np by remember { mutableStateOf<NowPlaying?>(null) }
    var enabled by remember { mutableStateOf(listenerEnabled(ctx)) }
    LaunchedEffect(Unit) { while (true) { enabled = listenerEnabled(ctx); np = readNowPlaying(ctx); delay(1000) } }
    val am = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var vol by remember { mutableFloatStateOf(am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
    val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
    val inf = rememberInfiniteTransition(label = "disc")
    val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(12000, easing = LinearEasing)), label = "spin")

    BouncyCard(Modifier.fillMaxWidth(), color = cs.secondaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val size = if (full) 96.dp else 64.dp
            Box(Modifier.size(size).clip(CircleShape).background(cs.secondary.copy(alpha = 0.3f)).rotate(if (np?.playing == true) spin else 0f),
                contentAlignment = Alignment.Center) {
                np?.art?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    ?: Icon(Icons.Rounded.MusicNote, null, tint = cs.onSecondaryContainer, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(np?.app ?: "Phone music", style = MaterialTheme.typography.labelMedium, color = cs.onSecondaryContainer.copy(alpha = 0.7f))
                Text(np?.title ?: "Control any music app", style = MaterialTheme.typography.titleMedium, color = cs.onSecondaryContainer,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(np?.artist ?: "Controls Spotify, YT Music & more",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSecondaryContainer.copy(alpha = 0.8f), maxLines = 1)
            }
        }
        val n = np
        if (n != null && n.dur > 0) {
            Spacer(Modifier.height(8.dp))
            Slider(n.pos.coerceIn(0, n.dur).toFloat(), { n.controller?.transportControls?.seekTo(it.toLong()) }, valueRange = 0f..n.dur.toFloat())
            Row { Text(fmtTime(n.pos / 1000), style = MaterialTheme.typography.labelSmall); Spacer(Modifier.weight(1f)); Text(fmtTime(n.dur / 1000), style = MaterialTheme.typography.labelSmall) }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton({ n?.controller?.transportControls?.skipToPrevious() ?: mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS); Alerts.tick(ctx) }) {
                Icon(Icons.Rounded.SkipPrevious, "Previous", Modifier.size(32.dp), tint = cs.onSecondaryContainer)
            }
            FilledIconButton({
                val c = n?.controller
                if (c != null) { if (n.playing) c.transportControls.pause() else c.transportControls.play() }
                else mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                Alerts.tick(ctx)
            }, Modifier.size(64.dp)) {
                AnimatedContent(n?.playing == true, label = "pp") { p -> Icon(if (p) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/pause", Modifier.size(34.dp)) }
            }
            IconButton({ n?.controller?.transportControls?.skipToNext() ?: mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_NEXT); Alerts.tick(ctx) }) {
                Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(32.dp), tint = cs.onSecondaryContainer)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.VolumeUp, null, tint = cs.onSecondaryContainer)
            Slider(vol, { vol = it; am.setStreamVolume(AudioManager.STREAM_MUSIC, it.toInt(), 0) }, valueRange = 0f..maxVol, modifier = Modifier.weight(1f).padding(start = 8.dp))
        }
    }
}

// ---------- Built-in local music player ----------

data class Song(val uri: Uri, val title: String, val artist: String, val dur: Long, val albumId: Long)

object LocalPlayer {
    var mp: MediaPlayer? = null
    val current = mutableStateOf<Int>(-1)
    val playing = mutableStateOf(false)
    var songs: List<Song> = emptyList()
    fun play(c: Context, i: Int) {
        if (i !in songs.indices) return
        mp?.release()
        mp = MediaPlayer().apply {
            setDataSource(c, songs[i].uri)
            setOnCompletionListener { play(c, (current.value + 1) % songs.size) }
            prepare(); start()
        }
        current.value = i; playing.value = true
    }
    fun toggle() { mp?.let { if (it.isPlaying) { it.pause(); playing.value = false } else { it.start(); playing.value = true } } }
}

fun loadSongs(c: Context): List<Song> {
    val out = ArrayList<Song>()
    val proj = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.ALBUM_ID)
    runCatching {
        c.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, proj, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null,
            "${MediaStore.Audio.Media.TITLE} ASC")?.use { cur ->
            while (cur.moveToNext()) {
                val id = cur.getLong(0)
                out += Song(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id), cur.getString(1) ?: "Unknown",
                    cur.getString(2) ?: "", cur.getLong(3), cur.getLong(4))
            }
        }
    }
    return out
}

@Composable
fun MusicScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val perm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    var ok by remember { mutableStateOf(has(ctx, perm)) }
    var songs by remember { mutableStateOf(LocalPlayer.songs) }
    LaunchedEffect(ok) { if (ok) { songs = loadSongs(ctx); LocalPlayer.songs = songs } }
    val cur by LocalPlayer.current
    val playing by LocalPlayer.playing
    SubScaffold("Music", back) { p ->
        LazyColumn(contentPadding = PaddingValues(16.dp, p.calculateTopPadding(), 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { SectionTitle("Now playing on your phone") }
            item { PhoneMusicCard(full = true) }
            item { SectionTitle("Your music library") }
            if (!ok) item {
                Box(Modifier.height(380.dp)) {
                    PermissionWall(Icons.Rounded.LibraryMusic, "Music access", "Allow access to play songs stored on your phone.", arrayOf(perm)) { ok = has(ctx, perm) }
                }
            } else if (songs.isEmpty()) item { Text("No songs found on this phone.", color = cs.onSurfaceVariant) }
            itemsIndexed(songs) { i, s ->
                val sel = i == cur
                Surface(shape = MaterialTheme.shapes.medium, color = if (sel) cs.primaryContainer else cs.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().clickable { if (sel) LocalPlayer.toggle() else runCatching { LocalPlayer.play(ctx, i) }; Alerts.tick(ctx) }) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), s.albumId), null,
                            Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(cs.surfaceContainerHighest), contentScale = ContentScale.Crop)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                            Text("${s.artist} • ${fmtTime(s.dur / 1000)}", maxLines = 1, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                        if (sel) Icon(if (playing) Icons.Rounded.GraphicEq else Icons.Rounded.Pause, null, tint = cs.primary)
                    }
                }
            }
        }
    }
}

@Composable
fun MediaScreen(go: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val cur by LocalPlayer.current
    val playing by LocalPlayer.playing
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Media", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(4.dp, 8.dp)) }
        item { PhoneMusicCard() }
        if (cur >= 0 && cur < LocalPlayer.songs.size) item {
            BouncyCard(Modifier.fillMaxWidth(), color = cs.primaryContainer, onClick = { go("music") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LibraryMusic, null, tint = cs.onPrimaryContainer)
                    Spacer(Modifier.width(12.dp))
                    Text(LocalPlayer.songs[cur].title, Modifier.weight(1f), maxLines = 1, color = cs.onPrimaryContainer)
                    IconButton({ LocalPlayer.toggle() }) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = cs.onPrimaryContainer) }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BouncyCard(Modifier.weight(1f).height(160.dp), color = cs.tertiaryContainer, onClick = { go("camera") }) {
                    IconBubble(Icons.Rounded.PhotoCamera, cs.tertiary, cs.onTertiary, 52)
                    Spacer(Modifier.weight(1f))
                    Text("Camera", style = MaterialTheme.typography.titleLarge, color = cs.onTertiaryContainer)
                    Text("Photo & video", color = cs.onTertiaryContainer.copy(alpha = 0.8f))
                }
                BouncyCard(Modifier.weight(1f).height(160.dp), color = cs.primaryContainer, onClick = { go("gallery") }) {
                    IconBubble(Icons.Rounded.PhotoLibrary, cs.primary, cs.onPrimary, 52)
                    Spacer(Modifier.weight(1f))
                    Text("Gallery", style = MaterialTheme.typography.titleLarge, color = cs.onPrimaryContainer)
                    Text("Photos & videos", color = cs.onPrimaryContainer.copy(alpha = 0.8f))
                }
            }
        }
        item {
            BouncyCard(Modifier.fillMaxWidth(), onClick = { go("music") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBubble(Icons.Rounded.QueueMusic, cs.secondaryContainer, cs.onSecondaryContainer)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Music library", style = MaterialTheme.typography.titleMedium)
                        Text("Play songs saved on your phone", color = cs.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.ChevronRight, null)
                }
            }
        }
    }
}

// ---------- Gallery ----------

data class MediaItem(val uri: Uri, val video: Boolean)

fun loadMedia(c: Context): List<MediaItem> {
    val out = ArrayList<Pair<Long, MediaItem>>()
    fun q(base: Uri, video: Boolean) = runCatching {
        c.contentResolver.query(base, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATE_ADDED), null, null,
            "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { cur ->
            while (cur.moveToNext()) out += cur.getLong(1) to MediaItem(ContentUris.withAppendedId(base, cur.getLong(0)), video)
        }
    }
    q(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false)
    q(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true)
    return out.sortedByDescending { it.first }.map { it.second }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val perms = if (Build.VERSION.SDK_INT >= 34) arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        else if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    fun granted() = perms.any { has(ctx, it) }
    var ok by remember { mutableStateOf(granted()) }
    var items by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var filter by remember { mutableIntStateOf(0) }
    var viewer by remember { mutableIntStateOf(-1) }
    LaunchedEffect(ok) { if (ok) items = loadMedia(ctx) }
    val loader = remember { ImageLoader.Builder(ctx).components { add(VideoFrameDecoder.Factory()) }.crossfade(true).build() }
    val shown = when (filter) { 1 -> items.filter { !it.video }; 2 -> items.filter { it.video }; else -> items }

    Box(Modifier.fillMaxSize()) {
        SubScaffold("Gallery", back) { p ->
            if (!ok) { Box(Modifier.padding(top = p.calculateTopPadding())) {
                PermissionWall(Icons.Rounded.PhotoLibrary, "Gallery access", "Allow access to view your photos and videos.", perms) { ok = granted() } }
                return@SubScaffold
            }
            Column(Modifier.padding(top = p.calculateTopPadding())) {
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All (${items.size})", "Photos", "Videos").forEachIndexed { i, n -> FilterChip(filter == i, { filter = i }, { Text(n) }) }
                }
                LazyVerticalGrid(GridCells.Fixed(3), contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(shown) { i, m ->
                        Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(cs.surfaceContainerHigh).clickable { viewer = i }) {
                            AsyncImage(ImageRequest.Builder(ctx).data(m.uri).size(300).build(), null, loader, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            if (m.video) Icon(Icons.Rounded.PlayCircle, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(32.dp))
                        }
                    }
                }
            }
        }
        AnimatedVisibility(viewer >= 0, enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
            val start = viewer.coerceAtLeast(0)
            val pager = rememberPagerState(start) { shown.size }
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                HorizontalPager(pager, Modifier.fillMaxSize()) { pg ->
                    val m = shown[pg]
                    var scale by remember { mutableFloatStateOf(1f) }
                    var off by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
                    val st = rememberTransformableState { z, pan, _ -> scale = (scale * z).coerceIn(1f, 5f); off = if (scale > 1f) off + pan else androidx.compose.ui.geometry.Offset.Zero }
                    Box(Modifier.fillMaxSize().transformable(st, canPan = { scale > 1f })
                        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { scale = if (scale > 1f) 1f else 2.5f; off = androidx.compose.ui.geometry.Offset.Zero }) },
                        contentAlignment = Alignment.Center) {
                        AsyncImage(m.uri, null, loader, Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = off.x; translationY = off.y },
                            contentScale = ContentScale.Fit)
                        if (m.video) FilledIconButton({ ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(m.uri, "video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) },
                            Modifier.size(72.dp)) { Icon(Icons.Rounded.PlayArrow, "Play", Modifier.size(40.dp)) }
                    }
                }
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp)) {
                    IconButton({ viewer = -1 }) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
                    Spacer(Modifier.weight(1f))
                    IconButton({
                        val m = shown.getOrNull(pager.currentPage) ?: return@IconButton
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(if (m.video) "video/*" else "image/*")
                            .putExtra(Intent.EXTRA_STREAM, m.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share"))
                    }) { Icon(Icons.Rounded.Share, "Share", tint = Color.White) }
                }
            }
        }
    }
    androidx.activity.compose.BackHandler(viewer >= 0) { viewer = -1 }
}
