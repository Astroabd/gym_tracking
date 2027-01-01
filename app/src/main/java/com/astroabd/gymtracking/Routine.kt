package com.astroabd.gymtracking

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray

@Entity
data class Routine(@PrimaryKey val name: String, val content: String) {
    fun cards(library: ExerciseIndex): List<Pair<String,List<Target>>> {
        val array = JSONArray(content)
        return List(array.length()) { i ->
            val card = array.getJSONArray(i)
            library.canonical(card.getString(0)) to TargetCodec().decode(card.getString(1))
        }
    }
}

@Composable
fun ChooseMovement(model: WorkoutViewModel, close: () -> Unit, choose: (String) -> Unit) {
    var search by remember { mutableStateOf("") }
    BackHandler(onBack = close)
    OutlinedTextField(search, { search = it }, label = { Text("Find exercise") }, singleLine = true)
    TextButton(close) { Text("Cancel") }
    LazyColumn {
        items(model.library.items.filter { it.matches(search) }) { item ->
            TextButton({ choose(item.name) }, Modifier.fillMaxWidth()) { Text(item.name) }
        }
    }
}

@Composable
fun RoutineEditor(model: WorkoutViewModel, source: Session? = null, original: Routine? = null, close: () -> Unit) {
    val routines by model.routines.collectAsStateWithLifecycle(initialValue = null)
    var name by remember { mutableStateOf(original?.name.orEmpty()) }
    var cards by remember {
        mutableStateOf(original?.cards(model.library) ?: source?.order.orEmpty().mapNotNull { i ->
            val session = requireNotNull(source)
            val actual = session.sets.filter { it.exercisePosition == i }.map { it.target() }
            val planned = session.plan.find { it.position == i }
            val rows = if (session.workout.finishedAt == null && planned?.skipped == false) planned.targets else actual
            if (rows.isEmpty()) null else session.exercises[i] to rows
        })
    }
    var adding by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    BackHandler { if (!saving) close() }
    if (adding) {
        ChooseMovement(model, { adding = false }) { exercise ->
            val load = model.loads.forExercise(exercise)
            cards = cards + (exercise to listOf(Target("", 8, load.unit, "Working", load.convention)))
            adding = false
        }
        return
    }
    fun save() {
        saving = true
        val content = JSONArray()
        cards.forEach { (exercise, rows) -> content.put(JSONArray().put(exercise).put(TargetCodec().encode(rows))) }
        model.saveRoutine(Routine(name.trim(), content.toString())) {
            saving = false
            if (it) close() else error = true
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(close, enabled = !saving) { Text("Cancel") }
        Button({
            if (routines.orEmpty().any { it.name == name.trim() }) confirming = true else save()
        }, enabled = routines != null && !saving && name.isNotBlank() && cards.isNotEmpty() &&
            cards.all { card -> card.second.all { validatedSet(it.weight, it.reps.toString()) != null } }
        ) { Text("Save routine") }
    }
    if (error) Text("Could not save routine. Try again.")
    if (confirming) AlertDialog(onDismissRequest = { confirming = false },
        title = { Text("Replace ${name.trim()}?") },
        text = { Text("Only future workouts will use this version.") },
        confirmButton = { TextButton({ confirming = false; save() }) { Text("Update routine") } },
        dismissButton = { TextButton({ confirming = false }) { Text("Cancel") } })
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(name, { name = it }, label = { Text("Routine name") }, singleLine = true)
        cards.forEachIndexed { index, (exercise, rows) ->
            fun update(next: List<Target>) {
                cards = cards.toMutableList().apply {
                    if (next.isEmpty()) removeAt(index) else set(index, exercise to next)
                }
            }
            Column(Modifier.fillMaxWidth().glass().padding(12.dp)) {
                Text(exercise, style = MaterialTheme.typography.titleMedium)
                if (index > 0) TextButton({
                    cards = cards.toMutableList().apply { add(index - 1, removeAt(index)) }
                }) { Text("Move up") }
                rows.forEachIndexed { j, row ->
                    fun replace(next: Target) = update(rows.toMutableList().apply { set(j, next) })
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(row.weight, { replace(row.copy(weight = it)) }, Modifier.weight(1f),
                            label = { Text("Target ${j+1} (${row.unit})") }, singleLine = true)
                        OutlinedTextField(if (row.reps == 0) "" else row.reps.toString(),
                            { replace(row.copy(reps = it.toIntOrNull() ?: 0)) }, Modifier.weight(1f),
                            label = { Text("Reps ${j+1}") }, singleLine = true)
                    }
                    Row {
                        val types = listOf("Working","Warm-up","Drop")
                        TextButton({ replace(row.copy(type = types[(types.indexOf(row.type)+1)%types.size])) }) { Text(row.type) }
                        TextButton({ update(rows.filterIndexed { k, _ -> k != j }) }) { Text("Remove target") }
                    }
                }
                TextButton({ update(rows + rows.last()) }) { Text("Add target") }
            }
        }
        TextButton({ adding = true }) { Text("Add movement") }
    }
}
