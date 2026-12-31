package com.astroabd.gymtracking

import android.app.Application
import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class Session(
    val workout: Workout = Workout(),
    val exercises: List<String> = emptyList(),
    val sets: List<CompletedSet> = emptyList(),
    val saving: Boolean = false,
    val error: String? = null,
) {
    val occurrences get() = exercises.mapIndexed { index, name ->
        ExerciseOccurrence(workout.id, index, name)
    }
}

class WorkoutViewModel(app: Application) : ViewModel() {
    private val database = Room.databaseBuilder(app, WorkoutDatabase::class.java, "training.db").build()
    private val log = database.log()
    private val current = MutableStateFlow<Session?>(null)
    val session = current.asStateFlow()

    val history = log.history()

    // Reserve the selected workout before suspending so rapid taps cannot replace it.
    fun open(workout: Workout) {
        if (current.value != null) return
        val selected = Session(workout)
        withStorage(selected, "Could not open this workout.") {
            selected.copy(exercises = log.exercises(workout.id), sets = log.sets(workout.id))
        }
    }

    fun finish() {
        val active = current.value ?: return
        if (active.sets.isEmpty() || active.workout.finishedAt != null) return
        withStorage(active, "Workout not finished. Try again.") {
            val finished = active.workout.copy(finishedAt = System.currentTimeMillis())
            log.finish(finished, active.occurrences)
            active.copy(workout = finished, error = null)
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
        if (current.value == null) current.value = Session()
    }

    fun addExercise(name: String) {
        val active = current.value ?: return
        if (active.saving || active.workout.finishedAt != null) return
        current.value = active.copy(exercises = active.exercises + name, error = null)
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
            val results = log.record(active.workout, active.occurrences, set)
            active.copy(sets = results, error = null)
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
