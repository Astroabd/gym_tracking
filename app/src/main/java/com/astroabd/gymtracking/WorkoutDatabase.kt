package com.astroabd.gymtracking

import androidx.room.*
import java.util.UUID
import kotlinx.coroutines.flow.Flow

@Entity
data class Workout(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val startedAt: Long,
    val lastActionAt: Long? = null,
    val finishedAt: Long? = null,
    @ColumnInfo(defaultValue = "60") val reminderMinutes: Int = 60,
    val snoozedUntil: Long? = null,
    @ColumnInfo(defaultValue = "0") val inactiveMillis: Long = 0,
)

fun Workout.durationMinutes(end: Long) = (end - startedAt - inactiveMillis) / 60_000
fun Workout.validEnd(end: Long, now: Long) = end in (lastActionAt ?: startedAt)..now

val Workout.reviewAt: Long get() = (lastActionAt ?: startedAt) + reminderMinutes * 60_000L
val Workout.remindAt: Long get() = maxOf(reviewAt, snoozedUntil ?: 0L)

@Entity(
    foreignKeys = [ForeignKey(
        entity = Workout::class,
        parentColumns = ["id"],
        childColumns = ["workoutId"],
        onDelete = ForeignKey.CASCADE,
    )],
    primaryKeys = ["workoutId", "position"],
)
data class ExerciseOccurrence(val workoutId: String, val position: Int, val name: String)

