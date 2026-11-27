package com.ironlog.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.ironlog.app.data.local.entity.BodyMeasurementEntity
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.local.entity.RoutineEntity
import com.ironlog.app.data.local.entity.RoutineExerciseEntity
import com.ironlog.app.data.local.entity.RoutineWithExercises
import com.ironlog.app.data.local.entity.WorkoutEntity
import com.ironlog.app.data.local.entity.WorkoutExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutSetEntity
import com.ironlog.app.data.local.entity.WorkoutWithDetails
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {

    @Query("SELECT * FROM exercises ORDER BY name ASC")
    fun observeAll(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises ORDER BY name ASC")
    suspend fun getAll(): List<ExerciseEntity>

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun getById(id: Long): ExerciseEntity?

    @Query("SELECT * FROM exercises WHERE id = :id")
    fun observeById(id: Long): Flow<ExerciseEntity?>

    @Query("SELECT COUNT(*) FROM exercises")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(exercise: ExerciseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(exercises: List<ExerciseEntity>): List<Long>

    @Update
    suspend fun update(exercise: ExerciseEntity)

    @Delete
    suspend fun delete(exercise: ExerciseEntity)

    @Query("DELETE FROM exercises")
    suspend fun deleteAll()
}

@Dao
interface RoutineDao {

    @Transaction
    @Query("SELECT * FROM routines ORDER BY isTemplate ASC, createdAt DESC")
    fun observeAllWithExercises(): Flow<List<RoutineWithExercises>>

    @Transaction
    @Query("SELECT * FROM routines WHERE id = :routineId")
    suspend fun getWithExercises(routineId: Long): RoutineWithExercises?

    @Query("SELECT * FROM routines")
    suspend fun getAllRoutines(): List<RoutineEntity>

    @Query("SELECT * FROM routine_exercises")
    suspend fun getAllRoutineExercises(): List<RoutineExerciseEntity>

    @Query("SELECT COUNT(*) FROM routines")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutine(routine: RoutineEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutines(routines: List<RoutineEntity>)

    @Update
    suspend fun updateRoutine(routine: RoutineEntity)

    @Query("DELETE FROM routines WHERE id = :routineId")
    suspend fun deleteRoutineById(routineId: Long)

    @Query("DELETE FROM routine_exercises WHERE routineId = :routineId")
    suspend fun deleteRoutineExercises(routineId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutineExercises(items: List<RoutineExerciseEntity>)

    @Query("DELETE FROM routines")
    suspend fun deleteAllRoutines()
}

@Dao
interface WorkoutDao {

    @Transaction
    @Query("SELECT * FROM workouts ORDER BY startTimeMillis DESC")
    fun observeAllWithDetails(): Flow<List<WorkoutWithDetails>>

    @Transaction
    @Query("SELECT * FROM workouts WHERE id = :workoutId")
    fun observeWithDetails(workoutId: Long): Flow<WorkoutWithDetails?>

    @Transaction
    @Query("SELECT * FROM workouts WHERE id = :workoutId")
    suspend fun getWithDetails(workoutId: Long): WorkoutWithDetails?

    @Query("SELECT * FROM workouts ORDER BY startTimeMillis DESC")
    suspend fun getAllWorkouts(): List<WorkoutEntity>

    @Query("SELECT * FROM workout_exercises")
    suspend fun getAllWorkoutExercises(): List<WorkoutExerciseEntity>

    @Query("SELECT * FROM workout_sets")
    suspend fun getAllWorkoutSets(): List<WorkoutSetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkout(workout: WorkoutEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkouts(workouts: List<WorkoutEntity>)

    @Update
    suspend fun updateWorkout(workout: WorkoutEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkoutExercise(item: WorkoutExerciseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkoutExercises(items: List<WorkoutExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkoutSets(sets: List<WorkoutSetEntity>)

    @Query("DELETE FROM workout_sets WHERE workoutExerciseId = :workoutExerciseId")
    suspend fun deleteSetsForWorkoutExercise(workoutExerciseId: Long)

    @Query("DELETE FROM workouts WHERE id = :workoutId")
    suspend fun deleteWorkoutById(workoutId: Long)

    @Query("DELETE FROM workouts")
    suspend fun deleteAllWorkouts()

    /**
     * Returns completed sets for a given exercise from the most recent workout containing it.
     */
    @Query(
        """
        SELECT ws.* FROM workout_sets ws
        INNER JOIN workout_exercises we ON ws.workoutExerciseId = we.id
        WHERE we.id = (
            SELECT we2.id FROM workout_exercises we2
            INNER JOIN workouts w2 ON we2.workoutId = w2.id
            WHERE we2.exerciseId = :exerciseId
            ORDER BY w2.startTimeMillis DESC
            LIMIT 1
        )
        AND ws.isCompleted = 1
        ORDER BY ws.setIndex ASC
        """
    )
    suspend fun getLastSessionSetsForExercise(exerciseId: Long): List<WorkoutSetEntity>

    /**
     * Returns completed sets for a given exercise from the most recent workout at a specific gym.
     */
    @Query(
        """
        SELECT ws.* FROM workout_sets ws
        INNER JOIN workout_exercises we ON ws.workoutExerciseId = we.id
        WHERE we.id = (
            SELECT we2.id FROM workout_exercises we2
            INNER JOIN workouts w2 ON we2.workoutId = w2.id
            WHERE we2.exerciseId = :exerciseId AND LOWER(w2.gymName) = LOWER(:gymName)
            ORDER BY w2.startTimeMillis DESC
            LIMIT 1
        )
        AND ws.isCompleted = 1
        ORDER BY ws.setIndex ASC
        """
    )
    suspend fun getLastSessionSetsForExerciseInGym(exerciseId: Long, gymName: String): List<WorkoutSetEntity>

    /**
     * Returns all historical completed sets for a specific exercise (for PR calculation).
     */
    @Query(
        """
        SELECT ws.* FROM workout_sets ws
        INNER JOIN workout_exercises we ON ws.workoutExerciseId = we.id
        WHERE we.exerciseId = :exerciseId AND ws.isCompleted = 1
        """
    )
    suspend fun getAllCompletedSetsForExercise(exerciseId: Long): List<WorkoutSetEntity>
}

@Dao
interface BodyMeasurementDao {

    @Query("SELECT * FROM body_measurements ORDER BY dateMillis DESC")
    fun observeAll(): Flow<List<BodyMeasurementEntity>>

    @Query("SELECT * FROM body_measurements ORDER BY dateMillis DESC")
    suspend fun getAll(): List<BodyMeasurementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(measurement: BodyMeasurementEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(measurements: List<BodyMeasurementEntity>)

    @Delete
    suspend fun delete(measurement: BodyMeasurementEntity)

    @Query("DELETE FROM body_measurements")
    suspend fun deleteAll()
}
