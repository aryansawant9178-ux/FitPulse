package com.asawant.fitpulse.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.text.KeyboardOptions
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.asawant.fitpulse.*
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.Executors

// ---------------- Gamification cards (used on Today) ----------------

@Composable
fun LevelCard(go: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val xp by Gamify.xp
    val lvl = Gamify.level(xp)
    val lo = Gamify.xpFor(lvl); val hi = Gamify.xpFor(lvl + 1)
    val prog by animateFloatAsState(((xp - lo) / (hi - lo).toFloat()).coerceIn(0f, 1f), tween(900), label = "xp")
    val inf = rememberInfiniteTransition(label = "av")
    val bob by inf.animateFloat(0f, -8f, infiniteRepeatable(tween(900, easing = EaseInOutSine), RepeatMode.Reverse), label = "b")
    BouncyCard(Modifier.fillMaxWidth(), color = cs.tertiaryContainer, onClick = { go("badges") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Gamify.avatar(lvl), fontSize = 52.sp, modifier = Modifier.offset(y = if (Settings.animations) bob.dp else 0.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Level $lvl", style = MaterialTheme.typography.titleLarge, color = cs.onTertiaryContainer)
                Text("$xp XP • ${hi - xp} to level ${lvl + 1}", color = cs.onTertiaryContainer.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator({ prog }, Modifier.fillMaxWidth().height(8.dp), color = cs.tertiary,
                    trackColor = cs.onTertiaryContainer.copy(alpha = 0.15f), strokeCap = StrokeCap.Round)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = cs.onTertiaryContainer)
        }
    }
}

@Composable
fun ChallengeCard() {
    val cs = MaterialTheme.colorScheme
    val ch = Challenges.today()
    val done by Challenges.doneState
    val s by StepRepo.today.collectAsStateWithLifecycle()
    BouncyCard(Modifier.fillMaxWidth(), color = if (done) cs.primary else cs.surfaceContainerHigh) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (done) "✅" else ch.emoji, fontSize = 34.sp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Daily challenge", style = MaterialTheme.typography.labelLarge, color = if (done) cs.onPrimary.copy(alpha = .8f) else cs.primary)
                Text(ch.text, style = MaterialTheme.typography.titleMedium, color = if (done) cs.onPrimary else cs.onSurface)
                Text(if (done) "Completed! +150 XP" else "Reward: +150 XP",
                    style = MaterialTheme.typography.bodySmall, color = if (done) cs.onPrimary.copy(alpha = .8f) else cs.onSurfaceVariant)
            }
        }
        if (!done && ch.kind.startsWith("steps")) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator({ (s / ch.target.toFloat()).coerceAtMost(1f) }, Modifier.fillMaxWidth().height(8.dp), strokeCap = StrokeCap.Round)
        }
    }
}

@Composable
fun BadgePopup() {
    val b by Gamify.newBadge
    b?.let { badge ->
        AlertDialog(onDismissRequest = { Gamify.newBadge.value = null },
            confirmButton = { TextButton({ Gamify.newBadge.value = null }) { Text("Awesome!") } },
            icon = { Text(badge.emoji, fontSize = 56.sp) },
            title = { Text("Badge unlocked!") },
            text = { Text("${badge.title}\n${badge.desc}\n+100 XP", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) })
    }
}

