package com.asawant.fitpulse.ui

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import com.asawant.fitpulse.Alerts
import com.asawant.fitpulse.Settings

val Seeds = listOf(
    "Pixel Blue" to Color(0xFF0B57D0),
    "Mint" to Color(0xFF00897B),
    "Coral" to Color(0xFFE5533D),
    "Lavender" to Color(0xFF7C4DFF),
    "Sunflower" to Color(0xFFF9A825),
    "Rose" to Color(0xFFD81B60),
    "Forest" to Color(0xFF2E7D32),
    "Ocean" to Color(0xFF0277BD),
)

private fun seeded(seed: Color, dark: Boolean): ColorScheme {
    val tert = lerp(seed, Color(0xFFFF8A65), 0.45f)
    val sec = lerp(seed, Color.Gray, 0.45f)
    return if (dark) darkColorScheme(
        primary = lerp(seed, Color.White, 0.45f), onPrimary = lerp(seed, Color.Black, 0.7f),
        primaryContainer = lerp(seed, Color.Black, 0.45f), onPrimaryContainer = lerp(seed, Color.White, 0.8f),
        secondary = lerp(sec, Color.White, 0.45f), secondaryContainer = lerp(sec, Color.Black, 0.55f),
        onSecondaryContainer = lerp(sec, Color.White, 0.85f),
        tertiary = lerp(tert, Color.White, 0.4f), tertiaryContainer = lerp(tert, Color.Black, 0.5f),
        onTertiaryContainer = lerp(tert, Color.White, 0.85f),
        background = Color(0xFF111318), surface = Color(0xFF111318),
        surfaceContainer = lerp(Color(0xFF1D2024), seed, 0.06f),
        surfaceContainerHigh = lerp(Color(0xFF272A2F), seed, 0.07f),
        surfaceContainerHighest = lerp(Color(0xFF32353A), seed, 0.08f),
        surfaceContainerLow = lerp(Color(0xFF191C20), seed, 0.05f),
    ) else lightColorScheme(
        primary = seed, onPrimary = Color.White,
        primaryContainer = lerp(seed, Color.White, 0.78f), onPrimaryContainer = lerp(seed, Color.Black, 0.6f),
        secondary = sec, secondaryContainer = lerp(sec, Color.White, 0.8f), onSecondaryContainer = lerp(sec, Color.Black, 0.6f),
        tertiary = tert, tertiaryContainer = lerp(tert, Color.White, 0.78f), onTertiaryContainer = lerp(tert, Color.Black, 0.6f),
        background = lerp(Color(0xFFF8F9FF), seed, 0.02f), surface = lerp(Color(0xFFF8F9FF), seed, 0.02f),
        surfaceContainer = lerp(Color(0xFFECEEF4), seed, 0.04f),
        surfaceContainerHigh = lerp(Color(0xFFE6E8EE), seed, 0.05f),
        surfaceContainerHighest = lerp(Color(0xFFE1E2E8), seed, 0.06f),
        surfaceContainerLow = lerp(Color(0xFFF2F3F9), seed, 0.03f),
    )
}

@Composable
fun FitTheme(content: @Composable () -> Unit) {
    val dark = when (Settings.themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val ctx = LocalContext.current
    var scheme = if (Settings.dynamicColor && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else seeded(Seeds[Settings.seedIndex.coerceIn(0, Seeds.lastIndex)].second, dark)
    if (dark && Settings.amoled) scheme = scheme.copy(
        background = Color.Black, surface = Color.Black,
        surfaceContainerLow = Color(0xFF0A0A0A), surfaceContainer = Color(0xFF121212),
        surfaceContainerHigh = Color(0xFF1A1A1A), surfaceContainerHighest = Color(0xFF222222)
    )
    val base = Typography()
    val typo = base.copy(
        displayLarge = base.displayLarge.copy(fontWeight = FontWeight.Medium, letterSpacing = (-1).sp),
        displayMedium = base.displayMedium.copy(fontWeight = FontWeight.Medium),
        headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Medium),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Medium),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Medium),
    )
    MaterialTheme(colorScheme = scheme, typography = typo, shapes = Shapes(
        small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(28.dp)
    ), content = content)
}

/** A big rounded Pixel-style card that squishes when pressed. */
@Composable
fun BouncyCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && Settings.animations) 0.96f else 1f, spring(0.5f, 400f), label = "s")
    val ctx = LocalContext.current
    Column(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(28.dp))
            .background(color)
            .then(if (onClick != null) Modifier.clickable(src, LocalIndication()) {
                if (Settings.hapticTouch) Alerts.tick(ctx); onClick()
            } else Modifier)
            .padding(20.dp),
        content = content
    )
}

@Composable
private fun LocalIndication() = androidx.compose.material3.ripple()

@Composable
fun IconBubble(icon: ImageVector, bg: Color, fg: Color, size: Int = 44) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = fg, modifier = Modifier.size((size * 0.52f).dp))
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 4.dp, top = 20.dp, bottom = 10.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubScaffold(title: String, onBack: () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    val sb = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            LargeTopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                scrollBehavior = sb,
                colors = TopAppBarDefaults.largeTopAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { content(it) }
}

val BigNumber = TextStyle(fontSize = 56.sp, fontWeight = FontWeight.Medium, letterSpacing = (-2).sp)

fun fmtDist(m: Float): String = if (Settings.useKm) {
    if (m < 1000) "${m.toInt()} m" else "%.2f km".format(m / 1000f)
} else "%.2f mi".format(m / 1609.34f)

fun fmtTime(s: Long): String = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
    else "%02d:%02d".format(s / 60, s % 60)