@Entity(
    foreignKeys = [ForeignKey(
        entity = ExerciseOccurrence::class,
        parentColumns = ["workoutId", "position"],
        childColumns = ["workoutId", "exercisePosition"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("workoutId", "exercisePosition")],
)
data class CompletedSet(
    val workoutId: String,
    val exercisePosition: Int,
    val weight: String,
    val reps: Int,
    val unit: String = "kg",
    val type: String = "Working",
    @ColumnInfo(defaultValue = "'Total'") val convention: Convention = Convention.Total,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
)

data class HistoryEntry(
    @Embedded val workout: Workout,
    val firstExercise: String,
    val setCount: Int,
)

data class PriorSet(val name: String, val startedAt: Long, @Embedded val result: CompletedSet)

@Entity(primaryKeys = ["workoutId", "target"], foreignKeys = [ForeignKey(
    entity = Workout::class, parentColumns = ["id"], childColumns = ["workoutId"], onDelete = ForeignKey.CASCADE,
)])
data class WorkoutNote(val workoutId: String, val target: String, val body: String)

@Entity
data class PinnedSetting(@PrimaryKey val name: String, val body: String)

@Entity(foreignKeys = [ForeignKey(entity = Workout::class, parentColumns = ["id"],
    childColumns = ["workoutId"], onDelete = ForeignKey.CASCADE)])
data class RestTimer(@PrimaryKey val workoutId: String, val deadline: Long?)

@Dao
abstract class WorkoutLog {
    @Update
    abstract suspend fun renameOccurrence(row: ExerciseOccurrence)

    @Upsert
    abstract suspend fun saveRoutine(row: Routine)

    @Query("SELECT * FROM Routine ORDER BY name")
    abstract fun routines(): Flow<List<Routine>>

    @Query("DELETE FROM PlannedExercise WHERE workoutId=:id")
    protected abstract suspend fun clearPlan(id: String)

    @Upsert
    abstract suspend fun savePlan(rows: List<PlannedExercise>)

    @Query("SELECT * FROM PlannedExercise WHERE workoutId=:id ORDER BY display")
    abstract suspend fun plan(id: String): List<PlannedExercise>

    @Query("SELECT id FROM Workout WHERE finishedAt IS NULL LIMIT 1")
    abstract suspend fun unfinished(): String?

    @Upsert
    abstract suspend fun savePair(pair: Pairing)

    @Query("SELECT * FROM Pairing WHERE workoutId = :id")
    abstract suspend fun pairing(id: String): Pairing?

    @Query("DELETE FROM Pairing WHERE workoutId = :id")
    abstract suspend fun separate(id: String)

    @Upsert
    abstract suspend fun timer(timer: RestTimer)

    @Query("SELECT deadline FROM RestTimer WHERE workoutId = :id")
    abstract suspend fun deadline(id: String): Long?

    @Query("SELECT * FROM PinnedSetting")
    abstract suspend fun settings(): List<PinnedSetting>

    @Upsert
    abstract suspend fun pin(setting: PinnedSetting)

    @Query("DELETE FROM PinnedSetting WHERE name = :name")
    abstract suspend fun unpin(name: String)

    @Query("SELECT * FROM WorkoutNote WHERE workoutId = :id")
    abstract suspend fun notes(id: String): List<WorkoutNote>

    @Query("DELETE FROM WorkoutNote WHERE workoutId = :id")
    protected abstract suspend fun clearNotes(id: String)

    @Insert
    protected abstract suspend fun writeNotes(notes: List<WorkoutNote>)

    @Transaction
    open suspend fun saveNotes(session: Session) {
        start(session.workout)
        addExercises(session.occurrences)
        clearNotes(session.workout.id)
        writeNotes(session.notes.map { (key, body) -> WorkoutNote(session.workout.id, key, body) })
    }

    @Query("SELECT * FROM CustomExercise ORDER BY name")
    abstract suspend fun customExercises(): List<CustomExercise>

    @Insert
    abstract suspend fun createExercise(row: CustomExercise)

    @Update
    abstract suspend fun updateExercise(row: CustomExercise)

    @Query("UPDATE ExerciseOccurrence SET name = :target WHERE name = :source")
    abstract suspend fun moveOccurrences(source: String, target: String)

    @Query("UPDATE CustomExercise SET mergedInto = :target WHERE mergedInto = :source")
    abstract suspend fun redirectAliases(source: String, target: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun start(workout: Workout)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun addExercises(exercises: List<ExerciseOccurrence>)

    @Query("SELECT name FROM ExerciseOccurrence WHERE workoutId = :id ORDER BY position")
    abstract suspend fun exercises(id: String): List<String>

    @Insert
    protected abstract suspend fun insert(set: CompletedSet)

    @Query("""
        SELECT s.* FROM CompletedSet s JOIN ExerciseOccurrence e
        ON e.workoutId = s.workoutId AND e.position = s.exercisePosition
        WHERE e.name = :exercise AND s.type = 'Working' AND s.convention = :convention
        ORDER BY s.id DESC LIMIT 1
    """)
    abstract suspend fun recentWeight(exercise: String, convention: Convention): CompletedSet?

    @Query("""
        SELECT s.*, e.name, w.startedAt FROM CompletedSet s JOIN ExerciseOccurrence e
        ON e.workoutId = s.workoutId AND e.position = s.exercisePosition
        JOIN Workout w ON w.id = s.workoutId WHERE w.finishedAt IS NOT NULL AND (:name IS NULL OR e.name = :name)
        ORDER BY w.startedAt DESC, s.id DESC
    """)
    abstract fun previous(name: String? = null): Flow<List<PriorSet>>

    @Query("SELECT * FROM CompletedSet WHERE workoutId = :id ORDER BY exercisePosition, id")
    abstract suspend fun sets(id: String): List<CompletedSet>

    @Query("""
        SELECT w.*,
            COALESCE((SELECT name FROM ExerciseOccurrence WHERE workoutId = w.id ORDER BY position LIMIT 1), 'Workout') AS firstExercise,
            (SELECT COUNT(*) FROM CompletedSet WHERE workoutId = w.id) AS setCount
        FROM Workout AS w ORDER BY finishedAt DESC, startedAt DESC
    """)
    abstract fun history(): Flow<List<HistoryEntry>>

    @Query("UPDATE Workout SET snoozedUntil = :until WHERE id = :id AND finishedAt IS NULL")
    abstract suspend fun snooze(id: String, until: Long)

    @Delete
    abstract suspend fun delete(workout: Workout)

    @Update
    abstract suspend fun update(workout: Workout)

    @Transaction
    open suspend fun ensureSession(workout: Workout, exercises: List<ExerciseOccurrence>) {
        start(workout)
        addExercises(exercises)
    }

    @Transaction
    open suspend fun saveWorkout(workout: Workout, exercises: List<ExerciseOccurrence>) {
        addExercises(exercises)
        update(workout)
    }

    @Query("SELECT * FROM Workout WHERE id = :id")
    protected abstract suspend fun workout(id: String): Workout?

    @Query("DELETE FROM ExerciseOccurrence WHERE workoutId = :id AND position >= :first")
    protected abstract suspend fun trimExercises(id: String, first: Int)

    @Delete
    protected abstract suspend fun removeSet(set: CompletedSet)

    @Update
    protected abstract suspend fun revise(set: CompletedSet)

    @Transaction
    open suspend fun restore(before: Session, after: Session) {
        val id = before.workout.id
        val stored = workout(id)
        // Compare and write in the same transaction. Never apply a row index to newer data.
        if (sets(id) != before.sets || (stored != null &&
            (stored.finishedAt != null || exercises(id) != before.exercises))) {
            throw android.database.sqlite.SQLiteException("Stale workout")
        }
        if (!after.persisted) {
            delete(before.workout)
            return
        }
        start(after.workout)
        saveWorkout(after.workout, after.occurrences)
        val old = before.sets.associateBy { it.id }
        val next = after.sets.associateBy { it.id }
        for (row in before.sets) if (row.id !in next) removeSet(row)
        for (row in after.sets) {
            when {
                row.id !in old -> insert(row)
                old[row.id] != row -> revise(row)
            }
        }
        trimExercises(id, after.exercises.size)
        if (before.plan != after.plan) {
            clearPlan(id)
            savePlan(after.plan)
        }
        after.occurrences.forEachIndexed { index, row ->
            if (index in before.exercises.indices && before.exercises[index] != after.exercises[index]) renameOccurrence(row)
        }
        if (before.notes != after.notes) saveNotes(after)
    }

    @Transaction
    open suspend fun record(workout: Workout, exercises: List<ExerciseOccurrence>, rows: List<CompletedSet>): List<CompletedSet> {
        start(workout)
        update(workout)
        addExercises(exercises)
        rows.forEach { insert(it) }
        return sets(workout.id)
    }
}

@Database(entities = [Workout::class, ExerciseOccurrence::class, CompletedSet::class, CustomExercise::class, WorkoutNote::class, PinnedSetting::class, RestTimer::class, Pairing::class, PlannedExercise::class, Routine::class], version = 9,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9)],
)
abstract class WorkoutDatabase : RoomDatabase() {
    abstract fun log(): WorkoutLog
}