@Composable
fun BadgesScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val v by Logs.version
    val xp by Gamify.xp
    SubScaffold("Achievements", back) { p ->
        LazyVerticalGrid(GridCells.Fixed(3), contentPadding = PaddingValues(16.dp, p.calculateTopPadding(), 16.dp, 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(3) }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Text(Gamify.avatar(), fontSize = 80.sp)
                    Text("Level ${Gamify.level(xp)} • $xp XP", style = MaterialTheme.typography.titleLarge)
                    Text("Avatars: " + Gamify.avatars.joinToString(" "), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
                    Text("Earn XP: 1 per 100 steps, workouts, GPS walks, challenges & badges", style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
            items(Gamify.badges) { b ->
                val got = remember(v) { Gamify.has(ctx, b.id) }
                Surface(shape = MaterialTheme.shapes.medium, color = if (got) cs.primaryContainer else cs.surfaceContainer) {
                    Column(Modifier.padding(12.dp).fillMaxWidth().alpha(if (got) 1f else 0.45f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (got) b.emoji else "🔒", fontSize = 34.sp)
                        Text(b.title, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 1)
                        Text(b.desc, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, color = cs.onSurfaceVariant, maxLines = 2)
                    }
                }
            }
        }
    }
}

// ---------------- Sleep ----------------

fun pickTime(c: Context, initial: String, onPick: (String) -> Unit) {
    val p = initial.split(":")
    TimePickerDialog(c, { _, h, m -> onPick("%02d:%02d".format(h, m)) }, p.getOrNull(0)?.toIntOrNull() ?: 22, p.getOrNull(1)?.toIntOrNull() ?: 0, false).show()
}

@Composable
fun SleepScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val v by Logs.version
    val logs = remember(v) { Logs.list(ctx, Logs.SLEEP) }
    var bed by remember { mutableStateOf("23:00") }
    var wake by remember { mutableStateOf("06:30") }
    var quality by remember { mutableIntStateOf(3) }
    val hours = run {
        val b = LocalTime.parse(bed); val w = LocalTime.parse(wake)
        var m = ChronoUnit.MINUTES.between(b, w); if (m < 0) m += 24 * 60; m / 60f
    }
    SubScaffold("Sleep", back) { p ->
        LazyColumn(contentPadding = PaddingValues(16.dp, p.calculateTopPadding(), 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                BouncyCard(Modifier.fillMaxWidth(), color = Color(0xFF3949AB).copy(alpha = .25f)) {
                    Text("Last night", style = MaterialTheme.typography.labelLarge)
                    Text("%.1f h".format(hours), style = BigNumber, color = if (hours >= 7) Color(0xFF66BB6A) else Color(0xFFFFA726))
                    Text(if (hours >= 7) "Great — 7 to 9 hours is ideal 😴" else "Try to get at least 7 hours", color = cs.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton({ pickTime(ctx, bed) { bed = it } }, Modifier.weight(1f)) { Icon(Icons.Rounded.Bedtime, null); Text("  Bed $bed") }
                        OutlinedButton({ pickTime(ctx, wake) { wake = it } }, Modifier.weight(1f)) { Icon(Icons.Rounded.WbSunny, null); Text("  Wake $wake") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Quality: " + "⭐".repeat(quality))
                    Slider(quality.toFloat(), { quality = it.toInt() }, valueRange = 1f..5f, steps = 3)
                    Button({
                        Logs.add(ctx, Logs.SLEEP, JSONObject().put("date", Logs.today()).put("bed", bed).put("wake", wake).put("hours", hours.toDouble()).put("quality", quality))
                        Gamify.addXp(ctx, 20); if (hours >= 8) Gamify.award(ctx, "sleep")
                    }, Modifier.fillMaxWidth()) { Text("Save sleep") }
                }
            }
            if (logs.isNotEmpty()) item {
                BouncyCard(Modifier.fillMaxWidth()) {
                    Text("Last 7 nights", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    MiniBars(logs.takeLast(7).map { it.optDouble("hours").toFloat() }, 10f, Color(0xFF7986CB))
                    Text("Average %.1f h".format(logs.takeLast(7).map { it.optDouble("hours") }.average()), color = cs.onSurfaceVariant)
                }
            }
            itemsIndexed(logs.reversed()) { i, o ->
                LogRow("😴", "${o.optString("date")} • %.1f h".format(o.optDouble("hours")), "${o.optString("bed")} → ${o.optString("wake")}  " + "⭐".repeat(o.optInt("quality"))) {
                    Logs.removeAt(ctx, Logs.SLEEP, logs.size - 1 - i)
                }
            }
        }
    }
}

@Composable
fun MiniBars(values: List<Float>, max: Float, color: Color) {
    val cs = MaterialTheme.colorScheme
    val grow = remember { Animatable(0f) }
    LaunchedEffect(values) { grow.snapTo(0f); grow.animateTo(1f, tween(700, easing = EaseOutBack)) }
    Canvas(Modifier.fillMaxWidth().height(100.dp)) {
        val n = values.size.coerceAtLeast(1); val bw = size.width / n * 0.55f
        values.forEachIndexed { i, v ->
            val x = size.width / n * i + (size.width / n - bw) / 2
            val h = (v / max).coerceIn(0f, 1f) * size.height * grow.value
            drawRoundRect(cs.surfaceContainerHighest, Offset(x, 0f), androidx.compose.ui.geometry.Size(bw, size.height), androidx.compose.ui.geometry.CornerRadius(bw / 2))
            drawRoundRect(color, Offset(x, size.height - h), androidx.compose.ui.geometry.Size(bw, h.coerceAtLeast(bw)), androidx.compose.ui.geometry.CornerRadius(bw / 2))
        }
    }
}

@Composable
fun LogRow(emoji: String, title: String, sub: String, onDelete: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.medium, color = cs.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 26.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            IconButton(onDelete) { Icon(Icons.Rounded.DeleteOutline, "Delete", tint = cs.onSurfaceVariant) }
        }
    }
}

// ---------------- Food / calories ----------------

val QuickFoods = listOf("Idli (2)" to 120, "Dosa" to 170, "Poha" to 250, "Chapati" to 100, "Rice (1 cup)" to 200, "Dal (1 bowl)" to 150,
    "Fish curry" to 250, "Egg (boiled)" to 78, "Banana" to 105, "Apple" to 95, "Milk (1 glass)" to 120, "Tea with sugar" to 60,
    "Samosa" to 260, "Vada pav" to 290, "Sandwich" to 300, "Pizza slice" to 285, "Biryani (1 plate)" to 500, "Chocolate bar" to 230)

@Composable
fun FoodScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val v by Logs.version
    val all = remember(v) { Logs.list(ctx, Logs.FOOD) }
    val todayList = all.withIndex().filter { it.value.optString("date") == Logs.today() }
    val eaten = todayList.sumOf { it.value.optInt("kcal") }
    val burned = caloriesFor(StepRepo.today.value).toInt()
    val bmr = (10 * Settings.weightKg + 6.25f * Settings.heightCm - 5 * Settings.age + 5).toInt()
    var name by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf("") }
    var meal by remember { mutableIntStateOf(0) }
    val meals = listOf("Breakfast", "Lunch", "Snack", "Dinner")
    fun add(n: String, k: Int) {
        Logs.add(ctx, Logs.FOOD, JSONObject().put("date", Logs.today()).put("name", n).put("kcal", k).put("meal", meals[meal]))
        Gamify.addXp(ctx, 5); Challenges.check(ctx)
    }
    SubScaffold("Food & calories", back) { p ->
        LazyColumn(contentPadding = PaddingValues(16.dp, p.calculateTopPadding(), 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                BouncyCard(Modifier.fillMaxWidth(), color = cs.surfaceContainerLow) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(130.dp), contentAlignment = Alignment.Center) {
                            val pr by animateFloatAsState((eaten / Settings.foodGoal.toFloat()).coerceAtMost(1f), tween(800), label = "f")
                            CircularProgressIndicator({ pr }, Modifier.fillMaxSize(), strokeWidth = 12.dp, strokeCap = StrokeCap.Round,
                                color = if (eaten > Settings.foodGoal) cs.error else cs.primary, trackColor = cs.surfaceContainerHighest)
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("$eaten", style = MaterialTheme.typography.headlineMedium); Text("kcal eaten", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text("Goal ${Settings.foodGoal} kcal", style = MaterialTheme.typography.titleSmall)
                            Text("🔥 Walking burned $burned", color = cs.onSurfaceVariant)
                            Text("🧍 Body uses ~$bmr at rest", color = cs.onSurfaceVariant)
                            Text("${(Settings.foodGoal - eaten + burned)} kcal left", color = cs.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                    Slider(Settings.foodGoal.toFloat(), { Settings.foodGoal = (it / 50).toInt() * 50 }, valueRange = 1200f..4000f)
                }
            }
            item {
                BouncyCard(Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { meals.forEachIndexed { i, m -> FilterChip(meal == i, { meal = i }, { Text(m, fontSize = 12.sp) }) } }
                    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Food") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(kcal, { kcal = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("kcal") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        Spacer(Modifier.width(8.dp))
                        Button({ if (name.isNotBlank() && kcal.isNotBlank()) { add(name, kcal.toInt()); name = ""; kcal = "" } }) { Text("Add") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Quick add", style = MaterialTheme.typography.labelLarge, color = cs.primary)
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(QuickFoods) { (n, k) -> AssistChip({ add(n, k) }, { Text("$n · $k") }) }
                    }
                }
            }
            items(todayList.reversed()) { (idx, o) ->
                LogRow("🍽️", "${o.optString("name")} • ${o.optInt("kcal")} kcal", o.optString("meal")) { Logs.removeAt(ctx, Logs.FOOD, idx) }
            }
        }
    }
}

