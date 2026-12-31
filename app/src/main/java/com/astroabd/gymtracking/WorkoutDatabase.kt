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
    indices = [Index("workoutId")],
)
data class CompletedSet(
    val workoutId: String,
    val exercisePosition: Int,
    val exercise: String,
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

    @Insert
    protected abstract suspend fun insert(set: CompletedSet)

    @Query("SELECT * FROM CompletedSet WHERE workoutId = :id ORDER BY exercisePosition, id")
    abstract suspend fun sets(id: String): List<CompletedSet>

    @Query("""
        SELECT w.*,
            (SELECT exercise FROM CompletedSet WHERE workoutId = w.id ORDER BY id LIMIT 1) AS firstExercise,
            (SELECT COUNT(*) FROM CompletedSet WHERE workoutId = w.id) AS setCount
        FROM Workout AS w WHERE finishedAt IS NOT NULL ORDER BY finishedAt DESC
    """)
    abstract fun history(): Flow<List<HistoryEntry>>

    @Delete
    abstract suspend fun delete(workout: Workout)

    @Update
    abstract suspend fun finish(workout: Workout)

    @Transaction
    open suspend fun record(workout: Workout, set: CompletedSet): List<CompletedSet> {
        start(workout)
        insert(set)
        return sets(workout.id)
    }
}

@Database(entities = [Workout::class, CompletedSet::class], version = 1)
abstract class WorkoutDatabase : RoomDatabase() {
    abstract fun log(): WorkoutLog
}
