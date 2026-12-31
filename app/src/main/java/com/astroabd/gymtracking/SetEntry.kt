package com.astroabd.gymtracking

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.math.BigDecimal
import java.time.Instant

val Load.increment get() = when {
    unit == "lb" -> "5"
    equipment == "Dumbbell" -> "1"
    else -> "2.5"
}

private fun String.adjust(step: String, direction: Int): String {
    val value = replace(',', '.').toBigDecimalOrNull() ?: BigDecimal.ZERO
    return (value + step.toBigDecimal() * direction.toBigDecimal())
        .max(BigDecimal.ZERO).stripTrailingZeros().toPlainString()
}

@Composable
fun SetEntry(active: Session, load: Load, model: WorkoutViewModel) {
    val history by model.previous.collectAsStateWithLifecycle(initialValue = emptyList())
    val last = history.firstOrNull {
        it.name == active.selected && it.result.type == "Working" &&
            it.result.convention == load.convention && it.result.unit == load.unit
    }
    var typedWeight by rememberSaveable { mutableStateOf<String?>(null) }
    var typedReps by rememberSaveable { mutableStateOf<String?>(null) }
    val weight = typedWeight ?: last?.result?.weight.orEmpty()
    val reps = typedReps ?: last?.result?.reps?.toString().orEmpty()
    var adjustingReps by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    if (last != null) {
        val date = Instant.ofEpochMilli(last.startedAt).atZone(model.zone).toLocalDate()
        Text("Last working · $date · ${last.result.measurement()}", color = MaterialTheme.colorScheme.primary)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            weight, { typedWeight = it }, Modifier.weight(1f).onFocusChanged { if (it.isFocused) adjustingReps = false },
            label = { Text("Weight (${load.unit})") }, singleLine = true,
            textStyle = MaterialTheme.typography.headlineMedium,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        OutlinedTextField(
            reps, { typedReps = it }, Modifier.weight(1f).onFocusChanged { if (it.isFocused) adjustingReps = true },
            label = { Text("Reps") }, singleLine = true,
            textStyle = MaterialTheme.typography.headlineMedium,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }
    fun step(direction: Int) {
        if (adjustingReps) typedReps = (typedReps ?: reps).adjust("1", direction)
        else typedWeight = (typedWeight ?: weight).adjust(load.increment, direction)
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        TextButton({ focus.clearFocus(); adjustingReps = !adjustingReps }) {
            Text(if (adjustingReps) "Adjust weight" else "Adjust reps")
        }
        FilledTonalIconButton({ step(-1) }) { Text("−", style = MaterialTheme.typography.titleLarge) }
        val update by rememberUpdatedState<(Int) -> Unit> { direction -> step(direction) }
        Column(
            Modifier.weight(1f).heightIn(min = 48.dp).semantics(mergeDescendants = true) {}.pointerInput(adjustingReps) {
                var drag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = { if (kotlin.math.abs(drag) > 16.dp.toPx()) update(if (drag > 0) 1 else -1) },
                ) { change, distance -> change.consume(); drag += distance }
            }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Text(if (adjustingReps) "1 rep" else "${load.increment} ${load.unit}", color = MaterialTheme.colorScheme.primary)
            Text("Swipe to adjust", style = MaterialTheme.typography.labelSmall)
        }
        FilledTonalIconButton({ step(1) }) { Text("+", style = MaterialTheme.typography.titleLarge) }
    }
    active.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Button(
        onClick = {
            focus.clearFocus()
            model.record(weight, reps)
        },
        enabled = !active.saving,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) { Text("Log set", style = MaterialTheme.typography.titleMedium) }
}
