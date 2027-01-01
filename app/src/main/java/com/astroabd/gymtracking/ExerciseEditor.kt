package com.astroabd.gymtracking

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseEditor(
    model: WorkoutViewModel, initial: CustomExercise?, query: String,
    back: () -> Unit, close: () -> Unit,
) {
    var merging by rememberSaveable { mutableStateOf(false) }
    if (merging && initial != null) {
        MergeExercise(model, initial, back)
        return
    }
    val creating = initial == null
    val session by model.session.collectAsStateWithLifecycle()
    val saving = session?.saving == true
    var name by rememberSaveable { mutableStateOf(initial?.name ?: query) }
    var equipment by rememberSaveable { mutableStateOf(initial?.equipment.orEmpty()) }
    var muscle by rememberSaveable { mutableStateOf(initial?.muscle.orEmpty()) }
    var aliases by rememberSaveable { mutableStateOf(initial?.aliases.orEmpty()) }
    var instructions by rememberSaveable { mutableStateOf(initial?.instructions.orEmpty()) }
    var single by rememberSaveable { mutableStateOf(initial?.singleDumbbell == true) }
    val draft = CustomExercise(name.trim(), equipment, muscle.trim(), aliases.trim(), instructions.trim(),
        single && equipment == "Dumbbell")
    val conflict = model.library.conflict(draft, creating)
    BackHandler { if (!saving) back() }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(if (creating) "New exercise" else draft.name, style = MaterialTheme.typography.headlineMedium)
        if (creating) {
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Exercise name") })
            val similar = remember(model.library, name) { model.library.similar(name).take(3) }
            if (similar.isNotEmpty()) {
                Text("Similar exercises", color = MaterialTheme.colorScheme.primary)
                similar.forEach { item ->
                    TextButton({ model.addExercise(item.name); close() }) { Text("Use ${item.name} · ${item.equipment}") }
                }
                Text("Continue below to keep a separate variation.", style = MaterialTheme.typography.bodySmall)
            }
            EquipmentChoices(equipment, single, { equipment = it }, { single = !single })
        }
        Text("Optional details", color = MaterialTheme.colorScheme.primary)
        OutlinedTextField(muscle, { muscle = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Primary muscle") })
        OutlinedTextField(aliases, { aliases = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Aliases") }, supportingText = { Text("Separate names with commas") })
        OutlinedTextField(instructions, { instructions = it }, Modifier.fillMaxWidth(),
            label = { Text("Instructions") }, maxLines = 4)
        if (conflict != null && name.isNotBlank()) Text(conflict, color = MaterialTheme.colorScheme.error)
        session?.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        PrimaryAction(if (creating) "Create and add" else "Save details",
            !saving && equipment.isNotBlank() && conflict == null) {
            model.saveExercise(draft, creating) { if (creating) close() else back() }
        }
        if (!creating) {
            TextButton({ merging = true }, enabled = !saving) { Text("Merge into another exercise") }
        }
        TextButton(back, enabled = !saving) { Text("Cancel") }
    }
}

@Composable
private fun MergeExercise(model: WorkoutViewModel, source: CustomExercise, back: () -> Unit) {
    val session by model.session.collectAsStateWithLifecycle()
    val saving = session?.saving == true
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val target = selected?.let { model.library.named(it) }
    val similar = remember(model.library, source) { model.library.similar(source.name) }
    val matches = remember(model.library, query) {
        (similar + model.library.items).distinctBy { it.name }
            .filter { it.name != source.name && it.matches(query) }
    }
    BackHandler { if (!saving) back() }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Merge ${source.name}", style = MaterialTheme.typography.headlineSmall)
        if (target == null) {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Find the exercise to keep") })
            Text("Select a match only if the lifts are the same.")
            TextButton(back) { Text("Keep separate") }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(matches, key = { it.name }) { item ->
                    TextButton({ selected = item.name }, Modifier.fillMaxWidth().glass()) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                            Text(item.name, style = MaterialTheme.typography.titleMedium)
                            Text("${item.equipment} · ${item.muscle}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        } else Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("Keep ${target.name}?", style = MaterialTheme.typography.titleLarge)
            Text("All ${source.name} sets and aliases will move to ${target.name}. Original loads and units stay in history. New entries use the kept exercise’s settings and instructions. This cannot be undone.",
                Modifier.padding(vertical = 14.dp))
            if (source.equipment != target.equipment) {
                Text("Different equipment · ${source.equipment} and ${target.equipment}", color = MaterialTheme.colorScheme.error)
            }
            session?.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            PrimaryAction("Confirm merge", !saving) { model.mergeExercise(source, target, back) }
            TextButton(back, enabled = !saving) { Text("Keep separate") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EquipmentChoices(equipment: String, single: Boolean, choose: (String) -> Unit, toggle: () -> Unit) {
    Text("Equipment", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        catalog.map { it.equipment }.distinct().forEach { kind ->
            FilterChip(equipment == kind, { choose(kind) }, label = { Text(kind) })
        }
    }
    if (equipment == "Dumbbell") {
        FilterChip(single, toggle, label = { Text("One dumbbell") })
    }
}
