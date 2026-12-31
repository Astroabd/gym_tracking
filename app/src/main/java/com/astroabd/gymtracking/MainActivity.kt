package com.astroabd.gymtracking

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import java.text.DateFormat
import java.util.Date
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val model by viewModels<WorkoutViewModel> {
            viewModelFactory { initializer { WorkoutViewModel(application) } }
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF81E3FF))) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF04070E)) {
                    WorkoutScreen(model)
                }
            }
        }
    }
}

@Composable
private fun WorkoutScreen(model: WorkoutViewModel) {
    val session by model.session.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    val active = session
    val history by model.history.collectAsStateWithLifecycle(emptyList())
    val scroll = rememberScrollState()
    LaunchedEffect(active?.workout, scroll.maxValue) {
        if (active != null && active.workout.finishedAt == null) {
            scroll.scrollTo(scroll.maxValue)
        } else {
            scroll.scrollTo(0)
        }
    }
    Column(
        Modifier.safeDrawingPadding().imePadding().verticalScroll(scroll).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Gym Tracker", style = MaterialTheme.typography.headlineLarge)
        if (active == null) {
            Button(onClick = model::start) { Text("Start workout") }
            if (history.isNotEmpty()) Text("Saved workouts")
            history.forEach { entry ->
                val sets = if (entry.setCount == 1) "1 set" else "${entry.setCount} sets"
                OutlinedButton(onClick = { model.open(entry.workout) }) {
                    Column {
                        Text("${entry.firstExercise} · $sets")
                        Text(DateFormat.getDateTimeInstance().format(Date(entry.workout.startedAt)))
                    }
                }
            }
        } else if (active.workout.finishedAt != null) {
            BackHandler { if (!active.saving) model.home() }
            Text("Workout complete", style = MaterialTheme.typography.headlineMedium)
            active.sets.groupBy { it.exercisePosition }.values.forEach { sets ->
                Text(sets.first().exercise, style = MaterialTheme.typography.headlineSmall)
                sets.forEach { set ->
                    Text("${set.type} · ${set.weight} ${set.unit} × ${set.reps}", color = Color(0xFF76E8BE))
                }
            }
            var deleting by remember { mutableStateOf(false) }
            active.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = model::home, enabled = !active.saving) { Text("Home") }
            TextButton(onClick = { deleting = true }, enabled = !active.saving) { Text("Delete workout") }
            if (deleting) {
                AlertDialog(
                    onDismissRequest = { deleting = false },
                    title = { Text("Delete this workout?") },
                    text = { Text("All its sets will be permanently removed from this phone.") },
                    confirmButton = {
                        TextButton(onClick = {
                            deleting = false
                            model.deleteConfirmed()
                        }) { Text("Delete permanently", color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
                )
            }
        } else {
            active.exercises.forEachIndexed { index, name ->
                Text(name, style = MaterialTheme.typography.headlineSmall)
                active.sets.filter { it.exercisePosition == index }.forEach { set ->
                    Text("${set.type} · ${set.weight} ${set.unit} × ${set.reps}", color = Color(0xFF76E8BE))
                }
            }
            if (active.exercises.isNotEmpty()) {
                key(active.exercises.size) {
                    var weight by rememberSaveable { mutableStateOf("") }
                    var reps by rememberSaveable { mutableStateOf("") }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            weight, { weight = it }, Modifier.weight(1f),
                            label = { Text("Weight (kg)") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                        OutlinedTextField(
                            reps, { reps = it }, Modifier.weight(1f),
                            label = { Text("Reps") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    }
                    active.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Button(onClick = { model.record(weight, reps) }, enabled = !active.saving) { Text("Log set") }
                }
            }
            OutlinedButton(onClick = { picking = true }, enabled = !active.saving) { Text("Add exercise") }
            if (active.sets.isNotEmpty()) {
                Button(onClick = model::finish, enabled = !active.saving) { Text("Finish workout") }
            }
        }
    }
    if (picking) {
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("Choose exercise") },
            text = {
                Column {
                    listOf("Bench press", "Squat", "Deadlift").forEach { name ->
                        TextButton(onClick = { model.addExercise(name); picking = false }) { Text(name) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        )
    }
}
