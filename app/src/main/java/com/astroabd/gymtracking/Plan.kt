package com.astroabd.gymtracking

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.room.*
import org.json.JSONArray

data class Target(val weight: String, val reps: Int, val unit: String, val type: String, val convention: Convention) {
    fun row(id: String, position: Int) = CompletedSet(id, position, weight, reps, unit, type, convention)
}

fun CompletedSet.target() = Target(weight, reps, unit, type, convention)

class TargetCodec {
    @TypeConverter fun encode(rows: List<Target>): String = JSONArray().apply {
        rows.forEach { put(JSONArray().put(it.weight).put(it.reps).put(it.unit).put(it.type).put(it.convention.name)) }
    }.toString()

    @TypeConverter fun decode(text: String): List<Target> {
        val array = JSONArray(text)
        return List(array.length()) {
            val row = array.getJSONArray(it)
            Target(row.getString(0), row.getInt(1), row.getString(2), row.getString(3), Convention.valueOf(row.getString(4)))
        }
    }
}

@Entity(primaryKeys = ["workoutId", "position"], foreignKeys = [ForeignKey(entity = Workout::class,
    parentColumns = ["id"], childColumns = ["workoutId"], onDelete = ForeignKey.CASCADE)])
@TypeConverters(TargetCodec::class)
data class PlannedExercise(
    val workoutId: String, val position: Int, val targets: List<Target>,
    val start: Int = 0, val skipped: Boolean = false, val display: Int = position,
) {
    fun progress(sets: List<CompletedSet>) = (sets.count { it.exercisePosition == position } - start).coerceAtLeast(0)
    fun remaining(sets: List<CompletedSet>) = targets.drop(progress(sets))
}

val Session.order get() = exercises.indices.sortedBy { index -> plan.find { it.position == index }?.display ?: index }
val Session.pending get() = plan.filter { !it.skipped && it.remaining(sets).isNotEmpty() }

@Composable
fun FinishReview(active: Session, model: WorkoutViewModel) {
    AlertDialog(
        onDismissRequest = { model.reviewPending(false) },
        title = { Text("Unfinished sets") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (active.sets.isEmpty() && active.pending.isEmpty()) Text("No sets recorded. Restore an exercise or discard this workout.")
                if (active.pending.isNotEmpty()) VoiceEntry(active, model)
                active.pending.forEach { card ->
                    val rows = card.remaining(active.sets)
                    Text("${active.exercises[card.position]} · ${rows.size} remaining", color = MaterialTheme.colorScheme.primary)
                    rows.groupingBy { it }.eachCount().forEach { (target, count) ->
                        Text("$count × ${target.type} · ${target.weight} ${target.unit} × ${target.reps}")
                    }
                }
            }
        },
        confirmButton = {
            Column {
                TextButton({ model.reviewPending(false) }, enabled = !active.saving) { Text("Continue workout") }
                if (active.sets.isEmpty() && active.notes.isEmpty()) {
                    TextButton({ model.resolveFinish(false) }, enabled = !active.saving) { Text("Discard empty workout") }
                }
                if (active.sets.isNotEmpty()) TextButton({ model.resolveFinish(false) }, enabled = !active.saving && active.sets.isNotEmpty()) { Text("Skip and finish") }
                if (active.pending.isNotEmpty()) Button({ model.resolveFinish(true) }, enabled = !active.saving) { Text("Complete all and finish") }
                active.error?.let { Text(it) }
            }
        },
    )
}
