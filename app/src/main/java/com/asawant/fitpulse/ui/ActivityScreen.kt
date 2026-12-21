package com.asawant.fitpulse.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.asawant.fitpulse.*
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun hasLocation(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

@SuppressLint("MissingPermission")
@Composable
fun ActivityScreen() {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var granted by remember { mutableStateOf(hasLocation(ctx)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted = hasLocation(ctx) }
    val running by Tracking.running.collectAsStateWithLifecycle()
    val paused by Tracking.paused.collectAsStateWithLifecycle()
    val pts by Tracking.points.collectAsStateWithLifecycle()
    val dist by Tracking.distance.collectAsStateWithLifecycle()
    val speed by Tracking.speedKmh.collectAsStateWithLifecycle()
    val maxS by Tracking.maxKmh.collectAsStateWithLifecycle()
    val secs by Tracking.elapsed.collectAsStateWithLifecycle()
    val cur by Tracking.current.collectAsStateWithLifecycle()
    val steps by StepRepo.today.collectAsStateWithLifecycle()
    val s0 by Tracking.stepsAtStart.collectAsStateWithLifecycle()
    val dark = when (Settings.themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }

    // When not recording, still show the user's location on the map
    DisposableEffect(granted) {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val l = android.location.LocationListener { Tracking.current.value = it }
        if (granted) {
            runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }
                .getOrNull()?.let { if (Tracking.current.value == null) Tracking.current.value = it }
            runCatching { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 2f, l) }
            runCatching { lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5000L, 10f, l) }
        }
        onDispose { runCatching { lm.removeUpdates(l) } }
    }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("Activity", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(4.dp, 8.dp)) }
        if (!granted) item {
            BouncyCard(Modifier.fillMaxWidth(), color = cs.primaryContainer) {
                Icon(Icons.Rounded.LocationOn, null, tint = cs.onPrimaryContainer, modifier = Modifier.size(40.dp))
                Spacer(Modifier.height(8.dp))
                Text("Turn on location", style = MaterialTheme.typography.titleLarge, color = cs.onPrimaryContainer)
                Text("FitPulse uses GPS to map your walks and runs and measure your speed and distance.", color = cs.onPrimaryContainer)
                Spacer(Modifier.height(12.dp))
                Button({ launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }) {
                    Text("Allow location")
                }
            }
        } else {
            item {
                Box(Modifier.fillMaxWidth().height(340.dp).clip(RoundedCornerShape(28.dp))) {
                    OsmMap(pts, cur?.let { GeoPt(it.latitude, it.longitude) }, dark, cs.primary.toArgb())
                    cur?.let {
                        Surface(Modifier.align(Alignment.TopStart).padding(12.dp), shape = RoundedCornerShape(16.dp),
                            color = cs.surface.copy(alpha = 0.9f)) {
                            Text("📍 %.5f, %.5f  ±%dm".format(it.latitude, it.longitude, it.accuracy.toInt()),
                                Modifier.padding(10.dp, 6.dp), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    SmallFloatingActionButton(onClick = {
                        cur?.let { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${it.latitude},${it.longitude}?q=${it.latitude},${it.longitude}"))) }
                    }, modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)) { Icon(Icons.Rounded.OpenInNew, "Open in Maps") }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Stat(Modifier.weight(1f), Icons.Rounded.Speed, "%.1f".format(if (Settings.useKm) speed else speed / 1.609f),
                        if (Settings.useKm) "km/h now" else "mph now", cs.primaryContainer, cs.onPrimaryContainer)
                    Stat(Modifier.weight(1f), Icons.Rounded.Straighten, fmtDist(dist), "Distance", cs.secondaryContainer, cs.onSecondaryContainer)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Stat(Modifier.weight(1f), Icons.Rounded.Timer, fmtTime(secs), "Time", cs.tertiaryContainer, cs.onTertiaryContainer)
                    val pace = if (dist > 50) secs / (dist / 1000f) else 0f
                    Stat(Modifier.weight(1f), Icons.Rounded.DirectionsRun,
                        if (pace > 0) "%d:%02d".format((pace / 60).toInt(), (pace % 60).toInt()) else "--:--", "Pace /km",
                        cs.surfaceContainerHigh, cs.onSurface)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Stat(Modifier.weight(1f), Icons.Rounded.Bolt, "%.1f".format(maxS), "Top km/h", cs.surfaceContainerHigh, cs.onSurface)
                    Stat(Modifier.weight(1f), Icons.Rounded.DirectionsWalk, if (running) "%,d".format(steps - s0) else "0", "Steps this walk",
                        cs.surfaceContainerHigh, cs.onSurface)
                }
            }
            item {
                AnimatedContent(running, label = "btn") { r ->
                    if (!r) Button(onClick = {
                        if (Build.VERSION.SDK_INT >= 33 && !Alerts.canNotify(ctx)) Unit
                        TrackingService.start(ctx); Alerts.vibrate(ctx, longArrayOf(0, 80))
                    }, modifier = Modifier.fillMaxWidth().height(64.dp), shape = RoundedCornerShape(32.dp)) {
                        Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(8.dp))
                        Text("Start tracking", style = MaterialTheme.typography.titleMedium)
                    } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FilledTonalButton(onClick = { Tracking.paused.value = !paused }, Modifier.weight(1f).height(64.dp),
                            shape = RoundedCornerShape(32.dp)) {
                            Icon(if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, null); Spacer(Modifier.width(8.dp))
                            Text(if (paused) "Resume" else "Pause")
                        }
                        Button(onClick = { TrackingService.stop(ctx); Alerts.vibrate(ctx, longArrayOf(0, 80, 60, 80)) },
                            Modifier.weight(1f).height(64.dp), shape = RoundedCornerShape(32.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError)) {
                            Icon(Icons.Rounded.Stop, null); Spacer(Modifier.width(8.dp)); Text("Finish")
                        }
                    }
                }
            }
            val sessions = StepRepo.sessions().reversed()
            if (sessions.isNotEmpty()) {
                item { SectionTitle("Past workouts") }
                items(sessions.take(15)) { s ->
                    val t = s.getOrNull(0)?.toLongOrNull() ?: 0
                    val m = s.getOrNull(1)?.toFloatOrNull() ?: 0f
                    val sec = s.getOrNull(2)?.toLongOrNull() ?: 0
                    Surface(shape = MaterialTheme.shapes.medium, color = cs.surfaceContainer) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconBubble(Icons.Rounded.Route, cs.primaryContainer, cs.onPrimaryContainer, 40)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(SimpleDateFormat("EEE, d MMM • h:mm a", Locale.getDefault()).format(Date(t)), style = MaterialTheme.typography.titleSmall)
                                Text("${fmtDist(m)} • ${fmtTime(sec)} • top ${s.getOrNull(3)} km/h", color = cs.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OsmMap(pts: List<GeoPt>, cur: GeoPt?, dark: Boolean, lineColor: Int) {
    val ctx = LocalContext.current
    var centred by remember { mutableStateOf(false) }
    val map = remember {
        Configuration.getInstance().userAgentValue = ctx.packageName
        Configuration.getInstance().osmdroidBasePath = ctx.cacheDir
        Configuration.getInstance().osmdroidTileCache = java.io.File(ctx.cacheDir, "tiles")
        MapView(ctx).apply {
            setTileSourceFactory()
            setMultiTouchControls(true)
            zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(16.5)
        }
    }
    val line = remember { Polyline(map).apply { outlinePaint.strokeWidth = 14f; outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND } }
    val marker = remember { Marker(map).apply { setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER); title = "You" } }
    DisposableEffect(Unit) {
        map.overlays.add(line); map.overlays.add(marker); map.onResume()
        onDispose { map.onPause(); map.onDetach() }
    }
    AndroidView({ map }, Modifier.fillMaxSize()) { m ->
        m.overlayManager.tilesOverlay.setColorFilter(if (dark) TilesOverlay.INVERT_COLORS else null)
        line.outlinePaint.color = lineColor
        line.setPoints(pts.map { GeoPoint(it.lat, it.lon) })
        cur?.let {
            val gp = GeoPoint(it.lat, it.lon)
            marker.position = gp
            if (!centred || Tracking.running.value) { m.controller.animateTo(gp); centred = true }
        }
        m.invalidate()
    }
}

private fun MapView.setTileSourceFactory() { setTileSource(TileSourceFactory.MAPNIK) }
