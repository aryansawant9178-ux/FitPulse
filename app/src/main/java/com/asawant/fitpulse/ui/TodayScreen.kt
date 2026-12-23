package com.asawant.fitpulse.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.asawant.fitpulse.Settings
import com.asawant.fitpulse.Share
import androidx.compose.ui.graphics.toArgb
import com.asawant.fitpulse.StepRepo
import com.asawant.fitpulse.StepService
import java.time.LocalTime
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

fun caloriesFor(steps: Int) = steps * Settings.weightKg * 0.00057f
fun metersFor(steps: Int) = steps * Settings.stride / 100f

@Composable
fun TodayScreen(go: (String) -> Unit) {
    val steps by StepRepo.today.collectAsStateWithLifecycle()
    val water by StepRepo.water.collectAsStateWithLifecycle()
    val running by StepService.running.collectAsStateWithLifecycle()
    val goal = Settings.dailyGoal
    val hour = LocalTime.now().hour
    val greet = when (hour) { in 5..11 -> "Good morning"; in 12..16 -> "Good afternoon"; in 17..21 -> "Good evening"; else -> "Hey night owl" }
    val cs = MaterialTheme.colorScheme

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(Modifier.padding(4.dp, 8.dp)) {
                Text("$greet,", style = MaterialTheme.typography.titleMedium, color = cs.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Settings.userName.ifBlank { "Friend" } + " 👋", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    val accent = cs.primary.toArgb()
                    FilledTonalIconButton({ Share.stepCard(ctx, accent) }) { Icon(Icons.Rounded.Share, "Share my steps") }
                }
            }
        }
        item {
            BouncyCard(Modifier.fillMaxWidth(), color = cs.surfaceContainerLow, onClick = { go("history") }) {
                Box(Modifier.fillMaxWidth().height(280.dp), contentAlignment = Alignment.Center) {
                    ProgressRing(steps / goal.toFloat().coerceAtLeast(1f), Modifier.size(260.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.DirectionsWalk, null, tint = cs.primary, modifier = Modifier.size(32.dp))
                        AnimatedContent(steps, transitionSpec = {
                            (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut())
                        }, label = "steps") { s -> Text("%,d".format(s), style = BigNumber, color = cs.onSurface) }
                        Text("of ${"%,d".format(goal)} steps", color = cs.onSurfaceVariant)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = MaterialTheme.shapes.small, color = if (running) cs.primaryContainer else cs.errorContainer) {
                        Text(if (running) "● Counting in background" else "● Paused — tap Settings to enable",
                            Modifier.padding(10.dp, 6.dp), style = MaterialTheme.typography.labelMedium,
                            color = if (running) cs.onPrimaryContainer else cs.onErrorContainer)
                    }
                    Spacer(Modifier.weight(1f))
                    Text("${(steps * 100 / goal.coerceAtLeast(1))}%", style = MaterialTheme.typography.titleLarge, color = cs.primary)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat(Modifier.weight(1f), Icons.Rounded.Straighten, fmtDist(metersFor(steps)), "Distance", cs.primaryContainer, cs.onPrimaryContainer)
                Stat(Modifier.weight(1f), Icons.Rounded.LocalFireDepartment, "${caloriesFor(steps).toInt()}", "kcal", cs.tertiaryContainer, cs.onTertiaryContainer)
                Stat(Modifier.weight(1f), Icons.Rounded.Timer, "${steps / 100}", "Active min", cs.secondaryContainer, cs.onSecondaryContainer)
            }
        }
        item { MilestoneRow(steps) }
        item { LevelCard(go) }
        item { ChallengeCard() }
        item { WeekChart(go) }
        item {
            BouncyCard(Modifier.fillMaxWidth(), onClick = { go("water") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBubble(Icons.Rounded.WaterDrop, Color(0xFF64B5F6).copy(alpha = 0.25f), Color(0xFF1E88E5))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Water", style = MaterialTheme.typography.titleMedium)
                        Text("$water of ${Settings.waterGoal} glasses", color = cs.onSurfaceVariant)
                    }
                    FilledTonalIconButton(onClick = { StepRepo.setWater(water - 1) }) { Icon(Icons.Rounded.Remove, "less") }
                    FilledIconButton(onClick = { StepRepo.setWater(water + 1) }) { Icon(Icons.Rounded.Add, "more") }
                }
                Spacer(Modifier.height(12.dp))
                val wp by animateFloatAsState(water / Settings.waterGoal.toFloat().coerceAtLeast(1f), tween(600), label = "w")
                LinearProgressIndicator({ wp.coerceAtMost(1f) }, Modifier.fillMaxWidth().height(10.dp), color = Color(0xFF1E88E5),
                    trackColor = cs.surfaceContainerHighest, strokeCap = StrokeCap.Round)
            }
        }
        item { SectionTitle("Quick start") }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val q = listOf(
                    Triple(Icons.Rounded.DirectionsRun, "GPS walk", "activity"),
                    Triple(Icons.Rounded.FitnessCenter, "Workouts", "workouts"),
                    Triple(Icons.Rounded.MonitorHeart, "Heart rate", "heart"),
                    Triple(Icons.Rounded.SelfImprovement, "Breathe", "breathe"),
                    Triple(Icons.Rounded.PhotoCamera, "Camera", "camera"),
                    Triple(Icons.Rounded.Headphones, "Music", "music"),
                    Triple(Icons.Rounded.Bedtime, "Sleep", "sleep"),
                    Triple(Icons.Rounded.Restaurant, "Food", "food"),
                    Triple(Icons.Rounded.Leaderboard, "Friends", "friends"),
                    Triple(Icons.Rounded.SportsGymnastics, "Jump game", "jump"),
                )
                items(q) { (ic, label, r) ->
                    BouncyCard(Modifier.width(110.dp), color = cs.surfaceContainerHigh, onClick = { go(r) }) {
                        IconBubble(ic, cs.primary, cs.onPrimary)
                        Spacer(Modifier.height(10.dp))
                        Text(label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        item { SectionTitle("Suggestions for you") }
        items(buildTips(steps, water).take(3)) { t -> TipCard(t) }
        item {
            TextButton(onClick = { go("tips") }, modifier = Modifier.fillMaxWidth()) { Text("See all suggestions") }
        }
    }
}

@Composable
fun ProgressRing(progress: Float, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val anim by animateFloatAsState(progress, tween(if (Settings.animations) 1200 else 0, easing = EaseOutCubic), label = "ring")
    Canvas(modifier) {
        val w = 26.dp.toPx()
        val r = Size(size.width - w, size.height - w)
        val tl = Offset(w / 2, w / 2)
        drawArc(cs.surfaceContainerHighest, 135f, 270f, false, tl, r, style = Stroke(w, cap = StrokeCap.Round))
        val brush = Brush.sweepGradient(listOf(cs.tertiary, cs.primary, cs.primary, cs.tertiary))
        drawArc(brush, 135f, 270f * anim.coerceIn(0f, 1f), false, tl, r, style = Stroke(w, cap = StrokeCap.Round))
        if (anim > 1f) drawArc(cs.tertiary, 135f, 270f * ((anim - 1f) % 1f), false,
            Offset(w * 1.6f, w * 1.6f), Size(size.width - w * 3.2f, size.height - w * 3.2f), style = Stroke(w / 3, cap = StrokeCap.Round))
    }
}

@Composable
fun Stat(modifier: Modifier, icon: ImageVector, value: String, label: String, bg: Color, fg: Color) {
    BouncyCard(modifier, color = bg) {
        Icon(icon, null, tint = fg)
        Spacer(Modifier.height(8.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, color = fg, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.8f))
    }
}

@Composable
fun MilestoneRow(steps: Int) {
    val every = Settings.milestoneEvery.coerceAtLeast(50)
    val marks = (1..(Settings.dailyGoal / every).coerceIn(1, 20)).map { it * every }
    val cs = MaterialTheme.colorScheme
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(marks) { m ->
            val done = steps >= m
            val sc by animateFloatAsState(if (done) 1f else 0.92f, spring(0.4f), label = "m")
            AssistChip(
                onClick = {}, label = { Text(if (m >= 1000) "${m / 1000}${if (m % 1000 != 0) ".${(m % 1000) / 100}" else ""}k" else "$m") },
                leadingIcon = { Icon(if (done) Icons.Rounded.EmojiEvents else Icons.Rounded.Flag, null, Modifier.size(18.dp)) },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = if (done) cs.primary else cs.surfaceContainer,
                    labelColor = if (done) cs.onPrimary else cs.onSurfaceVariant,
                    leadingIconContentColor = if (done) cs.onPrimary else cs.onSurfaceVariant
                ),
                border = null,
                modifier = Modifier.scale(sc)
            )
        }
    }
}