// ---------------- Weight ----------------

@Composable
fun WeightScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val v by Logs.version
    val logs = remember(v) { Logs.list(ctx, Logs.WEIGHT) }
    var kg by remember { mutableFloatStateOf(Settings.weightKg) }
    SubScaffold("Weight", back) { p ->
        LazyColumn(contentPadding = PaddingValues(16.dp, p.calculateTopPadding(), 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                BouncyCard(Modifier.fillMaxWidth(), color = cs.surfaceContainerLow) {
                    Text("Today's weight", color = cs.onSurfaceVariant)
                    Text("%.1f kg".format(kg), style = BigNumber)
                    Slider(kg, { kg = (it * 2).toInt() / 2f }, valueRange = 30f..160f)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton({ kg -= 0.5f }) { Text("−0.5") }
                        FilledTonalButton({ kg += 0.5f }) { Text("+0.5") }
                        Spacer(Modifier.weight(1f))
                        Button({
                            Logs.add(ctx, Logs.WEIGHT, JSONObject().put("date", Logs.today()).put("kg", kg.toDouble()))
                            Settings.weightKg = kg; Gamify.addXp(ctx, 10)
                        }) { Text("Save") }
                    }
                }
            }
            if (logs.size >= 2) item {
                BouncyCard(Modifier.fillMaxWidth()) {
                    val vals = logs.takeLast(30).map { it.optDouble("kg").toFloat() }
                    val change = vals.last() - vals.first()
                    Text("Trend", style = MaterialTheme.typography.titleMedium)
                    Text((if (change >= 0) "▲ +" else "▼ ") + "%.1f kg over ${vals.size} entries".format(change), color = cs.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    LineChart(vals, cs.primary)
                }
            }
            itemsIndexed(logs.reversed()) { i, o ->
                LogRow("⚖️", "%.1f kg".format(o.optDouble("kg")), o.optString("date")) { Logs.removeAt(ctx, Logs.WEIGHT, logs.size - 1 - i) }
            }
        }
    }
}

