package com.astroabd.gymtracking

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
            MaterialTheme(colorScheme = darkColorScheme(primary = Ice)) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF04070E),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    WorkoutScreen(model)
                }
            }
        }
    }
}

private val Ice = Color(0xFF81E3FF)
private val Success = Color(0xFF76E8BE)
private val Panel = Color(0xAD142236)

@Composable
private fun WorkoutScreen(model: WorkoutViewModel) {
    val session by model.session.collectAsStateWithLifecycle()
    val active = session
    val backdrop = Brush.verticalGradient(listOf(Color(0xFF132D49), Color(0xFF090D19), Color.Black))
    Column(
        Modifier.background(backdrop).safeDrawingPadding().imePadding()
            .wrapContentWidth().widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 20.dp),
    ) {
        Text(
            "GYM TRACKER", color = Ice, letterSpacing = 3.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 20.dp), style = MaterialTheme.typography.labelLarge,
        )
        when {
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
            Text("Your training", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        }
        item {
            Button(
                onClick = { if (unfinished == null) model.start() else model.open(unfinished.workout) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
            ) {
                Text(if (unfinished == null) "Start workout" else "Resume workout", style = MaterialTheme.typography.titleMedium)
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
                shape = RoundedCornerShape(20.dp), color = Panel, modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("${entry.firstExercise} · $count", style = MaterialTheme.typography.titleLarge)
                    Text(entry.workout.dateLabel(), color = Ice)
                }
            }
        }
    }
}

private fun Workout.dateLabel(): String = DateFormat.getDateTimeInstance().format(Date(startedAt))

@Composable
private fun ExerciseResults(session: Session, edit: ((CompletedSet) -> Unit)? = null) {
    val byPosition = session.sets.groupBy { it.exercisePosition }
    session.exercises.forEachIndexed { index, name ->
        val sets = byPosition[index].orEmpty()
        Surface(shape = RoundedCornerShape(20.dp), color = Panel, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                if (sets.isEmpty() && session.workout.finishedAt != null) Text("No sets logged")
                sets.forEach { set ->
                    Text(
                        "${set.type} · ${set.measurement()}",
                        modifier = if (edit == null) Modifier else Modifier.fillMaxWidth().clickable { edit(set) }.padding(vertical = 8.dp),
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
        Text(workout.dateLabel(), color = Ice)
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
    val exercise = active.exercises.lastOrNull()
    if (configuring && exercise != null) {
        LoadSettings(exercise, model.loads) { configuring = false }
        return
    }
    val scroll = rememberScrollState()
    LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Column(
        Modifier.verticalScroll(scroll).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Workout", style = MaterialTheme.typography.headlineLarge)
        ExerciseResults(active, if (active.voiceDraft == null) model::edit else null)
        if (active.undo.isNotEmpty() || active.redo.isNotEmpty()) {
            if (active.voiceDraft == null) Row {
                TextButton({ model.reverse(false) }, enabled = !active.saving && active.undo.isNotEmpty()) { Text("Undo") }
                TextButton({ model.reverse(true) }, enabled = !active.saving && active.redo.isNotEmpty()) { Text("Redo") }
            }
        }
        if (exercise != null && active.voiceDraft == null) {
            val load = model.loads.forExercise(exercise)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, androidx.compose.ui.Alignment.CenterVertically) {
                Text(load.convention.label, modifier = Modifier.weight(1f))
                TextButton({ configuring = true }) { Text("Load settings") }
            }
            key(active.exercises.size, load) { SetEntry(active, load, model::record) }
        }
        VoiceEntry(active, model)
        if (active.voiceDraft != null) {
            if (active.sets.isNotEmpty()) ReminderInterval(active, model)
            return@Column
        }
        OutlinedButton(
            onClick = { picking = true }, enabled = !active.saving, modifier = Modifier.fillMaxWidth(),
        ) { Text("Add exercise") }
        if (needsReview) {
            if (isDue(active.workout.remindAt, model)) {
                InactivityPrompt(onSnooze = { model.snooze(active.workout) })
            }
            OutlinedButton(onClick = { model.reviewEnd(true) }, enabled = !active.saving) {
                Text("Review end time")
            }
        } else if (active.sets.isNotEmpty()) {
            TextButton(
                onClick = { model.finish() }, enabled = !active.saving, modifier = Modifier.fillMaxWidth(),
            ) { Text("Finish workout") }
        }
        if (active.sets.isNotEmpty()) ReminderInterval(active, model)
    }
}

@Composable
private fun SetEntry(active: Session, load: Load, onLog: (String, String) -> Unit) {
    var weight by rememberSaveable { mutableStateOf("") }
    var reps by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            weight, { weight = it }, Modifier.weight(1f),
            label = { Text("Weight (${load.unit})") }, singleLine = true,
            textStyle = MaterialTheme.typography.headlineMedium,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        OutlinedTextField(
            reps, { reps = it }, Modifier.weight(1f),
            label = { Text("Reps") }, singleLine = true,
            textStyle = MaterialTheme.typography.headlineMedium,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }
    if (active.change == null) active.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Button(
        onClick = {
            focus.clearFocus()
            onLog(weight, reps)
        },
        enabled = !active.saving,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) { Text("Log set", style = MaterialTheme.typography.titleMedium) }
}
