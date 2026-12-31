package com.astroabd.gymtracking

import androidx.room.*
import java.util.UUID
import kotlinx.coroutines.flow.Flow

@Entity
data class Workout(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val startedAt: Long = System.currentTimeMillis(),
    val finishedAt: Long? = null,
)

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
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
)

data class HistoryEntry(
    @Embedded val workout: Workout,
    val firstExercise: String,
    val setCount: Int,
)

@Dao
abstract class WorkoutLog {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun start(workout: Workout)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun addExercises(exercises: List<ExerciseOccurrence>)

    @Query("SELECT name FROM ExerciseOccurrence WHERE workoutId = :id ORDER BY position")
    abstract suspend fun exercises(id: String): List<String>

    @Insert
    protected abstract suspend fun insert(set: CompletedSet)

    @Query("SELECT * FROM CompletedSet WHERE workoutId = :id ORDER BY exercisePosition, id")
    abstract suspend fun sets(id: String): List<CompletedSet>

    @Query("""
        SELECT w.*,
            (SELECT name FROM ExerciseOccurrence WHERE workoutId = w.id ORDER BY position LIMIT 1) AS firstExercise,
            (SELECT COUNT(*) FROM CompletedSet WHERE workoutId = w.id) AS setCount
        FROM Workout AS w WHERE finishedAt IS NOT NULL ORDER BY finishedAt DESC
    """)
    abstract fun history(): Flow<List<HistoryEntry>>

    @Delete
    abstract suspend fun delete(workout: Workout)

    @Update
    protected abstract suspend fun update(workout: Workout)

    @Transaction
    open suspend fun finish(workout: Workout, exercises: List<ExerciseOccurrence>) {
        addExercises(exercises)
        update(workout)
    }

    @Transaction
    open suspend fun record(workout: Workout, exercises: List<ExerciseOccurrence>, set: CompletedSet): List<CompletedSet> {
        start(workout)
        addExercises(exercises)
        insert(set)
        return sets(workout.id)
    }
}

@Database(entities = [Workout::class, ExerciseOccurrence::class, CompletedSet::class], version = 1)
abstract class WorkoutDatabase : RoomDatabase() {
    abstract fun log(): WorkoutLog
}
