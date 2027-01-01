package com.astroabd.gymtracking

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.SweepGradient
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.withSave
import androidx.core.graphics.toColorInt
import kotlin.math.min

/** The hybrid prototype uses a 350 by 140 stage. All the parts below share that coordinate system. */
@Composable
fun LiftArt(
    modifier: Modifier, kind: String, load: Float, disks: List<Float>?, unit: String,
    hero: Boolean = false, lift: () -> Float = { 0f },
) {
    val style = LocalAppearance.current
    val metal = remember(style) { Metal(style.accent.tint.toArgb(), style.contrast) }
    val tower = if (kind == "Cable" || kind == "Machine") rememberSelector(kind, load, unit, style.simple) else null
    val offset = remember(kind) { Animatable(0f) }
    var previous by remember(kind) { mutableFloatStateOf(load) }
    LaunchedEffect(kind, load, style.simple) {
        val delta = load - previous
        previous = load
        if (tower == null && kind != "Plate machine" && !style.simple && delta != 0f) {
            offset.snapTo(if (delta > 0) -6f else 6f)
            offset.animateTo(0f, tween(210))
        } else offset.snapTo(0f)
    }
    Canvas(modifier.graphicsLayer()) {
        val scale = min(size.width / (if (hero) 235 else 350), size.height / (if (hero) 224 else 140))
        drawIntoCanvas { target ->
            target.nativeCanvas.withSave {

                translate(size.width / 2, size.height / 2)
                scale(scale, scale)
                translate(0f, offset.value)
                when {
                    tower != null -> tower.draw(this, kind == "Cable", style.accent.tint.toArgb(), style.contrast)
                    kind == "Plate machine" -> metal.plateMachine(this, lift())
                    else -> {
                        rotate(if (hero) -40f else -6f)
                        translate(0f, (0.5f - lift()) * 11f)
                        metal.freeWeight(this, kind == "Dumbbell", hero, load, disks, unit)
                    }
                }
            }
        }
    }
}

private fun inks(vararg colors: String) = colors.map { "#$it".toColorInt() }.toIntArray()

private class Metal(private val tint: Int, private val contrast: Boolean) {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val steel = inks("e3feff","658ca6","112635","59738a","deffff","faffff","7a92a2","334057",
        "0e101c","070c17","212e45","829ab2","e1eaff","405174","141d33","45bafb")
    private val rubber = inks("95defd","364459","0a1121","1c324f","445575","212d40","0e1420",
        "080d15","11132e","202949","0a1626","172035","487fbb")
    private val glint = inks("6691bf","faffff","465675","040b1e","91d6ff","ecf6ff","4b7293",
        "0e1930","45799a","efffff","325890","162d53","6691bf")
    private val graphite = inks("7289a3","293851","111d30","091120","060c16","1a2639","1e384a")
    private val black = 0xff030918.toInt()
    private val white = 0xffebfbff.toInt()
    private var ratio = .30f

    private fun ink(color: Int, shader: Shader? = null, stroke: Float = 0f): Paint = pen.apply {
        this.color = color
        this.shader = if (contrast) null else shader
        style = if (stroke > 0) Paint.Style.STROKE else Paint.Style.FILL
        strokeWidth = stroke
    }

    private fun finish(r: Float, palette: IntArray) =
        LinearGradient(0f, -r, 0f, r, palette, null, Shader.TileMode.CLAMP)

    private fun Canvas.disc(x: Float, r: Float, finish: Paint) =
        drawOval(x - r * ratio, -r, x + r * ratio, r, finish)

    private fun Canvas.tube(x: Float, length: Float, radius: Float, dark: Boolean = false) {
        val body = ink(if (dark) black else white, finish(radius, if (dark) rubber else steel))
        disc(x + length, radius, body)
        drawRect(x, -radius, x + length, radius, body)
        disc(x, radius, body)
    }

