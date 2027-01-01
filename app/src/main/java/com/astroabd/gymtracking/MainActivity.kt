package com.astroabd.gymtracking

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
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
    Box(Modifier.fillMaxSize()) {
        Spacer(Modifier.matchParentSize().ambientLight(active == null && !settings))
        WorkoutContent(active, model, settings, save) { settings = it }
    }
}

@Composable
private fun WorkoutContent(active: Session?, model: WorkoutViewModel, settings: Boolean,
    save: (Appearance) -> Unit, showSettings: (Boolean) -> Unit) {
    Column(
        Modifier.safeDrawingPadding().imePadding()
            .wrapContentWidth().widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 20.dp),
    ) {
        if (active == null && !settings) Brand { showSettings(true) }
        when {
            settings -> AppearanceSettings({ showSettings(false) }, save)
            model.libraryError -> {
                Text("Could not open the exercise library.")
                Button(model::loadLibrary) { Text("Retry") }
            }
            !model.libraryReady -> CircularProgressIndicator()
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
    val routines by model.routines.collectAsStateWithLifecycle(initialValue = emptyList())
    var editing by remember { mutableStateOf<Routine?>(null) }
    var building by remember { mutableStateOf(false) }
    if (building) return RoutineEditor(model, original = editing) { building = false }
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
            Week(model, entries)
        }
        item {
            Column(Modifier.fillMaxWidth().glass(selected = true).padding(18.dp)) {
                Text(if (unfinished == null) "NEXT SESSION" else "IN PROGRESS", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary)
                Box(Modifier.fillMaxWidth().heightIn(min = 192.dp)) {
                    LiftArt(Modifier.align(androidx.compose.ui.Alignment.CenterEnd).fillMaxWidth(.65f).height(206.dp),
                        "Dumbbell", 25f, null, "kg", hero = true)
                    Column(Modifier.fillMaxWidth(.55f)) {
                        Text("Your training", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        if (unfinished != null) {
                            Text("${unfinished.firstExercise} · ${unfinished.setCount} completed", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                PrimaryAction(if (unfinished == null) "Start workout" else "Resume workout", true) {
                    if (unfinished == null) model.start() else model.open(unfinished.workout)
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
        if (unfinished == null) {
            items(routines, key = { "routine:" + it.name }) { routine ->
                Row {
                    Button({ model.startPlan(routine.cards(model.library)) }, Modifier.weight(1f)) { Text("Start ${routine.name}") }
                    TextButton({ editing = routine; building = true }) { Text("Edit") }
                }
            }
            item { TextButton({ editing = null; building = true }) { Text("Build routine") } }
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
private fun ExerciseResults(session: Session) {
    val byPosition = session.sets.groupBy { it.exercisePosition }
    session.order.forEach { index ->
        val name = session.exercises[index]
        val sets = byPosition[index].orEmpty()
        Column(Modifier.fillMaxWidth().glass().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (sets.isEmpty()) Text("No sets logged")
            sets.forEach { set ->
                Text("${set.type} · ${set.measurement()}", color = Success, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun Summary(session: Session, model: WorkoutViewModel) {
    var notes by rememberSaveable { mutableStateOf(false) }
    if (notes) return Notes(session, model) { notes = false }
    var savingRoutine by remember { mutableStateOf(false) }
    if (savingRoutine) return RoutineEditor(model, source = session) { savingRoutine = false }
    val workout = session.workout
    BackHandler { model.home() }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Workout complete", style = MaterialTheme.typography.headlineMedium)
        Text(workout.dateLabel(), color = MaterialTheme.colorScheme.primary)
        DurationLabel(workout, requireNotNull(workout.finishedAt))
        Row {
            TextButton({ notes = true }) { Text("Notes") }
            TextButton({ savingRoutine = true }) { Text("Save routine") }
        }
        Button({ model.replay(session) }, enabled = !session.saving) { Text("Replay workout") }
        val skipped = session.plan.filter { it.skipped }.sumOf { it.remaining(session.sets).size }
        if (skipped > 0) Text("$skipped skipped")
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
private fun ColumnScope.Logging(active: Session, model: WorkoutViewModel) {
    BackHandler { if (active.voiceDraft != null || active.voiceBatch.isNotEmpty()) model.discardVoice() else model.home() }
    if (active.finishReview) {
        FinishReview(active, model)
        return
    }
    val needsReview = active.sets.isNotEmpty() && isDue(active.workout.reviewAt, model)
    val entries = rememberSaveableStateHolder()
    var notes by rememberSaveable { mutableStateOf(false) }
    if (notes) return Notes(active, model) { notes = false }
    var arranging by rememberSaveable { mutableStateOf(false) }
    if (arranging) return EditWorkout(active, model) { arranging = false }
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
        if (active.continuedAt == null && active.position == active.exercises.lastIndex) {
            scroll.scrollTo(scroll.maxValue)
        }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val count = active.sets.size
            val reps = active.sets.sumOf { it.reps.toLong() }
            Text("$count ${if (count == 1) "set" else "sets"} · $reps ${if (reps == 1L) "rep" else "reps"}",
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Text("Workout", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        }
        if (active.voiceDraft == null && active.voiceBatch.isEmpty()) {
            TextButton({ notes = true }, enabled = !active.saving) { Text("Notes") }
        }
        if (!needsReview && (active.sets.isNotEmpty() || active.plan.isNotEmpty()) && active.voiceDraft == null && active.voiceBatch.isEmpty()) {
            TextButton({ model.finish() }, modifier = Modifier.glass(), enabled = !active.saving) { Text(if (active.sets.isEmpty()) "Review plan" else "Finish workout") }
        }
    }
    if (active.voiceDraft == null && active.voiceBatch.isEmpty()) Column(
        Modifier.weight(1f).verticalScroll(scroll).padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        WorkoutCards(active, model, entries) { configuring = true }
        Row {
            TextButton({ picking = true }, modifier = Modifier.weight(1f).glass(), enabled = !active.saving) {
                Text("Add exercise")
            }
            if (active.exercises.isNotEmpty()) TextButton({ arranging = true }, enabled = !active.saving) {
                Text("Edit workout")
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
    VoiceEntry(active, model)
}