@Composable
fun LineChart(vals: List<Float>, color: Color) {
    val prog = remember { Animatable(0f) }
    LaunchedEffect(vals) { prog.snapTo(0f); prog.animateTo(1f, tween(900)) }
    Canvas(Modifier.fillMaxWidth().height(140.dp)) {
        val mn = vals.min() - 1; val mx = vals.max() + 1
        val path = Path()
        val n = (vals.size * prog.value).toInt().coerceAtLeast(1)
        vals.take(n).forEachIndexed { i, v ->
            val x = if (vals.size == 1) 0f else i / (vals.size - 1f) * size.width
            val y = size.height - (v - mn) / (mx - mn) * size.height
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            drawCircle(color, 6f, Offset(x, y))
        }
        drawPath(path, color, style = Stroke(5f, cap = StrokeCap.Round))
    }
}

// ---------------- Reminders ----------------

@Composable
fun RemindersScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val v by Logs.version
    val list = remember(v) { Logs.list(ctx, Logs.REMIND) }
    var title by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("08:00") }
    var kind by remember { mutableIntStateOf(0) }
    val kinds = listOf("medicine" to "💊", "workout" to "💪", "water" to "💧", "sleep" to "😴", "other" to "⏰")
    SubScaffold("Reminders", back) { p ->
        LazyColumn(contentPadding = PaddingValues(16.dp, p.calculateTopPadding(), 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                BouncyCard(Modifier.fillMaxWidth()) {
                    Text("New daily reminder", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        kinds.forEachIndexed { i, (_, e) -> FilterChip(kind == i, { kind = i }, { Text(e, fontSize = 18.sp) }) }
                    }
                    OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("What to remind you about") }, singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton({ pickTime(ctx, time) { time = it } }) { Icon(Icons.Rounded.Schedule, null); Text("  $time") }
                        Spacer(Modifier.weight(1f))
                        Button({
                            if (title.isNotBlank()) {
                                Logs.add(ctx, Logs.REMIND, JSONObject().put("title", title).put("time", time).put("on", true).put("kind", kinds[kind].first))
                                title = ""
                            }
                        }) { Text("Add") }
                    }
                    Text("Works while step counting is on.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            itemsIndexed(list) { i, r ->
                val e = kinds.firstOrNull { it.first == r.optString("kind") }?.second ?: "⏰"
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(e, fontSize = 26.sp); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.optString("title"), style = MaterialTheme.typography.titleSmall)
                            Text("Every day at ${r.optString("time")}", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(r.optBoolean("on", true), { on -> Logs.save(ctx, Logs.REMIND, list.mapIndexed { j, o -> if (j == i) JSONObject(o.toString()).put("on", on) else o }) })
                        IconButton({ Logs.removeAt(ctx, Logs.REMIND, i) }) { Icon(Icons.Rounded.DeleteOutline, "Delete") }
                    }
                }
            }
        }
    }
}

