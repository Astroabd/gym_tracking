package com.astroabd.gymtracking

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.temporal.ChronoField

@Composable
fun WorkoutCards(
    active: Session, model: WorkoutViewModel,
    entries: SaveableStateHolder, configure: () -> Unit,
) {
    val grouped = active.sets.groupBy { it.exercisePosition }
    active.order.forEach { index ->
        val name = active.exercises[index]
        if (active.plan.any { it.position == index && it.skipped }) {
            Text("$name · Skipped")
            return@forEach
        }
        val sets = grouped[index].orEmpty()
        val open = active.position == index
        Column(
            Modifier.fillMaxWidth().glass(open).padding(horizontal = 14.dp, vertical = if (open) 14.dp else 7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!open) {
                    val kind = model.loads.forExercise(name).equipment
                    if (kind != "Bodyweight") LiftArt(Modifier.size(46.dp, 38.dp), kind, 0f, null, "")
                    Spacer(Modifier.width(10.dp))
                }
                Text(name, style = if (open) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
                        .clickable { model.expand(index) }.padding(vertical = 8.dp))
                Text(if (open) "Set ${sets.size + 1}  ⌃" else "${sets.size} done  ⌄",
                    Modifier.glass().clickable { model.expand(index) }.padding(horizontal = 13.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.labelLarge)
            }
            if (open) {
                model.pins[name]?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                model.library.custom.firstOrNull { it.name == name }?.instructions?.takeIf(String::isNotBlank)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
                val load = model.loads.forExercise(name)
                entries.SaveableStateProvider("$index:$name:$load") { SetEntry(active, load, model, sets) }
            } else sets.lastOrNull()?.let { Result(it, model) }
        }
    }
    if (active.exercises.isNotEmpty() || active.redo.isNotEmpty()) {
        Row(Modifier.fillMaxWidth()) {
            RestControl(active, model)
            PairControl(active, model)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton({ model.reverse(false) }, enabled = !active.saving && active.undo.isNotEmpty()) { Text("Undo") }
            TextButton({ model.reverse(true) }, enabled = !active.saving && active.redo.isNotEmpty()) { Text("Redo") }
            Spacer(Modifier.weight(1f))
            if (active.selected != null) TextButton(configure) { Text("Load settings") }
        }
    }
}

@Composable
private fun Result(set: CompletedSet, model: WorkoutViewModel) {
    val color = if (LocalAppearance.current.contrast) Color(0xff103A43) else Color(0x94205260)
    Row(Modifier.background(color, RoundedCornerShape(14.dp))
        .clickable { model.edit(set) }.padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text("✓  ", color = Color(0xff75ffcf))
        Text("${set.type} · ${set.measurement()}", color = Color(0xffb3fff0), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun ResultsStrip(rows: List<CompletedSet>, model: WorkoutViewModel) {
    if (rows.isEmpty()) return
    var full by rememberSaveable { mutableStateOf(false) }
    if (full) {
        TextButton({ full = false }) { Text("Hide table") }
        rows.forEachIndexed { index, row ->
            Row(Modifier.fillMaxWidth().clickable { model.edit(row) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Set ${index + 1}", Modifier.weight(.9f), style = MaterialTheme.typography.labelLarge)
                Text(row.type, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                Text(row.measurement(), Modifier.weight(1.7f), color = MaterialTheme.colorScheme.primary)
            }
            HorizontalDivider(color = Color.White.copy(.14f))
        }
    } else Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState(), reverseScrolling = true),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { Result(it, model) }
        }
        TextButton({ full = true }) { Text("All sets") }
    }
}

@Composable
fun Week(model: WorkoutViewModel, workouts: List<HistoryEntry>) {
    fun day(at: Long) = Instant.ofEpochMilli(at).atZone(model.zone).toLocalDate()
    val today = day(model.now())
    val monday = today.with(ChronoField.DAY_OF_WEEK, 1)
    val trained = workouts.map { day(it.workout.startedAt) }.toSet()
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        repeat(7) { i ->
            val date = monday.plusDays(i.toLong())
            val current = date == today
            val ink = MaterialTheme.colorScheme.primary
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(date.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.labelMedium, color = Color(0xffc7d9ec))
                Spacer(Modifier.height(6.dp))
                val shape = RoundedCornerShape(50)
                val style = when {
                    current -> Modifier.background(ink, shape)
                    date in trained -> Modifier.glass()
                    else -> Modifier
                }
                Box(style.size(34.dp), contentAlignment = Alignment.Center) {
                    Text(if (date in trained && !current) "✓" else date.dayOfMonth.toString(),
                        color = if (current) Color.Black else if (date in trained) ink else Color.White, fontSize = 14.sp)
                }
            }
        }
    }
}
