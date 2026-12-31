package com.astroabd.gymtracking

import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.Instant
import java.time.format.DateTimeFormatter

const val SNOOZE_MINUTES = 15

@Composable
fun InactivityPrompt(onSnooze: () -> Unit) {
    Text("Still training?", style = MaterialTheme.typography.titleLarge)
    TextButton(onClick = onSnooze) { Text("Remind in $SNOOZE_MINUTES min") }
}

@Composable
fun DurationLabel(workout: Workout, end: Long) {
    Text("Duration · ${workout.durationMinutes(end)} min")
}

@Composable
fun EndReview(session: Session, model: WorkoutViewModel) {
    BackHandler { model.home() }
    val workout = session.workout
    val last = workout.lastActionAt
    val originalMinutes = last?.let { workout.durationMinutes(it) }
    var input by rememberSaveable(workout.id) { mutableStateOf(originalMinutes?.toString().orEmpty()) }
    val minutes = input.toIntOrNull()?.takeIf { it >= 0 }
    val end = when {
        minutes == null -> null
        minutes.toLong() == originalMinutes -> last
        else -> workout.startedAt + workout.inactiveMillis + minutes * 60_000L
    }?.takeIf { workout.validEnd(it, model.now()) }
    val format = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(model.zone)
    Column(Modifier.verticalScroll(rememberScrollState()).imePadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Review end time", style = MaterialTheme.typography.headlineMedium)
        Text("Started · ${format.format(Instant.ofEpochMilli(workout.startedAt))}")
        if (last == null) {
            Text("No last activity time was saved in the previous version. Enter the duration you trained.")
        } else {
            Text("Last activity · ${format.format(Instant.ofEpochMilli(last))}")
        }
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            label = { Text("Duration (minutes)") },
            singleLine = true,
            isError = end == null && input.isNotEmpty(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        if (end != null) {
            Text("End · ${format.format(Instant.ofEpochMilli(end))}")
            DurationLabel(workout, end)
        } else if (input.isNotEmpty()) {
            Text("Choose a whole number of minutes ending between the last activity and now.")
        }
        session.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(onClick = { end?.let { model.finish(it) } }, enabled = end != null && !session.saving && session.sets.isNotEmpty()) {
            Text("Confirm finish")
        }
        if (last != null) Text("Continue training to exclude the break when you log your next action.")
        TextButton(onClick = { model.reviewEnd(false) }, enabled = !session.saving) {
            Text("Continue training")
        }
        TextButton(onClick = model::home) { Text("Home") }
    }
}

@Composable
fun isDue(deadline: Long, model: WorkoutViewModel): Boolean {
    var due by remember(deadline) { mutableStateOf(model.now() >= deadline) }
    LifecycleResumeEffect(deadline) {
        val handler = Handler(Looper.getMainLooper())
        val update = Runnable { due = model.now() >= deadline }
        update.run()
        if (!due) handler.postDelayed(update, (deadline - model.now()).coerceAtLeast(0))
        onPauseOrDispose { handler.removeCallbacks(update) }
    }
    return due
}

@Composable
fun ReminderInterval(active: Session, model: WorkoutViewModel) {
    var choosing by remember { mutableStateOf(false) }
    TextButton(onClick = { choosing = true }, enabled = !active.saving) {
        Text("Reminder · ${active.workout.reminderMinutes} min")
    }
    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text("Remind me after inactivity") },
            text = {
                Column {
                    Text("Choose a reminder interval for this workout.")
                    listOf(15, 30, 60, 120).forEach { minutes ->
                        TextButton(onClick = {
                            model.setInterval(minutes)
                            choosing = false
                        }) { Text("$minutes min") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choosing = false }) { Text("Cancel") } },
        )
    }
}
