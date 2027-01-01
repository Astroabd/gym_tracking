package com.astroabd.gymtracking

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun EditWorkout(active: Session, model: WorkoutViewModel, close: () -> Unit) {
    var replacing by remember { mutableIntStateOf(-1) }
    var save by remember { mutableStateOf(false) }
    BackHandler { if (!active.saving) close() }
    if (save) return RoutineEditor(model, source = active) { save = false }
    if (replacing >= 0) {
        ChooseMovement(model, { replacing = -1 }) {
            model.changePlan(active, replacing, substitute = it)
            replacing = -1
        }
        return
    }
    Row {
        TextButton(close, enabled = !active.saving) { Text("Done") }
        TextButton({ save = true }, enabled = !active.saving) { Text("Save routine") }
    }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("This workout only", style = MaterialTheme.typography.titleLarge)
        active.error?.let { Text(it) }
        active.order.forEachIndexed { order, index ->
            val name = active.exercises[index]
            val card = active.plan.find { it.position == index }
            val skipped = card?.skipped == true
            Column(Modifier.fillMaxWidth().glass().padding(10.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                if (order > 0) TextButton({ model.changePlan(active, index, move = true) }, enabled = !active.saving) {
                    Text("Move $name up")
                }
                if (!skipped) TextButton({ replacing = index }, enabled = !active.saving) { Text("Replace $name") }
                TextButton({ model.changePlan(active, index) }, enabled = !active.saving) {
                    Text(if (skipped) "Restore $name" else "Skip $name")
                }
            }
        }
    }
}