// ---------------- QR scanner (shared) ----------------

@Composable
fun QrScanner(modifier: Modifier, onResult: (String) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val pv = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val exec = remember { Executors.newSingleThreadExecutor() }
    var found by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val provider = ProcessCameraProvider.getInstance(ctx).get()
        val reader = MultiFormatReader()
        val preview = Preview.Builder().build().also { it.surfaceProvider = pv.surfaceProvider }
        val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        analysis.setAnalyzer(exec) { img ->
            if (!found) runCatching {
                val plane = img.planes[0]; val buf = plane.buffer
                val data = ByteArray(buf.remaining()); buf.get(data)
                val src = PlanarYUVLuminanceSource(data, plane.rowStride, img.height, 0, 0, img.width, img.height, false)
                val res = reader.decodeWithState(BinaryBitmap(HybridBinarizer(src)))
                found = true
                ContextCompat.getMainExecutor(ctx).execute { Alerts.vibrate(ctx, longArrayOf(0, 80)); onResult(res.text) }
            }
            reader.reset(); img.close()
        }
        runCatching { provider.unbindAll(); provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis) }
        onDispose { runCatching { provider.unbindAll() } }
    }
    val inf = rememberInfiniteTransition(label = "scan")
    val line by inf.animateFloat(0.1f, 0.9f, infiniteRepeatable(tween(1600, easing = EaseInOutSine), RepeatMode.Reverse), label = "l")
    Box(modifier.clip(RoundedCornerShape(24.dp))) {
        AndroidView({ pv }, Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            val s = size.minDimension * 0.65f; val l = (size.width - s) / 2; val t = (size.height - s) / 2
            drawRoundRect(Color.White, Offset(l, t), androidx.compose.ui.geometry.Size(s, s), androidx.compose.ui.geometry.CornerRadius(32f), style = Stroke(6f))
            drawLine(Color(0xFFA8C7FA), Offset(l + 20, t + s * line), Offset(l + s - 20, t + s * line), 5f)
        }
    }
}

// ---------------- Friends leaderboard via QR ----------------

@Composable
fun LeaderboardScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val v by Logs.version
    val friends = remember(v) { Logs.list(ctx, Logs.FRIENDS) }
    var tab by remember { mutableIntStateOf(0) }
    var camOk by remember { mutableStateOf(has(ctx, Manifest.permission.CAMERA)) }
    val week = StepRepo.lastDays(7).sumOf { it.second }
    val best = StepRepo.lastDays(30).maxOf { it.second }
    val myCode = remember(week) {
        JSONObject().put("fp", 1).put("name", Settings.userName).put("week", week).put("best", best).put("level", Gamify.level()).put("date", Logs.today()).toString()
    }
    val qr = remember(myCode) { Qr.bitmap(myCode, 600) }
    val board = (friends.map { Triple(it.optString("name"), it.optInt("week"), it.optInt("level")) } + Triple("${Settings.userName} (you)", week, Gamify.level()))
        .sortedByDescending { it.second }
    SubScaffold("Friends leaderboard", back) { p ->
        Column(Modifier.fillMaxSize().padding(top = p.calculateTopPadding())) {
            TabRow(tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text("Leaderboard") })
                Tab(tab == 1, { tab = 1 }, text = { Text("My code") })
                Tab(tab == 2, { tab = 2 }, text = { Text("Scan friend") })
            }
            AnimatedContent(tab, label = "tab") { t ->
                when (t) {
                    0 -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { Text("Weekly steps • swap QR codes with friends to compare", color = cs.onSurfaceVariant) }
                        itemsIndexed(board) { i, (n, w, l) ->
                            val medal = when (i) { 0 -> "🥇"; 1 -> "🥈"; 2 -> "🥉"; else -> "#${i + 1}" }
                            Surface(shape = MaterialTheme.shapes.medium, color = if (n.endsWith("(you)")) cs.primaryContainer else cs.surfaceContainer) {
                                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(medal, fontSize = 24.sp, modifier = Modifier.width(48.dp))
                                    Text(Gamify.avatar(l), fontSize = 26.sp); Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) { Text(n, style = MaterialTheme.typography.titleSmall); Text("Level $l", style = MaterialTheme.typography.bodySmall) }
                                    Text("%,d".format(w), fontWeight = FontWeight.Bold, color = cs.primary)
                                }
                            }
                        }
                        if (friends.isNotEmpty()) item {
                            TextButton({ Logs.save(ctx, Logs.FRIENDS, emptyList()) }) { Text("Clear friends") }
                        }
                    }
                    1 -> Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Let a friend scan this in their FitPulse app", textAlign = TextAlign.Center, color = cs.onSurfaceVariant)
                        Spacer(Modifier.height(16.dp))
                        Image(qr.asImageBitmap(), "My QR", Modifier.size(280.dp).clip(RoundedCornerShape(24.dp)).background(Color.White).padding(12.dp))
                        Spacer(Modifier.height(16.dp))
                        Text("${Gamify.avatar()} ${Settings.userName}", style = MaterialTheme.typography.titleLarge)
                        Text("%,d steps this week".format(week), color = cs.primary)
                    }
                    else -> Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (!camOk) PermissionWall(Icons.Rounded.QrCodeScanner, "Camera needed", "To scan your friend's code.", arrayOf(Manifest.permission.CAMERA)) { camOk = has(ctx, Manifest.permission.CAMERA) }
                        else {
                            var msg by remember { mutableStateOf("Point at your friend's FitPulse code") }
                            QrScanner(Modifier.fillMaxWidth().aspectRatio(1f)) { text ->
                                val o = runCatching { JSONObject(text) }.getOrNull()
                                if (o != null && o.has("fp")) {
                                    val others = Logs.list(ctx, Logs.FRIENDS).filter { it.optString("name") != o.optString("name") }
                                    Logs.save(ctx, Logs.FRIENDS, others + o)
                                    msg = "Added ${o.optString("name")}! 🎉"; tab = 0
                                } else msg = "That's not a FitPulse code"
                            }
                            Spacer(Modifier.height(12.dp)); Text(msg)
                        }
                    }
                }
            }
        }
    }
}

