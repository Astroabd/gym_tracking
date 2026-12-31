package com.astroabd.gymtracking

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import java.text.DateFormat
import java.util.Date

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        val model by viewModels<WorkoutViewModel> {
            viewModelFactory { initializer { WorkoutViewModel(application as WorkoutApplication) } }
        }
        setContent {
            GymTheme { save -> WorkoutScreen(model, save) }
        }
    }
}

private val Success = Color(0xFF76E8BE)

@Composable
private fun WorkoutScreen(model: WorkoutViewModel, save: (Appearance) -> Unit) {
    val session by model.session.collectAsStateWithLifecycle()
    val active = session
    var settings by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.ambientLight(active == null && !settings).safeDrawingPadding().imePadding()
            .wrapContentWidth().widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 20.dp),
    ) {
        Brand(if (active == null && !settings) ({ settings = true }) else null)
        when {
            settings -> AppearanceSettings({ settings = false }, save)
            active == null -> Home(model)
            active.needsLoad -> {
                BackHandler { model.home() }
                if (active.saving) CircularProgressIndicator()
                active.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                    Button(onClick = model::retryLoad) { Text("Retry") }
                    TextButton(onClick = model::home) { Text("Home") }
                }
            }
            active.reviewing -> EndReview(active, model)
            active.workout.finishedAt == null -> Logging(active, model)
            else -> Summary(active, model)
        }
    }
}

