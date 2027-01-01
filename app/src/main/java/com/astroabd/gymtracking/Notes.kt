package com.astroabd.gymtracking

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun Notes(active: Session, model: WorkoutViewModel, close: () -> Unit) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var body by rememberSaveable { mutableStateOf("") }
    val labels = buildMap {
        put("workout", "Workout note")
        active.exercises.forEachIndexed { index, name ->
            put("exercise:$index", "$name · Exercise note")
            put("pin:$name", "Pin settings · $name")
            active.sets.filter { it.exercisePosition == index }.forEachIndexed { i, set ->
                put("set:${set.id}", "Set ${i+1} · ${set.measurement()}")
            }
        }
    }
    fun note(key: String) = if (key.startsWith("pin:")) model.pins[key.removePrefix("pin:")] else active.notes[key]
    BackHandler { if (!active.saving) { if (editing == null) close() else editing = null } }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Notes", style = MaterialTheme.typography.headlineMedium)
        if (editing == null) TextButton(close) { Text("Done") }
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val target = editing
        if (target == null) {
            labels.forEach { (key, label) ->
                TextButton({
                    body = note(key).orEmpty()
                    editing = key
                }, Modifier.fillMaxWidth().glass()) {
                    Column(Modifier.fillMaxWidth().padding(6.dp)) {
                        Text(label)
                        note(key)?.let { Text(it, color = MaterialTheme.colorScheme.onSurface) }
                    }
                }
            }
        } else {
            Text(labels.getValue(target))
            OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth(), label = { Text("Note text") },
                enabled = !active.saving, minLines = 3, maxLines = 6)
            if (!active.saving) DictateNote { words ->
                body = listOf(body, words).filter(String::isNotBlank).joinToString(" ")
            }
            active.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row {
                TextButton({ editing = null }, enabled = !active.saving) { Text("Cancel") }
                Button({ model.saveNote(target, body) { editing = null } }, enabled = !active.saving) {
                    Text("Save note")
                }
            }
        }
    }
}
