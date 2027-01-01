package com.astroabd.gymtracking

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun MatchExercise(active: Session, model: WorkoutViewModel) {
    val draft = requireNotNull(active.voiceDraft)
    val index = model.library
    var target by rememberSaveable(draft) { mutableStateOf<String?>(null) }
    var query by rememberSaveable(draft) { mutableStateOf("") }
    var creating by rememberSaveable(draft) { mutableStateOf(false) }
    var equipment by rememberSaveable(draft) { mutableStateOf("") }
    var single by rememberSaveable(draft) { mutableStateOf(false) }
    if (creating) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            var name by rememberSaveable(draft) { mutableStateOf(draft.exercise) }
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Exercise name") })
            EquipmentChoices(equipment, single, { equipment = it }, { single = !single })
            active.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (equipment.isNotBlank()) {
                val variation = CustomExercise(name.trim(), equipment, "", "", "", single && equipment == "Dumbbell")
                val conflict = index.conflict(variation, creating = true)
                conflict?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                val unit = draft.unit ?: model.loads.forExercise(variation.asExercise()).unit
                ReviewSet(draft.copy(exercise = variation.name, unit = unit), !active.saving && conflict == null, model::discardVoice) {
                    model.confirmVariation(it, variation)
                }
            }
            TextButton({ creating = false }, enabled = !active.saving) { Text("Change match") }
        }
        return
    }
    val selected = target?.let { index.named(it) }
    if (selected != null) {
        val unit = draft.unit ?: model.loads.forExercise(selected.name).unit
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Remember “${draft.exercise}” for ${selected.name}", color = MaterialTheme.colorScheme.primary)
            TextButton({ target = null }, enabled = !active.saving) { Text("Change match") }
            active.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            ReviewSet(draft.copy(exercise = selected.name, unit = unit), !active.saving, model::discardVoice) {
                model.confirmAlias(it)
            }
        }
        return
    }
    val matches = remember(index, draft, query) {
        (index.similar(draft.exercise) + index.items).distinctBy { it.name }.filter { it.matches(query) }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("Match exercise", style = MaterialTheme.typography.titleLarge)
            Text(draft.exercise, style = MaterialTheme.typography.headlineSmall)
            Text("${draft.type} · ${draft.weight}${draft.unit?.let { " $it" }.orEmpty()} × ${draft.reps}",
                color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Search exercises") })
            Row {
                TextButton({ creating = true }) { Text("Create variation") }
                TextButton(model::discardVoice) { Text("Discard") }
            }
        }
        items(matches, key = { it.name }) { exercise ->
            TextButton({ target = exercise.name }, Modifier.fillMaxWidth().glass()) {
                Text(exercise.name)
            }
        }
    }
}