    private fun Canvas.plate(x: Float, r: Float, width: Float, label: String, unit: String) {
        val chrome = SweepGradient(x, 0f, glint, null)
        tube(x, width, r, true)
        disc(x + width - 1, r, ink(white, chrome, .85f))
        disc(x, r, ink(black, finish(r, graphite)))
        disc(x, r, ink(white, chrome, 1.65f))
        disc(x, r * .93f, ink(white, chrome, .65f))
        disc(x, r * .84f, ink(tint, stroke = 1f))
        disc(x, r * .54f, ink(white, chrome, 1f))
        disc(x, r * .39f, ink(white, chrome))
        disc(x, r * .3f, ink(black))
        if (label.isNotEmpty()) withSave {
            translate(x, 0f)
            scale(ratio, 1f)
            val font = ink(white)
            font.textAlign = Paint.Align.CENTER
            font.isFakeBoldText = true
            font.textSize = r * .22f
            drawText(label, 0f, -r * .59f, font)
            font.textSize = r * .14f
            drawText(unit.uppercase(), 0f, r * .75f, font)
        }
    }

    fun freeWeight(c: Canvas, dumbbell: Boolean, hero: Boolean, load: Float, disks: List<Float>?, unit: String) = with(c) {
        ratio = if (hero) .67f else if (dumbbell) .51f else .30f
        val span = if (dumbbell) 44f else 78f
        // An empty input is a preview. An explicit bare bar has zero plates.
        val stack = when {
            dumbbell -> List(3) { load }
            disks != null -> disks
            else -> listOf(0f, 0f)
        }
        fun kilos(value: Float) = if (value == 0f) 20f else value * if (unit == "kg") 1f else .454f
        val widths = stack.map { if (dumbbell) 14f else if (kilos(it) >= 15) 13f else 8f }
        val edge = span + widths.sum() + widths.size
        val end = if (dumbbell) edge else maxOf(edge + 25f, 161f)
        val factor = if (dumbbell) (if (hero) 1f else 1.12f) else min(1f, 167f / end)
        scale(factor, factor)
        fun radius(i: Int): Float {
            if (dumbbell) return (if (hero) 51f else 40f + min(load, 35f) * .28f) - if (i == 2) 3 else 0
            val kg = kilos(stack[i])
            return when { kg >= 14 -> 52f; kg >= 9 -> 45f; kg >= 4 -> 36f; else -> 27f }
        }
        if (!dumbbell) tube(span, end - span, 8f)
        var x = edge
        for (i in stack.indices.reversed()) {
            x -= widths[i]
            plate(x, radius(i), widths[i], "", unit)
            x--
        }
        tube(span - 6, 9f, 13f)
        val grip = if (dumbbell) 9f else 5.5f
        tube(-span, span * 2, grip)
        for (j in 12 until (span * 2).toInt() - 10 step 2) {
            drawLine(j - span, -grip, j - span - 3, grip, ink(0x79000615, stroke = .6f))
        }
        tube(-span - 4, 9f, 13f)
        x = span
        for (i in stack.indices) {
            x += widths[i] + 1
            val label = if (stack[i] == 0f) "" else stack[i].toBigDecimal().stripTrailingZeros().toPlainString()
            plate(-x, radius(i) * if (hero) 1.12f else 1f, widths[i], label, unit)
        }
        if (!dumbbell) {
            tube(-end, end - edge + 1, 8.5f)
            for (j in 3 until (end - edge).toInt() step 2) disc(-end + j, 8.5f, ink(0x66000912, stroke = .65f))
        }
        disc(-end, if (dumbbell) 14f else 8f, ink(white, SweepGradient(-end, 0f, glint, null)))
        disc(-end, if (dumbbell) 11f else 6f, ink(black))
        disc(-end, if (dumbbell) 9f else 5f, ink(tint, stroke = 1f))
    }

    fun plateMachine(c: Canvas, level: Float) = with(c) {
        ratio = .72f
        fun rail(ax: Float, ay: Float, bx: Float, by: Float, width: Float) {
            drawLine(ax, ay, bx, by, ink(black, stroke = width + 3f))
            drawLine(ax, ay, bx, by, ink(white, finish(65f, steel), width))
            drawLine(ax - 1, ay, bx - 1, by, ink(tint, stroke = 1.65f))
        }
        rail(-105f, 58f, 107f, 58f, 9f)
        rail(-94f, 52f, 52f, -54f, 10f)
        rail(52f, -54f, 92f, 55f, 10f)
        withSave {
            translate(-40f + 60 * level, 14f - 43 * level)
            tube(-12f, 66f, 7f)
            plate(-10f, 38f, 14f, "", "")
            plate(-25f, 37f, 14f, "", "")
        }
    }
}
