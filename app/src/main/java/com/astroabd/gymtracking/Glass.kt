package com.astroabd.gymtracking

import android.animation.ValueAnimator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit

enum class Accent(val tint: Color) {
    Ice(Color(0xFF81E3FF)), Violet(Color(0xFFCCB7FF)), Mint(Color(0xFF81F1C4))
}

data class Appearance(val accent: Accent, val reduced: Boolean, val contrast: Boolean) {
    val simple get() = reduced || contrast || !ValueAnimator.areAnimatorsEnabled()
}

val LocalAppearance = staticCompositionLocalOf { Appearance(Accent.Ice, false, false) }

@Composable
fun GymTheme(content: @Composable (save: (Appearance) -> Unit) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("appearance", 0) }
    var appearance by remember {
        mutableStateOf(Appearance(
            Accent.entries.firstOrNull { it.name == prefs.getString("accent", null) } ?: Accent.Ice,
            prefs.getBoolean("reduced", false), prefs.getBoolean("contrast", false),
        ))
    }
    val tint = appearance.accent.tint
    val scheme = darkColorScheme(
        primary = tint, onPrimary = Color(0xFF051623), secondary = tint,
        secondaryContainer = Color(0xFF203450), onSecondaryContainer = Color.White,
        surface = Color(0xFF09111E), onSurface = Color.White, onBackground = Color.White,
        onSurfaceVariant = Color(0xFFD8E5F6), outline = if (appearance.contrast) Color.White else Color(0xFF8DA8C4),
        background = Color.Black, surfaceContainer = Color(0xFF131D30),
    )
    CompositionLocalProvider(LocalAppearance provides appearance) {
        MaterialTheme(colorScheme = scheme) {
            Surface(modifier = Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
                content { updated ->
                    prefs.edit {
                        putString("accent", updated.accent.name)
                        putBoolean("reduced", updated.reduced)
                        putBoolean("contrast", updated.contrast)
                    }
                    appearance = updated
                }
            }
        }
    }
}

@Composable
fun AppearanceSettings(close: () -> Unit, save: (Appearance) -> Unit) {
    BackHandler(onBack = close)
    val current = LocalAppearance.current
    Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
        Text("Appearance", style = MaterialTheme.typography.headlineLarge)
        Text("Accent", Modifier.padding(top = 24.dp))
        Accent.entries.forEach { option ->
            FilterChip(current.accent == option, { save(current.copy(accent = option)) },
                label = { Text(option.name) }, leadingIcon = {
                    Canvas(Modifier.size(16.dp)) { drawCircle(option.tint) }
                })
        }
        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        FilterChip(current.reduced, { save(current.copy(reduced = !current.reduced)) },
            label = { Text("Reduce motion") })
        FilterChip(current.contrast, { save(current.copy(contrast = !current.contrast)) },
            label = { Text("High contrast") })
        Text("High contrast uses solid panels and still illustrations.", style = MaterialTheme.typography.bodyMedium)
        Button(close, Modifier.fillMaxWidth().padding(top = 24.dp)) { Text("Done") }
    }
}

@Composable
fun Modifier.ambientLight(home: Boolean): Modifier {
    val appearance = LocalAppearance.current
    if (appearance.contrast) return background(Color.Black)
    val phase = if (home && !appearance.simple) {
        rememberInfiniteTransition(label = "Light").animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(8400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "Orbit",
        )
    } else null
    // Keep animation in the draw phase. Static brushes and paths are reused across frames.
    return background(Color.Black).drawWithCache {
        val width = size.width
        val radius = width * .92f
        val blue = Brush.radialGradient(listOf(Color(0xFF145CAC), Color.Transparent), Offset.Zero, radius)
        val violet = Brush.radialGradient(listOf(Color(0xFF6741D7), Color.Transparent), Offset.Zero, radius * .85f)
        val reflection = Brush.linearGradient(listOf(Color.Transparent, appearance.accent.tint, Color.Transparent))
        onDrawBehind {
            val t = phase?.value ?: .35f
            val strength = if (home) 1f else .51f
            val left = Offset(width * (-.22f + t * .55f), size.height * .08f)
            val right = Offset(width * (1.22f - t * .36f), size.height * .37f)
            withTransform({ translate(left.x, left.y) }) {
                drawCircle(blue, radius, Offset.Zero, alpha = .85f * strength)
            }
            withTransform({ translate(right.x, right.y) }) {
                drawCircle(violet, radius * .85f, Offset.Zero, alpha = .75f * strength)
                if (home) repeat(3) { i ->
                    drawCircle(reflection, width * (.61f + i * .028f), Offset.Zero,
                        alpha = .21f - i * .05f, style = Stroke(1.dp.toPx()))
                }
            }
        }
    }
}