// ---------------- Jump game (accelerometer) ----------------

@Composable
fun JumpGameScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val sm = remember { ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    var jumps by remember { mutableIntStateOf(0) }
    var left by remember { mutableIntStateOf(30) }
    var state by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(Settings.sp.getInt("jumpBest", 0)) }
    val pop = remember { Animatable(1f) }
    LaunchedEffect(jumps) { if (jumps > 0) { pop.snapTo(1.3f); pop.animateTo(1f, spring(0.35f, 500f)) } }
    DisposableEffect(state) {
        if (state != 1) return@DisposableEffect onDispose {}
        var air = false; var last = 0L
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val g = kotlin.math.sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2])
                val t = System.currentTimeMillis()
                if (!air && g < 4f) air = true                          // free-fall while in the air
                else if (air && g > 14f && t - last > 350) { air = false; last = t; jumps++; Alerts.tick(ctx) }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm.registerListener(l, sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER), SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm.unregisterListener(l) }
    }
    LaunchedEffect(state) {
        if (state == 1) {
            while (left > 0) { delay(1000); left-- }
            state = 2; Alerts.vibrate(ctx, longArrayOf(0, 300, 100, 300))
            Gamify.addXp(ctx, jumps); if (jumps >= 30) Gamify.award(ctx, "jump"); Challenges.markProgress(ctx, "jump", jumps)
            if (jumps > best) { best = jumps; Settings.sp.edit().putInt("jumpBest", jumps).apply() }
            Coach.say(ctx, "Time! You did $jumps jumps.")
        }
    }
    SubScaffold("Jump game", back) { p ->
        Column(Modifier.fillMaxSize().padding(top = p.calculateTopPadding()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Hold your phone tightly and jump! The phone's motion sensor counts every jump for 30 seconds.", textAlign = TextAlign.Center, color = cs.onSurfaceVariant)
            Text("Best: $best jumps 🏆", style = MaterialTheme.typography.titleMedium, color = cs.primary, modifier = Modifier.padding(12.dp))
            Spacer(Modifier.weight(1f))
            Text("🦘", fontSize = 90.sp, modifier = Modifier.scale(pop.value))
            Text("$jumps", style = BigNumber)
            Text(when (state) { 0 -> "Ready?"; 1 -> "${left}s left — keep jumping!"; else -> "Done! +$jumps XP" }, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            Button({ jumps = 0; left = 30; state = 1; Coach.say(ctx, "Go!") }, Modifier.fillMaxWidth().height(60.dp), enabled = state != 1) {
                Text(if (state == 2) "Play again" else "Start", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
