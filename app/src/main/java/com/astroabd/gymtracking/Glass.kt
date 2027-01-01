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
import androidx.compose.ui.draw.clip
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
    val style = LocalAppearance.current
    if (style.contrast) return background(Color.Black)
    val motion = if (home && !style.simple) rememberInfiniteTransition(label = "Light").animateFloat(
        0f, 1f, infiniteRepeatable(tween(8400), RepeatMode.Reverse), label = "Drift",
    ) else null
    return graphicsLayer {
        // Keep the gradients and ribbon paths in one layer while the foreground scrolls.
        compositingStrategy = CompositingStrategy.Offscreen
        if (motion != null) {
            scaleY = 1.04f
            translationY = (motion.value - .5f) * size.height * .028f
        }
    }.background(Color(0xff030610)).drawWithCache {
        val w = size.width
        val h = size.height
        fun glow(x: Float, y: Float, r: Float, color: Color) =
            Brush.radialGradient(listOf(color, Color.Transparent), Offset(w * x, h * y), r * w)
        val top = glow(.92f, .14f, .59f, Color(0x9b3558cc))
        val pool = glow(.16f, .35f, .62f, Color(0xb70078b7))
        val violet = glow(.93f, .54f, .63f, Color(0x8e5c40d1))
        val floor = glow(.5f, 1f, .47f, Color(0x773064ad))
        val bands = listOf(
            Ribbon(if (home) 290f else 235f, if (home) -39f else -31f, 1f, style.accent.tint),
            Ribbon(if (home) 430f else 400f, -27f, .61f, Color(0xffaa83ff)),
            Ribbon(595f, -20f, .7f, style.accent.tint),
            Ribbon(843f, 7f, .65f, Color(0xff8c84ff)),
        )
        onDrawBehind {
            drawRect(top)
            drawRect(pool)
            drawRect(violet)
            drawRect(floor)
            withTransform({ scale(w / 392, h / 852, Offset.Zero) }) {
                bands.forEach { it.draw(this, 0f) }
            }
        }
    }
}

private class Ribbon(val y: Float, val angle: Float, val depth: Float, tint: Color) {
    private val light = Brush.horizontalGradient(listOf(Color(0xff3973ff), tint, Color.White, tint, Color(0xff5353dc)), -260f, 260f)
    private fun path(t: Float) = Path().apply {
        moveTo(-470f, -28 - 125*t)
        cubicTo(-180f, 162*t + 42, -26f, 68 - 86*t, 68f, 8 + 38*t)
        cubicTo(159f, -52 + 162*t, 272f, 90*t - 91, 470f, 5 + 98*t)
    }
    private val lines = listOf(0f, .035f, .09f, .22f, .44f, .72f, .9f, .96f, 1f).map(::path)
    private val sheet = Path().apply {
        addPath(lines.first())
        lineTo(470f, 103f)
        cubicTo(272f, -1f, 159f, 110f, 68f, 46f)
        cubicTo(-26f, -18f, -180f, 204f, -470f, -153f)
        close()
    }
    fun draw(scope: androidx.compose.ui.graphics.drawscope.DrawScope, shift: Float) = with(scope) {
        withTransform({
            translate(210f, y + shift)
            rotate(angle, Offset.Zero)
            scale(1f, depth, Offset.Zero)
        }) {
            drawPath(sheet, light, alpha = .115f)
            for (edge in listOf(lines.first(), lines.last())) {
                drawPath(edge, light, alpha = .08f, style = Stroke(21f))
                drawPath(edge, light, alpha = .22f, style = Stroke(6f))
                drawPath(edge, light, alpha = .86f, style = Stroke(1.25f))
            }
            lines.forEach { drawPath(it, light, alpha = .16f, style = Stroke(.7f)) }
        }
    }
}

@Composable
fun Modifier.glass(selected: Boolean = false): Modifier {
    val tint = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(27.dp)
    if (LocalAppearance.current.contrast) return background(Color.Black, shape).border(1.dp, Color.White, shape)
    val rim = Brush.linearGradient(
        0f to Color.White, .2f to tint.copy(.24f), .48f to Color.White.copy(.65f),
        .7f to Color(0x509790ff), 1f to Color.White.copy(.7f),
    )
    val body = Brush.linearGradient(
        listOf(Color(0x84406683), Color(0x990b1c34), Color(0x85091730), Color(0x9817284e)),
    )
    val sheen = Brush.linearGradient(listOf(Color.Transparent, tint.copy(if (selected) .13f else .04f),
        Color.Transparent, Color(0x0ae7f5ff), Color.Transparent))
    return background(body, shape).background(sheen, shape)
        .border(3.dp, Color(0x17e3f8ff), shape).border(1.dp, rim, shape)
}

@Composable
fun PrimaryAction(title: String, enabled: Boolean, checkmark: Boolean = false, click: () -> Unit) {
    val tint = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(30.dp)
    val brush = Brush.linearGradient(listOf(Color(0xffd3ffff), tint, tint, Color(0xff52cffa)))
    Box(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(shape).background(brush)
            .border(1.dp, Color(0xaaffffff), shape)
            .clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = click),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (checkmark) Text("✓  ", color = Color(0xff041c2c), fontSize = 21.sp)
            Text(title, color = Color(0xff041c2c), style = MaterialTheme.typography.titleMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        }
    }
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
