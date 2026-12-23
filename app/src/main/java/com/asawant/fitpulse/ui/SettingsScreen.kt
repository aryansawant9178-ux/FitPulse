package com.asawant.fitpulse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.asawant.fitpulse.Alerts
import com.asawant.fitpulse.Burst
import com.asawant.fitpulse.Settings
import com.asawant.fitpulse.StepRepo
import com.asawant.fitpulse.StepService
import com.asawant.fitpulse.Share

@SuppressLint("BatteryLife")
@Composable
fun SettingsScreen(go: (String) -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var confirmReset by remember { mutableStateOf(false) }
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
    var unrestricted by remember { mutableStateOf(pm.isIgnoringBatteryOptimizations(ctx.packageName)) }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 32.dp)) {
        item { Text("Settings", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(4.dp, 8.dp)) }

        item { SectionTitle("Look & feel") }
        item {
            Group {
                Text("Theme", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("System", "Light", "Dark").forEachIndexed { i, n ->
                        SegmentedButton(Settings.themeMode == i, { Settings.themeMode = i }, SegmentedButtonDefaults.itemShape(i, 3)) { Text(n) }
                    }
                }
                if (Build.VERSION.SDK_INT >= 31) SwitchRow(Icons.Rounded.Palette, "Wallpaper colours (Material You)", "Match your phone's colours", Settings.dynamicColor) { Settings.dynamicColor = it }
                if (!Settings.dynamicColor || Build.VERSION.SDK_INT < 31) {
                    Text("Accent colour", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(Seeds) { i, (_, c) ->
                            val sel = Settings.seedIndex == i
                            Box(Modifier.size(48.dp).clip(CircleShape).background(c)
                                .border(if (sel) 3.dp else 0.dp, cs.onSurface, CircleShape)
                                .clickable { Settings.seedIndex = i }, contentAlignment = Alignment.Center) {
                                if (sel) Icon(Icons.Rounded.Check, null, tint = androidx.compose.ui.graphics.Color.White)
                            }
                        }
                    }
                }
                SwitchRow(Icons.Rounded.DarkMode, "Pure black (AMOLED)", "Deeper blacks in dark theme", Settings.amoled) { Settings.amoled = it }
                SwitchRow(Icons.Rounded.Animation, "Smooth animations", "Transitions, bounces and ring effects", Settings.animations) { Settings.animations = it }
                SwitchRow(Icons.Rounded.TouchApp, "Haptic touch feedback", "Small vibration when you tap", Settings.hapticTouch) { Settings.hapticTouch = it }
                var name by remember { mutableStateOf(Settings.userName) }
                OutlinedTextField(name, { name = it; Settings.userName = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Your name") }, singleLine = true)
            }
        }

        item { SectionTitle("Step counting") }
        item {
            Group {
                SwitchRow(Icons.Rounded.DirectionsWalk, "Count steps in background", "Runs all day, even when the app is closed", Settings.countingEnabled) {
                    Settings.countingEnabled = it; if (it) StepService.start(ctx) else StepService.stop(ctx)
                }
                SliderRow("Daily goal", "%,d steps".format(Settings.dailyGoal), Settings.dailyGoal.toFloat(), 1000f..30000f) { Settings.dailyGoal = (it / 500).toInt() * 500 }
                SliderRow("Milestone every", "%,d steps".format(Settings.milestoneEvery), Settings.milestoneEvery.toFloat(), 250f..5000f) { Settings.milestoneEvery = (it / 250).toInt() * 250 }
                SliderRow("Motion sensitivity (phones without step sensor)", listOf("", "Low", "Medium", "High")[Settings.sensitivity], Settings.sensitivity.toFloat(), 1f..3f, 1) { Settings.sensitivity = it.toInt() }
                ListRow(Icons.Rounded.BatteryChargingFull, "Allow unrestricted battery",
                    if (unrestricted) "Done ✓ — counting won't be stopped" else "Recommended so Android doesn't stop counting") {
                    runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))) }
                    unrestricted = pm.isIgnoringBatteryOptimizations(ctx.packageName)
                }
                ListRow(Icons.Rounded.RestartAlt, "Reset today's steps", "Sets today back to 0") { confirmReset = true }
            }
        }

        item { SectionTitle("Milestone alerts") }
        item {
            Group {
                SwitchRow(Icons.Rounded.Vibration, "Vibrate", "On milestones, goals and workouts", Settings.vibrate) { Settings.vibrate = it }
                SliderRow("Vibration strength", listOf("", "Soft", "Medium", "Strong")[Settings.vibeStrength], Settings.vibeStrength.toFloat(), 1f..3f, 1) { Settings.vibeStrength = it.toInt() }
                SwitchRow(Icons.Rounded.FlashlightOn, "Blink flashlight", "Flash blinks when you hit a milestone", Settings.torchBlink) { Settings.torchBlink = it }
                SliderRow("Blinks", "${Settings.blinkCount}x", Settings.blinkCount.toFloat(), 1f..10f, 8) { Settings.blinkCount = it.toInt() }
                SwitchRow(Icons.Rounded.Celebration, "Screen celebration", "Colour pulse when the app is open", Settings.screenFlash) { Settings.screenFlash = it }
                SwitchRow(Icons.Rounded.Notifications, "Milestone notifications", null, Settings.notifyMilestone) { Settings.notifyMilestone = it }
                SwitchRow(Icons.Rounded.EmojiEvents, "Goal notification", null, Settings.notifyGoal) { Settings.notifyGoal = it }
                FilledTonalButton({ Alerts.celebrate(ctx, Burst(Settings.milestoneEvery, false)); StepRepo.events.tryEmit(Burst(Settings.milestoneEvery, false)) },
                    Modifier.fillMaxWidth().padding(top = 8.dp)) { Icon(Icons.Rounded.PlayArrow, null); Text(" Test milestone alert") }
            }
        }

        item { SectionTitle("Smart extras") }
        item {
            Group {
                SwitchRow(Icons.Rounded.RecordVoiceOver, "Voice coach", "Speaks milestones, km splits & workout cues", Settings.voiceCoach) { Settings.voiceCoach = it }
                SwitchRow(Icons.Rounded.QueueMusic, "Workout music", "Auto-play your favourite songs when a workout starts", Settings.workoutMusic) { Settings.workoutMusic = it }
                ListRow(Icons.Rounded.Widgets, "Home Screen widget", "Long-press your home screen → Widgets → FitPulse") {}
                ListRow(Icons.Rounded.ToggleOn, "Quick Settings tile", "Pull down quick settings → edit ✏️ → drag in \"FitPulse steps\"") {}
                ListRow(Icons.Rounded.Alarm, "Reminders", "Medicine, workout, water & sleep reminders") { go("reminders") }
                ListRow(Icons.Rounded.FileDownload, "Export my data (CSV)", "Steps, weight, sleep, food & GPS walks") { Share.exportCsv(ctx) }
            }
        }

        item { SectionTitle("Reminders") }
        item {
            Group {
                SwitchRow(Icons.Rounded.Chair, "Move reminders", "If you sit still too long (9am–9pm)", Settings.inactivityAlert) { Settings.inactivityAlert = it }
                SliderRow("Remind after", "${Settings.inactivityMinutes} min", Settings.inactivityMinutes.toFloat(), 30f..180f) { Settings.inactivityMinutes = (it / 15).toInt() * 15 }
                SwitchRow(Icons.Rounded.WaterDrop, "Water reminders", "Every ${Settings.waterIntervalMin} min until goal", Settings.waterReminder) { Settings.waterReminder = it }
            }
        }

        item { SectionTitle("Body & units") }
        item {
            Group {
                SliderRow("Height", "${Settings.heightCm.toInt()} cm", Settings.heightCm, 120f..220f) { Settings.heightCm = it.toInt().toFloat() }
                SliderRow("Weight", "${Settings.weightKg.toInt()} kg", Settings.weightKg, 30f..160f) { Settings.weightKg = it.toInt().toFloat() }
                SwitchRow(Icons.Rounded.Straighten, "Auto stride length", "Calculated from height (${(Settings.heightCm * 0.415f).toInt()} cm)", Settings.strideAuto) { Settings.strideAuto = it }
                if (!Settings.strideAuto) SliderRow("Stride", "${Settings.strideCm.toInt()} cm", Settings.strideCm, 40f..120f) { Settings.strideCm = it.toInt().toFloat() }
                SwitchRow(Icons.Rounded.Public, "Use kilometres", "Off = miles", Settings.useKm) { Settings.useKm = it }
            }
        }

        item { SectionTitle("More") }
        item {
            Group {
                ListRow(Icons.Rounded.Sensors, "Body sensors", "See all your phone's sensors live") { go("sensors") }
                ListRow(Icons.Rounded.Notifications, "System notification settings", null) {
                    ctx.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                }
                ListRow(Icons.Rounded.Info, "FitPulse 2.0", "Made for ${Settings.userName.ifBlank { "you" }} • Material You design") {}
            }
        }
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        confirmButton = { TextButton({ StepRepo.resetToday(); confirmReset = false }) { Text("Reset") } },
        dismissButton = { TextButton({ confirmReset = false }) { Text("Cancel") } },
        title = { Text("Reset today's steps?") }, text = { Text("Today's count goes back to 0. History isn't affected.") },
        icon = { Icon(Icons.Rounded.RestartAlt, null) }
    )
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp), content = content)
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val bg by animateColorAsState(if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest, label = "c")
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { onChange(!checked); if (Settings.hapticTouch) Alerts.tick(ctx) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(22.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Switch(checked, { onChange(it); if (Settings.hapticTouch) Alerts.tick(ctx) },
            thumbContent = { if (checked) Icon(Icons.Rounded.Check, null, Modifier.size(SwitchDefaults.IconSize)) })
    }
}

@Composable
private fun SliderRow(title: String, value: String, v: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0, onChange: (Float) -> Unit) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Row { Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); Text(value, color = MaterialTheme.colorScheme.primary) }
        Slider(v, onChange, valueRange = range, steps = steps)
    }
}

@Composable
private fun ListRow(icon: ImageVector, title: String, sub: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
