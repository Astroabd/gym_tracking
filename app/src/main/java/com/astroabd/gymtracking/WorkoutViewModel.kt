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
    val needsLoad: Boolean = false,
    val reviewing: Boolean = false,
    val continuedAt: Long? = null,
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

    val workouts = log.history()

    private val reminderError = MutableStateFlow<String?>(null)
    val homeError = reminderError.asStateFlow()

    fun now() = app.clock.millis()
    val zone get() = app.clock.zone

    fun open(workout: Workout, reviewing: Boolean = false) {
        if (current.value != null) return
        val continued = now().takeIf { !reviewing && workout.finishedAt == null && it >= workout.reviewAt }
        reminderError.value = null
        load(Session(workout, needsLoad = true, reviewing = reviewing, continuedAt = continued))
    }

    fun retryLoad() {
        current.value?.takeIf { it.needsLoad }?.let(::load)
    }

    private fun load(selected: Session) {
        // A failed read must never become an editable, empty version of a saved workout.
        withStorage(selected, "Could not open this workout.") {
            val id = selected.workout.id
            val exercises = log.exercises(id)
            val sets = log.sets(id)
            if (exercises.isEmpty() || sets.isEmpty()) {
                selected.copy(error = "Workout data unavailable. Try again.")
            } else {
                selected.copy(needsLoad = false, exercises = exercises, sets = sets, error = null)
            }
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
        val active = current.value
        if (active != null && (active.saving || active.workout.id != workout.id)) return
        val until = now() + SNOOZE_MINUTES * 60_000L
        reminderError.value = null
        viewModelScope.launch {
            try {
                log.snooze(workout.id, until)
                if (active != null && current.value === active) {
                    current.value = active.copy(workout = workout.copy(snoozedUntil = until), error = null)
                }
            } catch (_: SQLiteException) {
                val error = "Could not postpone the reminder. Try again."
                if (active == null) reminderError.value = error
                else if (current.value === active) current.value = active.copy(error = error)
            }
        }
    }

    fun reviewEnd(review: Boolean) {
        val active = current.value ?: return
        if (active.saving) return
        current.value = active.copy(
            reviewing = review,
            continuedAt = if (review) null else now(),
            error = null,
        )
    }

    fun finish(end: Long? = null) {
        val active = current.value ?: return
        if (active.sets.isEmpty() || active.workout.finishedAt != null) return
        if (end == null && now() >= active.workout.reviewAt) {
            reviewEnd(true)
            return
        }
        val at = end ?: now()
        if (!active.workout.validEnd(at, now())) {
            current.value = active.copy(error = "Check your phone’s time before finishing.")
            return
        }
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
        if (active.needsLoad || active.saving || active.workout.finishedAt != null) return
        val changed = active.copy(exercises = active.exercises + name, error = null)
        if (active.sets.isEmpty()) {
            current.value = changed
        } else {
            withStorage(active, "Exercise not saved. Try again.") {
                val workout = active.markTrainingAction()
                log.saveWorkout(workout, changed.occurrences)
                changed.copy(workout = workout, continuedAt = null)
            }
        }
    }

    private fun Session.markTrainingAction(): Workout {
        val last = workout.lastActionAt
        val at = now().coerceAtLeast(last ?: workout.startedAt)
        // Only a new training action commits a break. Reviewing or snoozing changes no results.
        val gap = if (last != null && at >= workout.reviewAt) {
            (continuedAt ?: at).coerceIn(last, at) - last
        } else 0L
        return workout.copy(
            lastActionAt = at,
            snoozedUntil = null,
            inactiveMillis = workout.inactiveMillis + gap,
        )
    }

    fun record(weight: String, reps: String) {
        saveSet(current.value ?: return, weight, reps)
    }

    suspend fun isUnusual(set: SpokenSet): Boolean = try {
        set.unusual(log.recentWeight(set.exercise))
    } catch (_: SQLiteException) {
        true
    }

    fun recordSpoken(before: Session, set: SpokenSet) {
        if (current.value !== before) return
        val target = if (before.exercises.lastOrNull() == set.exercise) before
            else before.copy(exercises = before.exercises + set.exercise)
        saveSet(target, set.weight, set.reps)
    }

    private fun saveSet(active: Session, weight: String, reps: String) {
        if (active.saving || active.exercises.isEmpty() || active.workout.finishedAt != null) return
        val kg = weight.trim().replace(',', '.')
        val count = reps.toIntOrNull()
        if (!kg.matches(Regex("""[0-9]+(\.[0-9]+)?""")) || count == null || count <= 0) {
            current.value = active.copy(error = "Enter a non-negative weight and a positive rep count.")
            return
        }
        val set = CompletedSet(active.workout.id, active.exercises.lastIndex, kg, count)
        withStorage(active, "Set not saved. Try again.") {
            val workout = active.markTrainingAction()
            val results = log.record(workout, active.occurrences, set)
            active.copy(workout = workout, continuedAt = null, sets = results, error = null)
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
