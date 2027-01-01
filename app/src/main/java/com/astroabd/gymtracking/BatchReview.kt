package com.astroabd.gymtracking

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun BatchReview(active: Session, model: WorkoutViewModel, discard: () -> Unit) {
    val rows = active.voiceBatch
    val unit = model.loads.forExercise(rows.first().exercise).unit
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Review ${rows.size} sets", style = MaterialTheme.typography.headlineSmall)
        Text(rows.first().exercise, color = MaterialTheme.colorScheme.primary)
        rows.forEachIndexed { index, item ->
            val number = index + 1
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(item.weight, { model.editBatch(index, item.copy(weight = it)) },
                    Modifier.weight(1f), singleLine = true, label = { Text("Weight $number (${item.unit ?: unit})") })
                OutlinedTextField(item.reps, { model.editBatch(index, item.copy(reps = it)) },
                    Modifier.weight(1f), singleLine = true, label = { Text("Reps $number") })
                TextButton({ model.editBatch(index, null) }, enabled = !active.saving && rows.size > 1) {
                    Text("Remove $number")
                }
            }
        }
        active.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Row {
            TextButton(discard, enabled = !active.saving) { Text("Discard") }
            Button({ model.recordBatch(active, rows, confirmed = true) },
                enabled = !active.saving && rows.all { validatedSet(it.weight, it.reps) != null }) { Text("Save sets") }
        }
    }
}