@Composable
fun WeekChart(go: (String) -> Unit) {
    val days = StepRepo.lastDays(7)
    val max = (days.maxOf { it.second }.coerceAtLeast(Settings.dailyGoal)).toFloat()
    val cs = MaterialTheme.colorScheme
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(if (Settings.animations) 900 else 0, easing = EaseOutBack)) }
    BouncyCard(Modifier.fillMaxWidth(), onClick = { go("history") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("This week", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("avg ${"%,d".format(days.sumOf { it.second } / 7)}", color = cs.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val bw = size.width / 7 * 0.55f
            val gy = size.height * (1 - Settings.dailyGoal / max)
            drawLine(cs.outlineVariant, Offset(0f, gy), Offset(size.width, gy), 2f,
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
            days.forEachIndexed { i, (_, v) ->
                val h = (v / max) * size.height * grow.value
                val x = size.width / 7 * i + (size.width / 7 - bw) / 2
                drawRoundRect(cs.surfaceContainerHighest, Offset(x, 0f), Size(bw, size.height), CornerRadius(bw / 2))
                drawRoundRect(if (v >= Settings.dailyGoal) cs.tertiary else cs.primary, Offset(x, size.height - h),
                    Size(bw, h.coerceAtLeast(bw)), CornerRadius(bw / 2))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row {
            days.forEach { (d, _) ->
                Text(d.dayOfWeek.getDisplayName(JTextStyle.NARROW, Locale.getDefault()), Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant)
            }
        }
    }
}

data class Tip(val icon: ImageVector, val title: String, val body: String)

fun buildTips(steps: Int, water: Int): List<Tip> {
    val goal = Settings.dailyGoal
    val hour = LocalTime.now().hour
    val left = (goal - steps).coerceAtLeast(0)
    val week = StepRepo.lastDays(7)
    val avg = week.sumOf { it.second } / 7
    val bmi = Settings.weightKg / ((Settings.heightCm / 100f) * (Settings.heightCm / 100f))
    val t = mutableListOf<Tip>()
    if (left > 0) t += Tip(Icons.Rounded.DirectionsWalk, "${"%,d".format(left)} steps to go",
        "That's about ${left / 100} minutes of brisk walking. Try a walk after your next meal — it also helps digestion.")
    else t += Tip(Icons.Rounded.EmojiEvents, "Goal done — keep the streak!", "Great job. Consider raising your goal by 500 steps next week to keep improving.")
    if (water < Settings.waterGoal) t += Tip(Icons.Rounded.WaterDrop, "Drink some water",
        "You're at $water/${Settings.waterGoal} glasses. Staying hydrated improves energy and focus while studying.")
    if (hour >= 22 || hour < 5) t += Tip(Icons.Rounded.Bedtime, "Time to wind down",
        "Aim for 7–9 hours of sleep. Put the phone away 30 minutes before bed for deeper sleep.")
    if (hour in 6..10) t += Tip(Icons.Rounded.WbSunny, "Morning boost", "A 10-minute walk in morning sunlight sets your body clock and lifts your mood.")
    if (avg in 1 until 5000) t += Tip(Icons.Rounded.TrendingUp, "Build up gradually",
        "Your weekly average is ${"%,d".format(avg)}. Add 1,000 steps a day each week rather than jumping all at once.")
    if (bmi > 25) t += Tip(Icons.Rounded.MonitorWeight, "Mix cardio and strength", "Combine daily walks with 2–3 strength sessions a week from the Workouts section.")
    if (bmi < 18.5) t += Tip(Icons.Rounded.Restaurant, "Fuel your body", "Include protein-rich foods and strength training to build healthy muscle.")
    t += Tip(Icons.Rounded.Chair, "Break up sitting", "Stand up and stretch every 45–60 minutes during study or screen time. Turn on 'Move reminders' in Settings.")
    t += Tip(Icons.Rounded.Stairs, "Take the stairs", "Climbing stairs burns about twice the calories of walking on flat ground.")
    t += Tip(Icons.Rounded.SelfImprovement, "Breathe to de-stress", "Two minutes of box breathing lowers stress before exams. Try it in Health → Breathing.")
    t += Tip(Icons.Rounded.Accessibility, "Stretch daily", "5 minutes of stretching improves posture and reduces back pain from long sitting.")
    t += Tip(Icons.Rounded.Groups, "Walk with friends", "Walking with someone makes it more fun and helps you stay consistent.")
    t += Tip(Icons.Rounded.Restaurant, "Eat colourful food", "Fill half your plate with vegetables and fruits for vitamins and steady energy.")
    return t
}

@Composable
fun TipCard(t: Tip) {
    val cs = MaterialTheme.colorScheme
    BouncyCard(Modifier.fillMaxWidth()) {
        Row {
            IconBubble(t.icon, cs.tertiaryContainer, cs.onTertiaryContainer, 40)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(t.title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                Text(t.body, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun TipsScreen(back: () -> Unit) {
    val steps by StepRepo.today.collectAsStateWithLifecycle()
    val water by StepRepo.water.collectAsStateWithLifecycle()
    SubScaffold("Suggestions", back) { p ->
        LazyColumn(contentPadding = PaddingValues(16.dp, p.calculateTopPadding(), 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(buildTips(steps, water)) { TipCard(it) }
        }
    }
}

@Composable
fun HistoryScreen(back: () -> Unit) {
    val days = StepRepo.lastDays(30).reversed()
    val cs = MaterialTheme.colorScheme
    val best = days.maxOf { it.second }
    val streak = days.takeWhile { it.second >= Settings.dailyGoal }.size
    SubScaffold("Step history", back) { p ->
        LazyColumn(contentPadding = PaddingValues(16.dp, p.calculateTopPadding(), 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Stat(Modifier.weight(1f), Icons.Rounded.EmojiEvents, "%,d".format(best), "Best day (30d)", cs.primaryContainer, cs.onPrimaryContainer)
                    Stat(Modifier.weight(1f), Icons.Rounded.LocalFireDepartment, "$streak", "Day streak", cs.tertiaryContainer, cs.onTertiaryContainer)
                }
                Spacer(Modifier.height(8.dp))
            }
            items(days) { (d, v) ->
                Surface(shape = MaterialTheme.shapes.medium, color = cs.surfaceContainer) {
                    Column(Modifier.padding(16.dp)) {
                        Row {
                            Text(d.toString(), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            Text("%,d".format(v), fontWeight = FontWeight.Bold, color = if (v >= Settings.dailyGoal) cs.tertiary else cs.onSurface)
                        }
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator({ (v / Settings.dailyGoal.toFloat()).coerceAtMost(1f) }, Modifier.fillMaxWidth(),
                            strokeCap = StrokeCap.Round)
                    }
                }
            }
        }
    }
}
