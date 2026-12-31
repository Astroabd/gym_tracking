package com.astroabd.gymtracking

import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class Session(
    val workout: Workout,
    val reviewing: Boolean = false,
    val exercises: List<String> = emptyList(),
    val sets: List<CompletedSet> = emptyList(),
    val saving: Boolean = false,
    val error: String? = null,
) {
    val occurrences get() = exercises.mapIndexed { index, name ->
        ExerciseOccurrence(workout.id, index, name)
    }
}

class WorkoutViewModel(private val app: WorkoutApplication) : ViewModel() {
    private val database = Room.databaseBuilder(app, WorkoutDatabase::class.java, "training.db").build()
    private val log = database.log()
    private val current = MutableStateFlow<Session?>(null)
    val session = current.asStateFlow()

    val history = log.history()

    // Reserve the selected workout before suspending so rapid taps cannot replace it.
    fun now() = app.clock.millis()
    val zone get() = app.clock.zone

    fun open(workout: Workout, reviewing: Boolean = false) {
        if (current.value != null) return
        val selected = Session(workout, reviewing = reviewing)
        withStorage(selected, "Could not open this workout.") {
            selected.copy(exercises = log.exercises(workout.id), sets = log.sets(workout.id))
        }
    }

    fun setInterval(minutes: Int) {
        val active = current.value ?: return
        val changed = active.workout.copy(reminderMinutes = minutes, snoozedUntil = null)
        withStorage(active, "Could not change the reminder.") {
            log.update(changed)
            active.copy(workout = changed, error = null)
        }
    }

    fun snooze(workout: Workout) {
        val until = now() + 15 * 60_000L
        val active = current.value
        if (active == null) {
            viewModelScope.launch { log.snooze(workout.id, until) }
        } else if (active.workout.id == workout.id) {
            withStorage(active, "Could not postpone the reminder.") {
                log.snooze(workout.id, until)
                active.copy(workout = workout.copy(snoozedUntil = until), error = null)
            }
        }
    }

    fun reviewEnd(review: Boolean) {
        val active = current.value ?: return
        if (!active.saving) current.value = active.copy(reviewing = review, error = null)
    }

    fun finish(end: Long? = null) {
        val active = current.value ?: return
        if (active.sets.isEmpty() || active.workout.finishedAt != null) return
        if (end == null && now() >= active.workout.reviewAt) {
            reviewEnd(true)
            return
        }
        val earliest = active.workout.lastActionAt ?: active.workout.startedAt
        val at = end ?: now().coerceAtLeast(earliest)
        if (at < earliest || at > now().coerceAtLeast(earliest)) return
        withStorage(active, "Workout not finished. Try again.") {
            val finished = active.workout.copy(finishedAt = at)
            log.saveWorkout(finished, active.occurrences)
            active.copy(workout = finished, reviewing = false, error = null)
        }
    }

    fun deleteConfirmed(workoutId: String) {
        val selected = current.value ?: return
        if (selected.workout.id != workoutId || selected.workout.finishedAt == null) return
        withStorage(selected, "Workout not deleted. Try again.") {
            log.delete(selected.workout)
            null
        }
    }

    fun home() {
        if (current.value?.saving == false) current.value = null
    }

    fun start() {
        if (current.value == null) current.value = Session(Workout(startedAt = now()))
    }

    fun addExercise(name: String) {
        val active = current.value ?: return
        if (active.saving || active.workout.finishedAt != null) return
        val changed = active.copy(exercises = active.exercises + name, error = null)
        if (active.sets.isEmpty()) {
            current.value = changed
        } else {
            withStorage(active, "Exercise not saved. Try again.") {
                val workout = active.workout.markTrainingAction()
                log.saveWorkout(workout, changed.occurrences)
                changed.copy(workout = workout)
            }
        }
    }

    private fun Workout.markTrainingAction(): Workout {
        return copy(lastActionAt = now().coerceAtLeast(lastActionAt ?: startedAt), snoozedUntil = null)
    }

    fun record(weight: String, reps: String) {
        val active = current.value ?: return
        if (active.saving || active.exercises.isEmpty() || active.workout.finishedAt != null) return
        val kg = weight.trim().replace(',', '.')
        val count = reps.toIntOrNull()
        if (!kg.matches(Regex("""[0-9]+(\.[0-9]+)?""")) || count == null || count <= 0) {
            current.value = active.copy(error = "Enter a non-negative weight and a positive rep count.")
            return
        }
        val set = CompletedSet(active.workout.id, active.exercises.lastIndex, kg, count)
        withStorage(active, "Set not saved. Try again.") {
            val workout = active.workout.markTrainingAction()
            val results = log.record(workout, active.occurrences, set)
            active.copy(workout = workout, sets = results, error = null)
        }
    }

    private fun withStorage(before: Session, failure: String, operation: suspend () -> Session?) {
        if (before.saving) return
        current.value = before.copy(saving = true, error = null)
        viewModelScope.launch {
            try {
                current.value = operation()
            } catch (_: SQLiteException) {
                current.value = before.copy(error = failure)
            }
        }
    }

    override fun onCleared() = database.close()
}
