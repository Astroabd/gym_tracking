package com.astroabd.gymtracking

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.math.BigDecimal

private fun BigDecimal.label() = stripTrailingZeros().toPlainString()

private data class Setup(val label: String, val plates: Int = 0, val choices: List<BigDecimal> = emptyList())

private fun setup(load: Load, bar: BigDecimal, total: BigDecimal): Setup {
    val plates = if (load.unit == "kg") listOf("20", "15", "10", "5", "2.5", "1.25")
        else listOf("45", "25", "10", "5", "2.5")
    val step = plates.minOf { it.toBigDecimal() } * BigDecimal(2)
    val extra = total - bar
    if (extra.signum() < 0) return Setup("Below bar weight", choices = listOf(bar))
    if (extra.signum() == 0) return Setup("Bar only · ${bar.label()} ${load.unit}")
    val remainder = extra.remainder(step)
    if (remainder.signum() != 0) {
        val low = total - remainder
        return Setup("Keep exact or use", choices = listOf(low, low + step).sortedBy { (total - it).abs() })
    }

    val side = extra.divide(BigDecimal(2))
    var rest = side
    val parts = mutableListOf<String>()
    var count = 0
    for (plate in plates) {
        val (copies, left) = rest.divideAndRemainder(plate.toBigDecimal())
        rest = left
        if (copies.signum() == 0) continue
        count += copies.min(BigDecimal.TEN).toInt()
        parts += if (copies.compareTo(BigDecimal.ONE) == 0) plate else "${copies.label()} × $plate"
    }
    return Setup("${side.label()} ${load.unit} per side · ${parts.joinToString(" + ")}", count)
}


@Composable
fun Equipment(load: Load, bar: BigDecimal, weight: String, choose: (String) -> Unit) {
    if (load.equipment == "Bodyweight") return
    val parsed = validatedSet(weight, "1")?.weight?.toBigDecimal()
    val value = parsed ?: BigDecimal.ZERO
    val setup = remember(load, bar, parsed) {
        if (load.equipment == "Barbell" && parsed != null) setup(load, bar, value) else null
    }
    val simple = LocalAppearance.current.simple
    val tint = MaterialTheme.colorScheme.primary
    val plateMachine = load.equipment == "Plate machine"
    val depicted = if (load.convention == Convention.MachineTotal) value.divide(BigDecimal(2)) else value
    val amount = depicted.toFloat().coerceIn(0f, 1000f)
    val loadFraction = amount / (amount + if (load.equipment == "Dumbbell") 22f else 70f)
    val level = if (simple) null else animateFloatAsState(loadFraction, tween(180), label = "Load")
    val description = "${load.equipment} · ${depicted.label()} ${load.unit}" +
        (if (plateMachine) " per side" else "") + (if (simple) " · still" else "")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(112.dp, 60.dp).semantics { contentDescription = description }) {
            val fraction = level?.value ?: loadFraction
            val steel = if (simple) SolidColor(Color.White) else Brush.verticalGradient(
                listOf(tint, Color(0xFF4687AE), Color.White, Color(0xFF31537F), tint),
                startY = size.height * .18f, endY = size.height * .85f,
            )
            when (load.equipment) {
                "Barbell", "Smith", "Dumbbell" -> drawFreeWeight(
                    load.equipment == "Dumbbell", fraction, steel, tint, setup?.plates,
                )
                "Plate machine" -> drawLever(fraction, steel, tint)
                else -> drawStack(fraction, steel, tint)
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            val fallback = if (plateMachine) "${depicted.label()} ${load.unit} per side" else load.equipment
            Text(setup?.label ?: fallback, style = MaterialTheme.typography.bodyMedium)
            if (setup != null && setup.choices.isNotEmpty()) {
                setup.choices.forEachIndexed { index, total ->
                    TextButton({ choose(total.label()) }) {
                        Text("${total.label()} ${load.unit}" + if (index == 0) " · nearest" else "")
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawFreeWeight(dumbbell: Boolean, fraction: Float, steel: Brush, tint: Color, plates: Int?) {
    val y = size.height * (.63f - .29f * fraction)
    val reach = size.width * if (dumbbell) .34f else .49f
    drawLine(steel, Offset(center.x - reach, y), Offset(center.x + reach, y), 5.dp.toPx(), StrokeCap.Round)
    val count = if (dumbbell) 2 else plates?.coerceAtMost(5) ?: (1 + fraction * 4).toInt()
    for (side in listOf(-1, 1)) {
        repeat(count) { i ->
            val w = if (dumbbell) 10.dp.toPx() else 5.dp.toPx()
            val h = size.height * (.44f + .27f * fraction - .055f * i)
            val x = center.x + side * (reach * .47f + (w + 1.dp.toPx()) * i)
            drawRoundRect(steel, Offset(x - w / 2, y - h / 2), Size(w, h), CornerRadius(2.dp.toPx()))
            drawLine(tint, Offset(x - w / 2, y - h * .38f), Offset(x - w / 2, y + h * .38f), 1.dp.toPx())
        }
    }
}

private fun DrawScope.drawStack(fraction: Float, steel: Brush, tint: Color) {
    for (side in listOf(-1, 1)) {
        val x = center.x + side * 16.dp.toPx()
        drawLine(steel, Offset(x, 4.dp.toPx()), Offset(x, size.height - 4.dp.toPx()), 3.dp.toPx())
    }
    val count = (fraction * 8).toInt()
    repeat(8) { i ->
        val raised = i < count
        val y = (15 + i * 5).dp.toPx() - if (raised) fraction * 12.dp.toPx() else 0f
        drawRoundRect(if (raised) SolidColor(tint) else steel, Offset(center.x - 26.dp.toPx(), y),
            Size(52.dp.toPx(), 4.dp.toPx()), CornerRadius(2.dp.toPx()))
    }
}

private fun DrawScope.drawLever(fraction: Float, steel: Brush, tint: Color) {
    val pivot = Offset(size.width * .2f, size.height * .76f)
    val hub = Offset(size.width * .69f, size.height * (.67f - fraction * .4f))
    val base = Offset(size.width * .86f, pivot.y)
    drawLine(steel, pivot, base, 5.dp.toPx(), StrokeCap.Round)
    drawLine(steel, pivot, hub, 6.dp.toPx(), StrokeCap.Round)
    drawCircle(tint, 5.dp.toPx(), pivot)
    drawCircle(steel, (11 + fraction * 10).dp.toPx(), hub)
    drawCircle(Color(0xFF11213B), (8 + fraction * 10).dp.toPx(), hub)
    drawCircle(tint, 4.dp.toPx(), hub)
}