@Composable
private fun Home(model: WorkoutViewModel) {
    val error by model.homeError.collectAsStateWithLifecycle()
    val workouts by model.workouts.collectAsStateWithLifecycle(initialValue = null)
    val entries = workouts
    if (entries == null) {
        CircularProgressIndicator()
        return
    }
    val unfinished = entries.firstOrNull { it.workout.finishedAt == null }
    val needsReview = unfinished != null && isDue(unfinished.workout.remindAt, model)
    val history = entries.filter { it.workout.finishedAt != null }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            Column(Modifier.fillMaxWidth().padding(top = 20.dp).glass(selected = true).padding(24.dp)) {
                Text("Your training", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                if (unfinished != null) {
                    Text("${unfinished.firstExercise} · ${unfinished.setCount} completed", color = MaterialTheme.colorScheme.primary)
                }
                PlateEmblem()
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { if (unfinished == null) model.start() else model.open(unfinished.workout) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                ) {
                    Text(if (unfinished == null) "Start workout" else "Resume workout", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (unfinished != null && needsReview) item {
            InactivityPrompt(onSnooze = { model.snooze(unfinished.workout) })
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            OutlinedButton(onClick = { model.open(unfinished.workout, reviewing = true) }) {
                Text("Review end time")
            }
        }
        if (history.isNotEmpty()) item {
            Text("Saved workouts", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
        }
        items(history, key = { it.workout.id }) { entry ->
            val count = if (entry.setCount == 1) "1 set" else "${entry.setCount} sets"
            Surface(
                onClick = { model.open(entry.workout) },
                shape = RoundedCornerShape(24.dp), color = Color.Transparent, contentColor = Color.White,
                modifier = Modifier.fillMaxWidth().glass(),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("${entry.firstExercise} · $count", style = MaterialTheme.typography.titleLarge)
                    Text(entry.workout.dateLabel(), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

private fun Workout.dateLabel(): String = DateFormat.getDateTimeInstance().format(Date(startedAt))

@Composable
private fun ExerciseResults(session: Session, model: WorkoutViewModel? = null) {
    val byPosition = session.sets.groupBy { it.exercisePosition }
    session.exercises.forEachIndexed { index, name ->
        val sets = byPosition[index].orEmpty()
        Surface(
            shape = RoundedCornerShape(24.dp), color = Color.Transparent, contentColor = Color.White,
            modifier = Modifier.fillMaxWidth().glass(selected = model != null && session.position == index),
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                val expanded = model == null || session.position == index
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f).then(if (model == null) Modifier else
                            Modifier.clickable { model.expand(index) }).padding(vertical = 9.dp))
                    if (model != null) Text(if (expanded) "−  ${sets.size}" else "+  ${sets.size}", color = MaterialTheme.colorScheme.primary)
                }
                if (sets.isEmpty() && session.workout.finishedAt != null) Text("No sets logged")
                (if (expanded) sets else sets.takeLast(1)).forEach { set ->
                    Text(
                        "${set.type} · ${set.measurement()}",
                        modifier = if (model == null) Modifier else Modifier.fillMaxWidth().clickable { model.edit(set) }.padding(vertical = 8.dp),
                        color = Success, style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun Summary(session: Session, model: WorkoutViewModel) {
    val workout = session.workout
    BackHandler { model.home() }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Workout complete", style = MaterialTheme.typography.headlineMedium)
        Text(workout.dateLabel(), color = MaterialTheme.colorScheme.primary)
        DurationLabel(workout, requireNotNull(workout.finishedAt))
        ExerciseResults(session)
        var deleting by remember(workout.id) { mutableStateOf(false) }
        session.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(onClick = model::home, enabled = !session.saving, modifier = Modifier.fillMaxWidth()) {
            Text("Home")
        }
        TextButton(onClick = { deleting = true }, enabled = !session.saving) { Text("Delete workout") }
        if (deleting) {
            AlertDialog(
                onDismissRequest = { deleting = false },
                title = { Text("Delete ${session.exercises.first()} workout?") },
                text = { Text("All sets from ${workout.dateLabel()} will be permanently removed.") },
                confirmButton = {
                    TextButton(onClick = {
                        deleting = false
                        model.deleteConfirmed(workout.id)
                    }) { Text("Delete permanently", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
            )
        }
    }
}

@Composable
private fun Logging(active: Session, model: WorkoutViewModel) {
    BackHandler { if (active.voiceDraft != null) model.discardVoice() else model.home() }
    val needsReview = active.sets.isNotEmpty() && isDue(active.workout.reviewAt, model)
    val entries = rememberSaveableStateHolder()
    var picking by rememberSaveable { mutableStateOf(false) }
    if (picking) {
        ExerciseLibrary(model) { picking = false }
        return
    }
    active.editing?.let {
        EditSet(it, active, model)
        return
    }
    var configuring by rememberSaveable { mutableStateOf(false) }
    val exercise = active.selected
    if (configuring && exercise != null) {
        LoadSettings(exercise, model.loads) { configuring = false }
        return
    }
    val scroll = rememberScrollState()
    LaunchedEffect(active.exercises.size, active.sets.size, active.voiceDraft) {
        // Changing a card's expansion only changes layout. Keep its current viewport.
        scroll.scrollTo(scroll.maxValue)
    }
    Column(
        Modifier.verticalScroll(scroll).padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, androidx.compose.ui.Alignment.CenterVertically) {
            Text("Workout", style = MaterialTheme.typography.headlineMedium)
            val count = active.sets.size
            val reps = active.sets.sumOf { it.reps.toLong() }
            Text("$count ${if (count == 1) "set" else "sets"} · $reps ${if (reps == 1L) "rep" else "reps"}",
                color = MaterialTheme.colorScheme.primary)
        }
        ExerciseResults(active, if (active.voiceDraft == null) model else null)
        if (active.voiceDraft == null) {
            val load = exercise?.let(model.loads::forExercise)
            if (load != null || active.redo.isNotEmpty() || active.undo.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    TextButton({ model.reverse(false) }, enabled = !active.saving && active.undo.isNotEmpty()) { Text("Undo") }
                    TextButton({ model.reverse(true) }, enabled = !active.saving && active.redo.isNotEmpty()) { Text("Redo") }
                    if (load != null) {
                        Spacer(Modifier.weight(1f))
                        TextButton({ configuring = true }) { Text("Load settings") }
                    }
                }
            }
            if (load != null) {
                Column(Modifier.fillMaxWidth().glass().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Target · $exercise" + load.convention.label.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    entries.SaveableStateProvider("${active.position}:$exercise:$load") { SetEntry(active, load, model) }
                }
            }
        }
        VoiceEntry(active, model)
        if (active.voiceDraft != null) {
            if (active.sets.isNotEmpty()) ReminderInterval(active, model)
            return@Column
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { picking = true }, enabled = !active.saving, modifier = Modifier.weight(1f),
            ) { Text("Add exercise") }
            if (!needsReview && active.sets.isNotEmpty()) {
                TextButton({ model.finish() }, enabled = !active.saving, modifier = Modifier.weight(1f)) { Text("Finish workout") }
            }
        }
        if (needsReview) {
            if (isDue(active.workout.remindAt, model)) {
                InactivityPrompt(onSnooze = { model.snooze(active.workout) })
            }
            OutlinedButton(onClick = { model.reviewEnd(true) }, enabled = !active.saving) {
                Text("Review end time")
            }
        }
        if (active.sets.isNotEmpty()) ReminderInterval(active, model)
    }
}
