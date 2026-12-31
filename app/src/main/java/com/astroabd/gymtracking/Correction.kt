package com.astroabd.gymtracking

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler

@Composable
fun EditSet(row: CompletedSet, session: Session, model: WorkoutViewModel) {
    var weight by rememberSaveable(row.id) { mutableStateOf(row.weight) }
    var reps by rememberSaveable(row.id) { mutableStateOf(row.reps.toString()) }
    var type by rememberSaveable(row.id) { mutableStateOf(row.type) }
    BackHandler { model.edit(null) }

    Surface(shape = MaterialTheme.shapes.extraLarge) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Edit · ${session.exercises[row.exercisePosition]}", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(weight, { weight = it }, singleLine = true,
                label = { Text("Edit weight (${row.unit})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(reps, { reps = it }, singleLine = true,
                label = { Text("Edit reps") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            listOf("Working", "Warm-up", "Drop").forEach { label ->
                FilterChip(type == label, { type = label }, label = { Text(label) })
            }
            session.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button({ model.correct(row, weight, reps, type) }, enabled = !session.saving) { Text("Save changes") }
            Row {
                TextButton({ model.edit(null) }) { Text("Cancel") }
                TextButton({ model.replaceRow(row, null) }, enabled = !session.saving) { Text("Remove set") }
            }
        }
    }
}
