package com.astroabd.gymtracking

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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
fun SetEntry(active: Session, load: Load, model: WorkoutViewModel, sets: List<CompletedSet>) {
    val rows by remember(active.selected) {
        model.prior(requireNotNull(active.selected))
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val last = rows.firstOrNull {
        it.result.type == "Working" && it.result.convention == load.convention && it.result.unit == load.unit
    }
    val latest = rows.firstOrNull()?.result?.workoutId
    val card = active.plan.find { it.position == active.position && !it.skipped }
    val index = card?.progress(active.sets)
    val planned = card?.targets?.getOrNull(requireNotNull(index))?.row(active.workout.id, active.position)
    if (last != null && planned == null) {
        if (latest != last.result.workoutId) Text("Latest workout had no compatible working set")
        val date = Instant.ofEpochMilli(last.startedAt).atZone(model.zone).toLocalDate()
        Text("Last working · $date · ${last.result.measurement()}", color = MaterialTheme.colorScheme.primary)
    }
    if (card != null && planned != null) {
        Text("Planned ${requireNotNull(index) + 1} of ${card.targets.size} · ${planned.type} · ${planned.measurement()}")
        TextButton({ model.stopSequence(active) }) { Text("Stop replay") }
    } else if (latest != null) {
        TextButton({ model.sequence(active, requireNotNull(active.selected)) }) { Text("Plan previous sequence") }
    }
    key(planned?.id, index) {
        val effective = if (planned == null) load else load.copy(unit = planned.unit, convention = planned.convention)
        TargetFields(active, effective, model, last?.result, planned, sets)
    }
}

@Composable
private fun TargetFields(
    active: Session, load: Load, model: WorkoutViewModel, suggestion: CompletedSet?, planned: CompletedSet?,
    sets: List<CompletedSet>,
) {
    var typedWeight by rememberSaveable { mutableStateOf<String?>(null) }
    var typedReps by rememberSaveable { mutableStateOf<String?>(null) }
    val weight = typedWeight ?: planned?.weight ?: suggestion?.weight.orEmpty()
    val reps = typedReps ?: planned?.reps?.toString() ?: suggestion?.reps?.toString().orEmpty()
    val focus = LocalFocusManager.current

    if (planned != null && suggestion != null && suggestion.unit == load.unit && suggestion.convention == load.convention) {
        TextButton({ typedWeight = suggestion.weight }) { Text("Use previous · ${suggestion.weight} ${suggestion.unit}") }
    }
    Equipment(load, model.loads.bar(load.unit), weight) {
        typedWeight = it
        focus.clearFocus()
    }
    fun adjustWeight(direction: Int) { typedWeight = (typedWeight ?: weight).adjust(load.increment, direction) }
    fun adjustReps(direction: Int) { typedReps = (typedReps ?: reps).adjust("1", direction) }
    val prompt = when (load.convention) {
        Convention.MachineTotal -> "Total"
        Convention.Side -> "Per side"
        else -> "Weight"
    }
    val fields: @Composable (Modifier) -> Unit = { bounds ->
        Dial(bounds, "$prompt (${load.unit})", "weight", KeyboardType.Decimal, weight, { typedWeight = it }, { direction -> adjustWeight(direction) })
        Dial(bounds, "Reps", "reps", KeyboardType.Number, reps, { typedReps = it }, { direction -> adjustReps(direction) })
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stack = maxWidth < (200f + 126f * LocalDensity.current.fontScale).dp
        if (stack) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { fields(Modifier.fillMaxWidth()) }
        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { fields(Modifier.weight(1f)) }
    }
    if (active.change == null) active.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    ResultsStrip(sets, model)
    PrimaryAction("Log set", !active.saving, checkmark = true) {
        focus.clearFocus()
        model.record(weight, reps, planned)
    }
}

@Composable
private fun Dial(
    modifier: Modifier, label: String, name: String, keyboard: KeyboardType, value: String, change: (String) -> Unit, step: (Int) -> Unit,
) {
    val update by rememberUpdatedState(step)
    val color = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(19.dp)
    Column(
        modifier.background(if (LocalAppearance.current.contrast) Color.Black else Color(0xE0061226), shape).border(1.dp, Color(0x5067B5ED), shape)
            .padding(vertical = 6.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val start = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var horizontal = false
                    var distance = 0f
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == start.id } ?: break
                        val delta = change.position - start.position
                        if (!horizontal && kotlin.math.abs(delta.y) > viewConfiguration.touchSlop) break
                        if (kotlin.math.abs(delta.x) > viewConfiguration.touchSlop) horizontal = true
                        if (horizontal) {
                            distance = delta.x
                            change.consume()
                        }
                        if (!change.pressed) {
                            if (kotlin.math.abs(distance) > 24.dp.toPx()) update(if (distance > 0) 1 else -1)
                            break
                        }
                    }
                }
            }, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            BasicTextField(
                value, change, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                textStyle = MaterialTheme.typography.titleLarge.copy(
                    color = Color.White, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold,
                    fontSize = (if (value.length >= 5) 17 else if (value.length >= 4) 20 else 25).sp,
                ), cursorBrush = SolidColor(color),
                decorationBox = { input ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(label, style = MaterialTheme.typography.labelMedium, color = Color(0xffccdfec))
                        Box(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 47.dp), contentAlignment = Alignment.Center) {
                            if (value.isBlank()) Text("—", color = Color(0xff9fbed5))
                            Box(Modifier.fillMaxWidth()) { input() }
                        }
                    }
                },
            )
            Row(Modifier.fillMaxWidth().align(Alignment.BottomCenter), Arrangement.SpaceBetween, Alignment.Bottom) {
                // Buttons overlay the ends of the value row while the center stays editable.
                DialStep("Decrease $name", "−") { step(-1) }
                DialStep("Increase $name", "+") { step(1) }
        }
        }
    }
}

@Composable
private fun DialStep(label: String, symbol: String, click: () -> Unit) {
    Box(Modifier.size(48.dp).semantics { contentDescription = label }.clickable(onClick = click),
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(39.dp).glass(), contentAlignment = Alignment.Center) {
            Text(symbol, fontSize = 23.sp, color = MaterialTheme.colorScheme.primary)
        }
    }
}
