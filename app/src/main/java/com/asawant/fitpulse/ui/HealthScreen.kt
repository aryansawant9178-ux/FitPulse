package com.asawant.fitpulse.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.asawant.fitpulse.Alerts
import com.asawant.fitpulse.Settings
import com.asawant.fitpulse.StepRepo
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

data class HealthTool(val icon: ImageVector, val title: String, val sub: String, val route: String)

@Composable
fun HealthScreen(go: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val tools = listOf(
        HealthTool(Icons.Rounded.FitnessCenter, "Workouts", "Guided plans with how-to", "workouts"),
        HealthTool(Icons.Rounded.MonitorHeart, "Heart rate", "Finger on camera", "heart"),
        HealthTool(Icons.Rounded.SelfImprovement, "Breathing", "Calm in 2 minutes", "breathe"),
        HealthTool(Icons.Rounded.WaterDrop, "Water", "Hydration tracker", "water"),
        HealthTool(Icons.Rounded.Bedtime, "Sleep", "Bedtime log & trends", "sleep"),
        HealthTool(Icons.Rounded.Restaurant, "Food", "Calories eaten vs burned", "food"),
        HealthTool(Icons.Rounded.MonitorWeight, "Weight", "Log & trend chart", "weight"),
        HealthTool(Icons.Rounded.Alarm, "Reminders", "Medicine, workout & more", "reminders"),
        HealthTool(Icons.Rounded.EmojiEvents, "Achievements", "Badges, XP & avatar", "badges"),
        HealthTool(Icons.Rounded.Leaderboard, "Friends", "QR leaderboard", "friends"),
        HealthTool(Icons.Rounded.SportsGymnastics, "Jump game", "Jump with your phone", "jump"),
        HealthTool(Icons.Rounded.MonitorWeight, "BMI & body", "BMI, BMR, ideal weight", "bmi"),
        HealthTool(Icons.Rounded.Sensors, "Body sensors", "Live phone sensors", "sensors"),
        HealthTool(Icons.Rounded.TouchApp, "Touch test", "Tap speed & reflex", "tap"),
        HealthTool(Icons.Rounded.Lightbulb, "Suggestions", "How to improve", "tips"),
        HealthTool(Icons.Rounded.BarChart, "History", "30-day steps", "history"),
    )
    LazyVerticalGrid(
        GridCells.Fixed(2), Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(2) }) {
            Text("Health", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(4.dp, 8.dp))
        }
        items(tools) { t ->
            BouncyCard(Modifier.fillMaxWidth().height(150.dp), color = cs.surfaceContainer, onClick = { go(t.route) }) {
                IconBubble(t.icon, cs.secondaryContainer, cs.onSecondaryContainer, 48)
                Spacer(Modifier.weight(1f))
                Text(t.title, style = MaterialTheme.typography.titleMedium)
                Text(t.sub, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
    }
}

// ---------------- Workouts ----------------

data class Exercise(val name: String, val seconds: Int, val how: List<String>, val muscles: String)
data class Workout(val name: String, val level: String, val icon: ImageVector, val desc: String, val items: List<Exercise>)

val Workouts = listOf(
    Workout("Morning wake-up", "Beginner", Icons.Rounded.WbSunny, "Gentle mobility to start the day", listOf(
        Exercise("Neck rolls", 30, listOf("Stand tall, shoulders relaxed", "Slowly roll your head in a circle", "Switch direction halfway"), "Neck"),
        Exercise("Arm circles", 30, listOf("Arms straight out to the sides", "Make small circles, growing bigger", "Reverse after 15 seconds"), "Shoulders"),
        Exercise("Hip circles", 30, listOf("Hands on hips, feet shoulder-width", "Circle your hips slowly", "Switch direction halfway"), "Hips, lower back"),
        Exercise("March in place", 45, listOf("Lift knees to hip height", "Swing arms naturally", "Keep a steady rhythm"), "Legs, cardio"),
        Exercise("Forward fold", 30, listOf("Feet hip-width apart", "Hinge at the hips and let your upper body hang", "Bend knees slightly if needed"), "Hamstrings, back"),
        Exercise("Cat–cow", 40, listOf("On hands and knees", "Inhale: drop belly, lift head", "Exhale: round spine, tuck chin"), "Spine"),
    )),
    Workout("Full-body strength", "Intermediate", Icons.Rounded.FitnessCenter, "No equipment, 12 minutes", listOf(
        Exercise("Jumping jacks", 40, listOf("Jump feet apart while raising arms overhead", "Jump back to start", "Land softly on the balls of your feet"), "Full body"),
        Exercise("Squats", 45, listOf("Feet shoulder-width, toes slightly out", "Push hips back and bend knees like sitting on a chair", "Keep chest up; drive through heels to stand"), "Quads, glutes"),
        Exercise("Push-ups", 40, listOf("Hands slightly wider than shoulders", "Keep body in a straight line", "Lower chest to the floor, then push up (knees down is fine)"), "Chest, triceps"),
        Exercise("Lunges", 45, listOf("Step forward and lower until both knees are at 90°", "Front knee stays over the ankle", "Push back and switch legs"), "Legs, glutes"),
        Exercise("Plank", 40, listOf("Forearms under shoulders", "Body straight from head to heels", "Squeeze core and glutes; breathe"), "Core"),
        Exercise("Glute bridge", 40, listOf("Lie on back, knees bent, feet flat", "Lift hips until body is straight from knees to shoulders", "Squeeze glutes at the top, lower slowly"), "Glutes, hamstrings"),
        Exercise("Superman", 30, listOf("Lie face down, arms forward", "Lift arms, chest and legs together", "Hold 2 seconds and lower"), "Lower back"),
    )),
    Workout("Cardio blast", "Advanced", Icons.Rounded.LocalFireDepartment, "High-intensity intervals", listOf(
        Exercise("High knees", 40, listOf("Run in place bringing knees to hip height", "Pump arms fast", "Stay on the balls of your feet"), "Legs, cardio"),
        Exercise("Burpees", 40, listOf("Squat and place hands on floor", "Jump feet back to plank", "Jump feet in, then jump up with arms overhead"), "Full body"),
        Exercise("Mountain climbers", 40, listOf("Start in a high plank", "Drive knees to chest one at a time, fast", "Keep hips low"), "Core, cardio"),
        Exercise("Rest", 20, listOf("Walk around slowly", "Breathe deeply"), "Recovery"),
        Exercise("Skater jumps", 40, listOf("Leap sideways onto one foot", "Swing the other leg behind", "Leap back to the other side"), "Legs, balance"),
        Exercise("Squat jumps", 40, listOf("Squat down", "Explode up into a jump", "Land softly back into the squat"), "Legs, power"),
    )),
    Workout("Core crusher", "Intermediate", Icons.Rounded.Accessibility, "Abs & stability", listOf(
        Exercise("Crunches", 40, listOf("Lie on back, knees bent", "Hands lightly behind head", "Curl shoulders off the floor, then lower"), "Abs"),
        Exercise("Bicycle crunches", 40, listOf("Lift shoulders and legs", "Bring opposite elbow to knee", "Alternate in a pedalling motion"), "Obliques"),
        Exercise("Leg raises", 40, listOf("Lie flat, legs straight", "Raise legs to 90°", "Lower slowly without touching the floor"), "Lower abs"),
        Exercise("Side plank (L)", 30, listOf("Lie on left side, elbow under shoulder", "Lift hips into a straight line", "Hold steady"), "Obliques"),
        Exercise("Side plank (R)", 30, listOf("Switch to right side", "Lift hips", "Hold steady"), "Obliques"),
        Exercise("Dead bug", 40, listOf("Lie on back, arms up, knees at 90°", "Lower opposite arm and leg", "Return and switch"), "Deep core"),
    )),
    Workout("Desk-break stretch", "Beginner", Icons.Rounded.Chair, "Perfect between study sessions", listOf(
        Exercise("Shoulder shrugs", 30, listOf("Lift shoulders to ears", "Hold 2 seconds", "Drop and relax"), "Shoulders"),
        Exercise("Chest opener", 30, listOf("Clasp hands behind back", "Squeeze shoulder blades together", "Lift chest gently"), "Chest"),
        Exercise("Seated twist", 30, listOf("Sit tall", "Rotate upper body to one side holding the chair", "Switch sides halfway"), "Spine"),
        Exercise("Wrist stretch", 30, listOf("Extend an arm, palm up", "Gently pull fingers back", "Switch hands"), "Wrists"),
        Exercise("Eye relax (20-20-20)", 20, listOf("Look at something 20 feet away", "Blink slowly", "Relax your eyes"), "Eyes"),
    )),
    Workout("Yoga flow", "Beginner", Icons.Rounded.SelfImprovement, "Flexibility & calm", listOf(
        Exercise("Mountain pose", 30, listOf("Stand tall, feet together", "Arms by your sides", "Breathe slowly"), "Posture"),
        Exercise("Downward dog", 40, listOf("Hands and feet on floor, hips high", "Press heels toward the floor", "Relax your head"), "Hamstrings, shoulders"),
        Exercise("Cobra", 30, listOf("Lie face down, hands under shoulders", "Lift chest using your back", "Keep hips on the floor"), "Back"),
        Exercise("Child's pose", 40, listOf("Kneel and sit back on heels", "Stretch arms forward on the floor", "Breathe into your back"), "Back, hips"),
        Exercise("Tree pose", 40, listOf("Stand on one leg", "Place other foot on inner calf or thigh", "Hands at chest; switch halfway"), "Balance"),
    )),
)

@Composable
fun WorkoutsScreen(back: () -> Unit, go: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(-1) }
    SubScaffold("Workouts", back) { p ->
        LazyColumn(contentPadding = PaddingValues(16.dp, p.calculateTopPadding(), 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(Workouts) { i, w ->
                BouncyCard(Modifier.fillMaxWidth(), onClick = { open = if (open == i) -1 else i }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(w.icon, cs.primaryContainer, cs.onPrimaryContainer, 52)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(w.name, style = MaterialTheme.typography.titleMedium)
                            Text("${w.level} • ${w.items.sumOf { it.seconds } / 60} min • ${w.items.size} moves",
                                color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        FilledIconButton(onClick = { go("workout/$i") }) { Icon(Icons.Rounded.PlayArrow, "Start") }
                    }
                    androidx.compose.animation.AnimatedVisibility(open == i) {
                        Column(Modifier.padding(top = 12.dp)) {
                            Text(w.desc, color = cs.onSurfaceVariant)
                            w.items.forEach { e ->
                                Spacer(Modifier.height(10.dp))
                                Text("${e.name} • ${e.seconds}s", style = MaterialTheme.typography.titleSmall, color = cs.primary)
                                Text("Works: ${e.muscles}", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                e.how.forEachIndexed { n, s -> Text("${n + 1}. $s", style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WorkoutPlayer(index: Int, back: () -> Unit) {
    val w = Workouts[index.coerceIn(0, Workouts.lastIndex)]
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var step by remember { mutableIntStateOf(0) }
    var left by remember { mutableIntStateOf(w.items[0].seconds) }
    var playing by remember { mutableStateOf(true) }
    val done = step >= w.items.size
    LaunchedEffect(Unit) {
        com.asawant.fitpulse.Coach.say(ctx, "Starting ${w.name}. First: ${w.items[0].name}")
        if (com.asawant.fitpulse.Settings.workoutMusic) LocalPlayer.startWorkoutMusic(ctx)
    }
    LaunchedEffect(step, playing) {
        if (done) {
            Alerts.vibrate(ctx, longArrayOf(0, 200, 100, 400))
            com.asawant.fitpulse.Gamify.award(ctx, "workout"); com.asawant.fitpulse.Gamify.addXp(ctx, 50)
            com.asawant.fitpulse.Challenges.markProgress(ctx, "workout", 1)
            com.asawant.fitpulse.Coach.say(ctx, "Workout complete. Great effort!")
            return@LaunchedEffect
        }
        while (isActive && playing && left > 0) {
            delay(1000); left--
            if (left in 1..3) Alerts.tick(ctx)
            if (left == 3) w.items.getOrNull(step + 1)?.let { com.asawant.fitpulse.Coach.say(ctx, "Next: ${it.name}") }
        }
        if (left == 0 && playing) {
            Alerts.vibrate(ctx, longArrayOf(0, 150, 80, 150))
            step++; if (step < w.items.size) left = w.items[step].seconds
        }
    }
    SubScaffold(w.name, back) { p ->
        Column(Modifier.fillMaxSize().padding(top = p.calculateTopPadding()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedContent(step, label = "ex") { s ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    if (s >= w.items.size) {
                        Text("🎉", fontSize = 80.sp)
                        Text("Workout complete!", style = MaterialTheme.typography.headlineMedium)
                        Text("Great effort, ${Settings.userName}.", color = cs.onSurfaceVariant)
                        Spacer(Modifier.height(24.dp))
                        Button(onClick = back) { Text("Done") }
                    } else {
                        val e = w.items[s]
                        Text("${s + 1} / ${w.items.size}", color = cs.onSurfaceVariant)
                        Text(e.name, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                        Text(e.muscles, color = cs.primary)
                        Spacer(Modifier.height(24.dp))
                        val prog by animateFloatAsState(left / e.seconds.toFloat(), tween(900, easing = LinearEasing), label = "p")
                        Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator({ prog }, Modifier.fillMaxSize(), strokeWidth = 16.dp, strokeCap = StrokeCap.Round,
                                trackColor = cs.surfaceContainerHighest)
                            Text("$left", style = BigNumber)
                        }
                        Spacer(Modifier.height(24.dp))
                        Surface(shape = MaterialTheme.shapes.large, color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(20.dp)) {
                                Text("How to do it", style = MaterialTheme.typography.titleSmall, color = cs.primary)
                                e.how.forEachIndexed { n, t -> Text("${n + 1}. $t", Modifier.padding(top = 6.dp)) }
                            }
                        }
                        w.items.getOrNull(s + 1)?.let { Text("Next: ${it.name}", Modifier.padding(top = 16.dp), color = cs.onSurfaceVariant) }
                    }
                }
            }
            if (!done) {
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(onClick = { if (step > 0) { step--; left = w.items[step].seconds } }, Modifier.size(56.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, "Previous")
                    }
                    LargeFloatingActionButton(onClick = { playing = !playing }) {
                        Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play", Modifier.size(36.dp))
                    }
                    FilledTonalIconButton(onClick = { step++; if (step < w.items.size) left = w.items[step].seconds }, Modifier.size(56.dp)) {
                        Icon(Icons.Rounded.SkipNext, "Next")
                    }
                }
            }
        }
    }
}

// ---------------- BMI ----------------

@Composable
fun BmiScreen(back: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val h = Settings.heightCm; val w = Settings.weightKg
    val bmi = w / ((h / 100f) * (h / 100f))
    val (cat, col) = when {
        bmi < 18.5 -> "Underweight" to Color(0xFF42A5F5)
        bmi < 25 -> "Healthy" to Color(0xFF66BB6A)
        bmi < 30 -> "Overweight" to Color(0xFFFFA726)
        else -> "Obese" to Color(0xFFEF5350)
    }
    val bmr = 10 * w + 6.25f * h - 5 * Settings.age + 5
    SubScaffold("BMI & body", back) { p ->
        LazyColumn(contentPadding = PaddingValues(16.dp, p.calculateTopPadding(), 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                BouncyCard(Modifier.fillMaxWidth(), color = cs.surfaceContainerLow) {
                    Text("Your BMI", color = cs.onSurfaceVariant)
                    val a by animateFloatAsState(bmi, tween(900), label = "b")
                    Text("%.1f".format(a), style = BigNumber, color = col)
                    Text(cat, style = MaterialTheme.typography.titleLarge, color = col)
                    Spacer(Modifier.height(16.dp))
                    Canvas(Modifier.fillMaxWidth().height(18.dp)) {
                        val segs = listOf(18.5f to Color(0xFF42A5F5), 25f to Color(0xFF66BB6A), 30f to Color(0xFFFFA726), 40f to Color(0xFFEF5350))
                        var start = 12f
                        segs.forEach { (end, c) ->
                            val x0 = (start - 12) / 28 * size.width; val x1 = (end - 12) / 28 * size.width
                            drawLine(c, Offset(x0 + 6, size.height / 2), Offset(x1 - 6, size.height / 2), size.height, StrokeCap.Round)
                            start = end
                        }
                        val px = ((a - 12) / 28).coerceIn(0f, 1f) * size.width
                        drawCircle(Color.White, size.height, Offset(px, size.height / 2))
                        drawCircle(col, size.height * 0.7f, Offset(px, size.height / 2))
                    }
                }
            }
            item {
                BouncyCard(Modifier.fillMaxWidth()) {
                    Text("Height: ${h.toInt()} cm", style = MaterialTheme.typography.titleSmall)
                    Slider(h, { Settings.heightCm = it.toInt().toFloat() }, valueRange = 120f..220f)
                    Text("Weight: ${w.toInt()} kg", style = MaterialTheme.typography.titleSmall)
                    Slider(w, { Settings.weightKg = it.toInt().toFloat() }, valueRange = 30f..160f)
                    Text("Age: ${Settings.age}", style = MaterialTheme.typography.titleSmall)
                    Slider(Settings.age.toFloat(), { Settings.age = it.toInt() }, valueRange = 10f..90f)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Stat(Modifier.weight(1f), Icons.Rounded.LocalFireDepartment, "${bmr.toInt()}", "BMR kcal/day", cs.tertiaryContainer, cs.onTertiaryContainer)
                    val lo = 18.5f * (h / 100) * (h / 100); val hi = 24.9f * (h / 100) * (h / 100)
                    Stat(Modifier.weight(1f), Icons.Rounded.MonitorWeight, "${lo.toInt()}–${hi.toInt()}", "Healthy kg", cs.primaryContainer, cs.onPrimaryContainer)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Stat(Modifier.weight(1f), Icons.Rounded.WaterDrop, "%.1f L".format(w * 0.033f), "Water / day", cs.secondaryContainer, cs.onSecondaryContainer)
                    Stat(Modifier.weight(1f), Icons.Rounded.Straighten, "${Settings.stride.toInt()} cm", "Stride length", cs.surfaceContainerHigh, cs.onSurface)
                }
            }
            item {
                Text("BMI is a rough guide and doesn't account for muscle mass. For medical advice, talk to a doctor.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(8.dp))
            }
        }
    }
}

// ---------------- Water ----------------

@Composable
fun WaterScreen(back: () -> Unit) {
    val water by StepRepo.water.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    val goal = Settings.waterGoal
    val level by animateFloatAsState((water / goal.toFloat()).coerceAtMost(1f), spring(0.6f, 60f), label = "lvl")
    val inf = rememberInfiniteTransition(label = "wave")
    val phase by inf.animateFloat(0f, 6.283f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "ph")
    val ctx = LocalContext.current
    SubScaffold("Water", back) { p ->
        Column(Modifier.fillMaxSize().padding(top = p.calculateTopPadding()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(220.dp, 300.dp).clip(MaterialTheme.shapes.large).background(cs.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val top = size.height * (1 - level)
                    val path = Path().apply {
                        moveTo(0f, size.height); lineTo(0f, top)
                        var x = 0f
                        while (x <= size.width) {
                            lineTo(x, top + kotlin.math.sin(x / size.width * 6.283f * 1.5f + phase) * 10f); x += 8f
                        }
                        lineTo(size.width, size.height); close()
                    }
                    drawPath(path, Color(0xFF42A5F5).copy(alpha = 0.85f))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$water", style = BigNumber)
                    Text("of $goal glasses", color = cs.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                FilledTonalButton({ StepRepo.setWater(water - 1) }, Modifier.height(56.dp)) { Icon(Icons.Rounded.Remove, null); Text(" Undo") }
                Button({ StepRepo.setWater(water + 1); Alerts.tick(ctx) }, Modifier.height(56.dp)) { Icon(Icons.Rounded.LocalDrink, null); Text(" Add glass") }
            }
            Spacer(Modifier.height(24.dp))
            BouncyCard(Modifier.fillMaxWidth()) {
                Text("Daily goal: $goal glasses (${goal * 250} ml)", style = MaterialTheme.typography.titleSmall)
                Slider(goal.toFloat(), { Settings.waterGoal = it.toInt() }, valueRange = 4f..16f, steps = 11)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Reminders every ${Settings.waterIntervalMin} min", Modifier.weight(1f))
                    Switch(Settings.waterReminder, { Settings.waterReminder = it })
                }
                Slider(Settings.waterIntervalMin.toFloat(), { Settings.waterIntervalMin = (it / 15).toInt() * 15 }, valueRange = 30f..240f)
            }
        }
    }
}

// ---------------- Breathing ----------------

@Composable
fun BreathingScreen(back: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    var running by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf("Tap start") }
    var pattern by remember { mutableIntStateOf(0) }
    val patterns = listOf("Box 4-4-4-4" to listOf(4, 4, 4, 4), "Calm 4-7-8" to listOf(4, 7, 8, 0), "Easy 5-5" to listOf(5, 0, 5, 0))
    val size = remember { Animatable(0.5f) }
    var cycles by remember { mutableIntStateOf(0) }
    LaunchedEffect(running, pattern) {
        if (!running) { phase = "Tap start"; size.animateTo(0.5f, tween(600)); return@LaunchedEffect }
        val (i, h1, e, h2) = patterns[pattern].second
        while (isActive) {
            phase = "Breathe in"; Alerts.vibrate(ctx, longArrayOf(0, 60), 1); size.animateTo(1f, tween(i * 1000, easing = EaseInOutSine))
            if (h1 > 0) { phase = "Hold"; delay(h1 * 1000L) }
            phase = "Breathe out"; Alerts.vibrate(ctx, longArrayOf(0, 60, 80, 60), 1); size.animateTo(0.5f, tween(e * 1000, easing = EaseInOutSine))
            if (h2 > 0) { phase = "Hold"; delay(h2 * 1000L) }
            cycles++
            com.asawant.fitpulse.Challenges.markProgress(ctx, "breathe", cycles)
        }
    }
    SubScaffold("Breathing", back) { p ->
        Column(Modifier.fillMaxSize().padding(top = p.calculateTopPadding()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                patterns.forEachIndexed { i, (n, _) -> FilterChip(pattern == i, { pattern = i }, { Text(n) }) }
            }
            Spacer(Modifier.height(40.dp))
            Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().scale(size.value).clip(CircleShape).background(cs.primaryContainer.copy(alpha = 0.5f)))
                Box(Modifier.fillMaxSize(0.8f).scale(size.value).clip(CircleShape).background(cs.primaryContainer))
                Text(phase, style = MaterialTheme.typography.headlineSmall, color = cs.onPrimaryContainer)
            }
            Spacer(Modifier.height(24.dp))
            Text("Cycles: $cycles", color = cs.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Button({ running = !running }, Modifier.fillMaxWidth().height(60.dp)) { Text(if (running) "Stop" else "Start", style = MaterialTheme.typography.titleMedium) }
        }
    }
}

// ---------------- Sensors ----------------

@Composable
fun SensorsScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val sm = remember { ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    var bodyOk by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.BODY_SENSORS) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { bodyOk = it }
    val watched = listOf(
        Sensor.TYPE_ACCELEROMETER to ("Accelerometer" to "m/s²"), Sensor.TYPE_GYROSCOPE to ("Gyroscope" to "rad/s"),
        Sensor.TYPE_LIGHT to ("Light" to "lux"), Sensor.TYPE_PROXIMITY to ("Proximity" to "cm"),
        Sensor.TYPE_MAGNETIC_FIELD to ("Magnetometer" to "µT"), Sensor.TYPE_PRESSURE to ("Barometer" to "hPa"),
        Sensor.TYPE_STEP_COUNTER to ("Step counter (since boot)" to "steps"), Sensor.TYPE_HEART_RATE to ("Heart rate" to "bpm"),
        Sensor.TYPE_GRAVITY to ("Gravity" to "m/s²"), Sensor.TYPE_AMBIENT_TEMPERATURE to ("Temperature" to "°C"),
        Sensor.TYPE_RELATIVE_HUMIDITY to ("Humidity" to "%"),
    ).filter { sm.getDefaultSensor(it.first) != null }
    val values = remember { mutableStateMapOf<Int, FloatArray>() }
    DisposableEffect(bodyOk) {
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { values[e.sensor.type] = e.values.clone() }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        watched.forEach { (t, _) -> sm.registerListener(l, sm.getDefaultSensor(t), SensorManager.SENSOR_DELAY_UI) }
        onDispose { sm.unregisterListener(l) }
    }
    val sensorSource by StepRepo.sensorName.collectAsStateWithLifecycle()
    SubScaffold("Body sensors", back) { p ->
        LazyColumn(contentPadding = PaddingValues(16.dp, p.calculateTopPadding(), 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                BouncyCard(Modifier.fillMaxWidth(), color = cs.primaryContainer) {
                    Text("Step source", style = MaterialTheme.typography.labelLarge, color = cs.onPrimaryContainer)
                    Text(sensorSource, style = MaterialTheme.typography.titleMedium, color = cs.onPrimaryContainer)
                    if (!bodyOk) {
                        Spacer(Modifier.height(8.dp))
                        Button({ launcher.launch(Manifest.permission.BODY_SENSORS) }) { Text("Allow body sensors (heart rate)") }
                    }
                }
            }
            items(watched) { (t, nu) ->
                val v = values[t]
                Surface(shape = MaterialTheme.shapes.medium, color = cs.surfaceContainer) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(nu.first, style = MaterialTheme.typography.titleSmall)
                            Text(sm.getDefaultSensor(t)?.name ?: "", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        }
                        Text(
                            v?.let { a -> (if (a.size >= 3 && t !in listOf(Sensor.TYPE_LIGHT, Sensor.TYPE_PROXIMITY, Sensor.TYPE_PRESSURE, Sensor.TYPE_STEP_COUNTER, Sensor.TYPE_HEART_RATE))
                                a.take(3).joinToString(" ") { "%.1f".format(it) } else "%.1f".format(a[0])) + " " + nu.second } ?: "…",
                            fontWeight = FontWeight.Bold, color = cs.primary
                        )
                    }
                }
            }
            item { SectionTitle("All sensors on this phone (${sm.getSensorList(Sensor.TYPE_ALL).size})") }
            items(sm.getSensorList(Sensor.TYPE_ALL)) { s ->
                Text("• ${s.name}  (${s.vendor})", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
    }
}

// ---------------- Touch test ----------------

@Composable
fun TapTestScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var taps by remember { mutableIntStateOf(0) }
    var left by remember { mutableIntStateOf(10) }
    var state by remember { mutableIntStateOf(0) } // 0 ready 1 running 2 done
    var best by remember { mutableIntStateOf(Settings.sp.getInt("tapBest", 0)) }
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(state) {
        if (state == 1) {
            while (left > 0) { delay(1000); left-- }
            state = 2; Alerts.vibrate(ctx, longArrayOf(0, 300))
            if (taps > best) { best = taps; Settings.sp.edit().putInt("tapBest", taps).apply() }
        }
    }
    LaunchedEffect(taps) { if (taps > 0) { pulse.snapTo(0.9f); pulse.animateTo(1f, spring(0.3f, 800f)) } }
    SubScaffold("Touch test", back) { p ->
        Column(Modifier.fillMaxSize().padding(top = p.calculateTopPadding()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Tap the circle as fast as you can for 10 seconds. Trains finger speed and reflexes.",
                textAlign = TextAlign.Center, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Text("Best: $best taps", style = MaterialTheme.typography.titleMedium, color = cs.primary)
            Spacer(Modifier.height(32.dp))
            Box(
                Modifier.size(260.dp).scale(pulse.value).clip(CircleShape)
                    .background(if (state == 1) cs.primary else cs.primaryContainer)
                    .clickable {
                        when (state) {
                            0 -> { state = 1; taps = 1 }
                            1 -> taps++
                            else -> { state = 0; taps = 0; left = 10 }
                        }
                        Alerts.tick(ctx)
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(when (state) { 0 -> "TAP"; 1 -> "$taps"; else -> "$taps" }, style = BigNumber,
                        color = if (state == 1) cs.onPrimary else cs.onPrimaryContainer)
                    Text(when (state) { 0 -> "to start"; 1 -> "${left}s left"; else -> "%.1f taps/s • tap to retry".format(taps / 10f) },
                        color = if (state == 1) cs.onPrimary else cs.onPrimaryContainer)
                }
            }
        }
    }
}
