package com.astroabd.gymtracking

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.math.BigDecimal

private fun BigDecimal.label() = stripTrailingZeros().toPlainString()

private data class Setup(val label: String, val plates: List<Float> = emptyList(), val choices: List<BigDecimal> = emptyList())

private fun setup(load: Load, bar: BigDecimal, total: BigDecimal): Setup {
    val plates = if (load.unit == "kg") listOf("20", "15", "10", "5", "2.5", "1.25")
        else listOf("45", "25", "10", "5", "2.5")
    val step = plates.minOf { it.toBigDecimal() } * BigDecimal(2)
    val extra = total - bar
    if (extra.signum() < 0) return Setup("Below bar weight", choices = listOf(bar))
    if (extra.signum() == 0) return Setup("Bar only · ${bar.label()} ${load.unit}", emptyList())
    val remainder = extra.remainder(step)
    if (remainder.signum() != 0) {
        val low = total - remainder
        return Setup("Keep exact or use", choices = listOf(low, low + step).sortedBy { (total - it).abs() })
    }

    val side = extra.divide(BigDecimal(2))
    var rest = side
    val parts = mutableListOf<String>()
    val disks = mutableListOf<Float>()
    for (plate in plates) {
        val (copies, left) = rest.divideAndRemainder(plate.toBigDecimal())
        rest = left
        if (copies.signum() == 0) continue
        repeat(copies.min(BigDecimal.TEN).toInt().coerceAtMost(8 - disks.size)) { disks += plate.toFloat() }
        parts += if (copies.compareTo(BigDecimal.ONE) == 0) plate else "${copies.label()} × $plate"
    }
    return Setup("${side.label()} ${load.unit} per side · ${parts.joinToString(" + ")}", disks)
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
    val plateMachine = load.equipment == "Plate machine"
    val depicted = if (load.convention == Convention.MachineTotal) value.divide(BigDecimal(2)) else value
    val amount = depicted.toFloat().coerceIn(0f, 1000f)
    val loadFraction = amount / (amount + if (load.equipment == "Dumbbell") 22f else 70f)
    val level = if (simple) null else animateFloatAsState(loadFraction, tween(180), label = "Load")
    val description = "${load.equipment} · ${depicted.label()} ${load.unit}" +
        (if (plateMachine) " per side" else "") + (if (simple) " · still" else "")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        LiftArt(Modifier.fillMaxWidth().height(132.dp).semantics { contentDescription = description },
            load.equipment, amount, setup?.plates, load.unit) { level?.value ?: loadFraction }
        val fallback = when {
            plateMachine && parsed != null -> "${depicted.label()} ${load.unit} per side"
            load.equipment == "Barbell" -> "${bar.label()} ${load.unit} bar"
            load.convention.label.isNotBlank() -> load.convention.label.replaceFirstChar { it.uppercase() }
            else -> load.equipment
        }
        Text(setup?.label ?: fallback, style = MaterialTheme.typography.labelLarge)
        if (setup != null && setup.choices.isNotEmpty()) {
            Row {
                setup.choices.forEachIndexed { index, total ->
                    TextButton({ choose(total.label()) }) {
                        Text("${total.label()} ${load.unit}" + if (index == 0) " · nearest" else "")
                    }
                }
            }
        }
    }
}