@Composable
fun Modifier.glass(selected: Boolean = false): Modifier {
    val tint = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(24.dp)
    if (LocalAppearance.current.contrast) {
        return background(Color(0xFF080B10), shape).border(1.dp, if (selected) tint else Color.White, shape)
    }
    val rim = Brush.linearGradient(
        0f to Color.White.copy(.87f), .22f to tint.copy(.24f), .55f to Color.White.copy(.08f),
        .92f to tint.copy(if (selected) .8f else .33f), 1f to Color.White.copy(.6f),
    )
    val body = Brush.linearGradient(
        listOf(if (selected) tint.copy(.23f) else Color.White.copy(.16f),
            Color(0xA00C1D34), Color(0x8A152037), Color.White.copy(.08f)),
    )
    return background(body, shape).border(1.dp, rim, shape)
}

@Composable
fun Brand(onSettings: (() -> Unit)?) {
    val tint = MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(26.dp)) {
            repeat(3) { index ->
                val x = size.width * (.12f + index * .29f)
                drawLine(tint.copy(1f - index * .19f), Offset(x, size.height * .8f),
                    Offset(x + size.width * .2f, size.height * .2f), size.width * .16f, StrokeCap.Round)
            }
        }
        Text("GYM TRACKER", Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.labelLarge,
            letterSpacing = 2.sp, color = tint)
        if (onSettings != null) TextButton(onSettings) { Text("Appearance") }
    }
}

@Composable
fun PlateEmblem() {
    val tint = MaterialTheme.colorScheme.primary
    val stark = LocalAppearance.current.contrast
    Canvas(Modifier.fillMaxWidth().height(174.dp)) {
        val r = size.minDimension * .39f
        val chrome = Brush.linearGradient(
            listOf(Color.White, tint, Color(0xFF245398), Color(0xFF9B8BFF), Color.White),
            center - Offset(r, r), center + Offset(r, r),
        )
        val depth = Brush.linearGradient(
            listOf(Color(0xFF254665), Color(0xFF060D26), Color(0xFF433E88)),
            center - Offset(r, r), center + Offset(r, r),
        )
        if (!stark) drawCircle(Brush.radialGradient(listOf(tint.copy(.34f), Color.Transparent), center, r * 2f), r * 2f)
        withTransform({ rotate(-26f); scale(.82f, 1f) }) {
            val shifted = center + Offset(r * .17f, 0f)
            if (!stark) {
                drawCircle(chrome, r, shifted)
                drawCircle(depth, r * .98f, shifted)
                drawCircle(chrome, r, center + Offset(r * .10f, 0f), style = Stroke(r * .045f))
            }
            drawCircle(if (stark) SolidColor(Color.Black) else depth, r)
            val rim = if (stark) SolidColor(Color.White) else chrome
            for (scale in listOf(.99f, .86f, .43f, .27f)) {
                drawCircle(rim, r * scale, style = Stroke(if (scale == .86f) r * .06f else r * .025f))
            }
            drawCircle(Color.Black, r * .24f)
            repeat(3) { i ->
                val d = Offset(.65f * r, .65f * r)
                drawArc(rim, 120f * i + 12f, 72f, false, center - d, androidx.compose.ui.geometry.Size(d.x * 2, d.y * 2),
                    style = Stroke(r * .13f, cap = StrokeCap.Round))
            }
        }
    }
}
