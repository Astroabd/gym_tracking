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
)

class WorkoutViewModel(app: Application) : ViewModel() {
    private val database = Room.databaseBuilder(app, WorkoutDatabase::class.java, "training.db").build()
    private val log = database.log()
    private val current = MutableStateFlow<Session?>(null)
    val session = current.asStateFlow()

    val history = log.history()

    fun finish() {
        val active = current.value ?: return
        if (active.saving || active.sets.isEmpty() || active.workout.finishedAt != null) return
        current.value = active.copy(saving = true)
        viewModelScope.launch {
            val finished = active.workout.copy(finishedAt = System.currentTimeMillis())
            try {
                log.finish(finished)
                current.value = active.copy(workout = finished, error = null)
            } catch (_: SQLiteException) {
                current.value = active.copy(error = "Workout not finished. Try again.")
            }
        }
    }

    fun open(workout: Workout) {
        viewModelScope.launch {
            val saved = log.sets(workout.id)
            current.value = Session(workout, sets = saved)
        }
    }

    fun deleteConfirmed() {
        val selected = current.value ?: return
        if (selected.workout.finishedAt == null || selected.saving) return
        current.value = selected.copy(saving = true)
        viewModelScope.launch {
            try {
                log.delete(selected.workout)
                current.value = null
            } catch (_: SQLiteException) {
                current.value = selected.copy(error = "Workout not deleted. Try again.")
            }
        }
    }

    fun home() {
        current.value = null
    }

    fun start() {
        current.value = Session()
    }

    fun addExercise(name: String) {
        val active = current.value ?: return
        if (!active.saving) current.value = active.copy(exercises = active.exercises + name, error = null)
    }

    fun record(weight: String, reps: String) {
        val active = current.value ?: return
        if (active.saving || active.exercises.isEmpty()) return
        val kg = weight.trim().replace(',', '.')
        val count = reps.toIntOrNull()
        if (!kg.matches(Regex("""[0-9]+(\.[0-9]+)?""")) || count == null || count <= 0) {
            current.value = active.copy(error = "Enter a non-negative weight and a positive rep count.")
            return
        }
        val set = CompletedSet(active.workout.id, active.exercises.lastIndex, active.exercises.last(), kg, count)
        current.value = active.copy(saving = true, error = null)
        viewModelScope.launch {
            try {
                current.value = active.copy(sets = log.record(active.workout, set), error = null)
            } catch (_: SQLiteException) {
                current.value = active.copy(error = "Set not saved. Try again.")
            }
        }
    }

    override fun onCleared() = database.close()
}
