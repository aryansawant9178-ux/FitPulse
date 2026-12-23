package com.asawant.fitpulse

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.asawant.fitpulse.ui.*
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        StepService.start(this)
        setContent { FitTheme { Root() } }
    }

    override fun onResume() {
        super.onResume()
        StepRepo.rollIfNewDay()
        StepService.start(this)
    }
}

data class Tab(val route: String, val label: String, val on: ImageVector, val off: ImageVector)

val tabs = listOf(
    Tab("today", "Today", Icons.Rounded.DirectionsWalk, Icons.Outlined.DirectionsWalk),
    Tab("activity", "Activity", Icons.Rounded.Map, Icons.Outlined.Map),
    Tab("health", "Health", Icons.Rounded.Favorite, Icons.Outlined.FavoriteBorder),
    Tab("media", "Media", Icons.Rounded.MusicNote, Icons.Outlined.MusicNote),
    Tab("settings", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
)

@Composable
fun Root() {
    val ctx = LocalContext.current
    if (!Settings.onboarded) { Onboarding { Settings.onboarded = true; StepService.start(ctx) }; return }
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = tabs.any { it.route == route }

    // Celebration overlay when a milestone is hit while the app is open
    var burst by remember { mutableStateOf<Burst?>(null) }
    LaunchedEffect(Unit) { StepRepo.events.collect { if (Settings.screenFlash) burst = it } }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            bottomBar = {
                AnimatedVisibility(showBar, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        tabs.forEach { t ->
                            val sel = route == t.route
                            NavigationBarItem(
                                selected = sel,
                                onClick = {
                                    if (Settings.hapticTouch) Alerts.tick(ctx)
                                    if (!sel) nav.navigate(t.route) {
                                        popUpTo("today") { saveState = true }; launchSingleTop = true; restoreState = true
                                    }
                                },
                                icon = { Icon(if (sel) t.on else t.off, t.label) },
                                label = { Text(t.label, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal) }
                            )
                        }
                    }
                }
            }
        ) { pad ->
            AppNav(nav, Modifier.padding(bottom = pad.calculateBottomPadding()))
        }
        burst?.let { b -> Celebration(b) { burst = null } }
        BadgePopup()
    }
}

@Composable
fun AppNav(nav: NavHostController, modifier: Modifier) {
    val anim = Settings.animations
    val d = if (anim) 380 else 0
    NavHost(
        nav, "today", modifier,
        enterTransition = { fadeIn(tween(d)) + scaleIn(tween(d, easing = EaseOutCubic), 0.94f) },
        exitTransition = { fadeOut(tween(d / 2)) },
        popEnterTransition = { fadeIn(tween(d)) + scaleIn(tween(d), 1.04f) },
        popExitTransition = { fadeOut(tween(d / 2)) + scaleOut(tween(d), 0.94f) },
    ) {
        val go: (String) -> Unit = { nav.navigate(it) }
        val back: () -> Unit = { nav.popBackStack() }
        composable("today") { TodayScreen(go) }
        composable("activity") { ActivityScreen() }
        composable("health") { HealthScreen(go) }
        composable("media") { MediaScreen(go) }
        composable("settings") { SettingsScreen(go) }
        composable("workouts") { WorkoutsScreen(back, go) }
        composable("workout/{i}") { WorkoutPlayer(it.arguments?.getString("i")?.toIntOrNull() ?: 0, back) }
        composable("bmi") { BmiScreen(back) }
        composable("water") { WaterScreen(back) }
        composable("heart") { HeartRateScreen(back) }
        composable("breathe") { BreathingScreen(back) }
        composable("sensors") { SensorsScreen(back) }
        composable("tips") { TipsScreen(back) }
        composable("tap") { TapTestScreen(back) }
        composable("history") { HistoryScreen(back) }
        composable("camera") { CameraScreen(back, go) }
        composable("gallery") { GalleryScreen(back) }
        composable("music") { MusicScreen(back) }
        composable("sleep") { SleepScreen(back) }
        composable("food") { FoodScreen(back) }
        composable("weight") { WeightScreen(back) }
        composable("reminders") { RemindersScreen(back) }
        composable("badges") { BadgesScreen(back) }
        composable("friends") { LeaderboardScreen(back) }
        composable("jump") { JumpGameScreen(back) }
    }
}

@Composable
fun Celebration(b: Burst, done: () -> Unit) {
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(b) {
        repeat(3) { pulse.animateTo(1f, tween(220)); pulse.animateTo(0.25f, tween(220)) }
        delay(900); pulse.animateTo(0f, tween(400)); done()
    }
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f * pulse.value)),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.scale(0.7f + 0.3f * pulse.value).alpha(pulse.value.coerceAtLeast(0.3f))) {
            Text(if (b.goal) "🏆" else "🎉", fontSize = 96.sp)
            Text(
                if (b.goal) "Goal complete!" else "${"%,d".format(b.steps)} steps!",
                style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onPrimary,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun Onboarding(onDone: () -> Unit) {
    val perms = buildList {
        if (Build.VERSION.SDK_INT >= 29) add(Manifest.permission.ACTIVITY_RECOGNITION)
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onDone() }
    val inf = rememberInfiniteTransition(label = "o")
    val s by inf.animateFloat(0.9f, 1.1f, infiniteRepeatable(tween(1400, easing = EaseInOutSine), RepeatMode.Reverse), label = "s")
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(28.dp).systemBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.size(140.dp).scale(s), contentAlignment = Alignment.Center) {
            IconBubble(Icons.Rounded.DirectionsRun, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, 140)
        }
        Spacer(Modifier.height(32.dp))
        Text("Welcome to FitPulse", style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(
            "Count steps all day in the background, track walks on a map, train with guided workouts, and control your music — all in one place.",
            style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        var name by remember { mutableStateOf(Settings.userName) }
        OutlinedTextField(name, { name = it; Settings.userName = it }, label = { Text("Your name") }, singleLine = true,
            shape = MaterialTheme.shapes.medium)
        Spacer(Modifier.height(32.dp))
        Button(onClick = { if (perms.isEmpty()) onDone() else launcher.launch(perms) },
            modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text("Allow activity access & start", style = MaterialTheme.typography.titleMedium)
        }
    }
}
