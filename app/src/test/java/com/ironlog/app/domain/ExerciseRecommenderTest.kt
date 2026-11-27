package com.ironlog.app.domain

import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutEntity
import com.ironlog.app.data.local.entity.WorkoutExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutExerciseWithSets
import com.ironlog.app.data.local.entity.WorkoutWithDetails
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MovementAnimationType
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.MuscleRank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseRecommenderTest {

    private val smithOhp = ExerciseEntity(
        id = 1,
        name = "Overhead Press (Smith Machine)",
        muscleGroup = MuscleGroup.SHOULDERS,
        secondaryMuscleGroup = MuscleGroup.TRICEPS,
        equipment = Equipment.SMITH_MACHINE,
        muscleRanks = listOf(
            MuscleRank(MuscleGroup.SHOULDERS, 1, 100),
            MuscleRank(MuscleGroup.TRICEPS, 2, 60)
        ),
        movementType = MovementAnimationType.OVERHEAD_PRESS
    )

    private val shoulderPressMachine = ExerciseEntity(
        id = 2,
        name = "Shoulder Press (Machine)",
        muscleGroup = MuscleGroup.SHOULDERS,
        secondaryMuscleGroup = MuscleGroup.TRICEPS,
        equipment = Equipment.MACHINE,
        muscleRanks = listOf(
            MuscleRank(MuscleGroup.SHOULDERS, 1, 100),
            MuscleRank(MuscleGroup.TRICEPS, 2, 60)
        ),
        movementType = MovementAnimationType.OVERHEAD_PRESS
    )

    private val lateralRaise = ExerciseEntity(
        id = 3,
        name = "Lateral Raise (Dumbbell)",
        muscleGroup = MuscleGroup.SHOULDERS,
        equipment = Equipment.DUMBBELL,
        muscleRanks = listOf(MuscleRank(MuscleGroup.SHOULDERS, 1, 100)),
        movementType = MovementAnimationType.LATERAL_RAISE
    )

    private val benchPress = ExerciseEntity(
        id = 4,
        name = "Bench Press (Barbell)",
        muscleGroup = MuscleGroup.CHEST,
        secondaryMuscleGroup = MuscleGroup.TRICEPS,
        equipment = Equipment.BARBELL,
        muscleRanks = listOf(
            MuscleRank(MuscleGroup.CHEST, 1, 100),
            MuscleRank(MuscleGroup.TRICEPS, 2, 65),
            MuscleRank(MuscleGroup.SHOULDERS, 3, 45)
        ),
        movementType = MovementAnimationType.BENCH_PRESS
    )

    private val squat = ExerciseEntity(
        id = 5,
        name = "Squat (Barbell)",
        muscleGroup = MuscleGroup.QUADS,
        secondaryMuscleGroup = MuscleGroup.GLUTES,
        equipment = Equipment.BARBELL,
        muscleRanks = listOf(
            MuscleRank(MuscleGroup.QUADS, 1, 100),
            MuscleRank(MuscleGroup.GLUTES, 2, 80)
        ),
        movementType = MovementAnimationType.SQUAT
    )

    private val catalog = listOf(smithOhp, shoulderPressMachine, lateralRaise, benchPress, squat)

    private fun workoutWith(id: Long, startMillis: Long, vararg exercises: ExerciseEntity): WorkoutWithDetails {
        return WorkoutWithDetails(
            workout = WorkoutEntity(
                id = id,
                title = "Workout $id",
                startTimeMillis = startMillis,
                endTimeMillis = startMillis + 3_600_000L
            ),
            exercises = exercises.mapIndexed { idx, ex ->
                WorkoutExerciseWithSets(
                    workoutExercise = WorkoutExerciseEntity(
                        id = id * 100 + idx,
                        workoutId = id,
                        exerciseId = ex.id,
                        orderIndex = idx
                    ),
                    exercise = ex,
                    sets = emptyList()
                )
            }
        )
    }

    @Test
    fun swapOrBackupPrioritizesRecentSimilarMuscleAndExcludesReference() {
        val workouts = listOf(
            workoutWith(1, 1_000_000L, squat, lateralRaise),
            workoutWith(2, 2_000_000L, shoulderPressMachine)
        )
        val usage = ExerciseRecommender.computeRecentUsage(workouts)

        val recs = ExerciseRecommender.recommend(
            candidates = catalog,
            recentUsage = usage,
            referenceExercise = smithOhp,
            excludeIds = setOf(smithOhp.id)
        )

        assertTrue(recs.isNotEmpty())
        assertEquals(shoulderPressMachine.id, recs[0].exercise.id)
        assertTrue(recs[0].isRecent)
        assertTrue(recs[0].isSimilarMuscle)
        assertEquals("Recent • Similar", recs[0].reasonTag)

        // Lateral raise was also recent + shoulders, should come before non-recent bench press
        assertEquals(lateralRaise.id, recs[1].exercise.id)
        assertTrue(recs[1].isRecent)

        // Unrelated leg exercise should not be recommended as a shoulder press backup
        assertFalse(recs.any { it.exercise.id == squat.id })
        // Reference itself excluded
        assertFalse(recs.any { it.exercise.id == smithOhp.id })
    }

    @Test
    fun addToEmptyWorkoutRecommendsMostRecentFirst() {
        val workouts = listOf(
            workoutWith(1, 1_000_000L, squat),
            workoutWith(2, 3_000_000L, benchPress)
        )
        val usage = ExerciseRecommender.computeRecentUsage(workouts)

        val recs = ExerciseRecommender.recommend(
            candidates = catalog,
            recentUsage = usage,
            contextExercises = emptyList()
        )

        assertEquals(listOf(benchPress.id, squat.id), recs.map { it.exercise.id })
        assertTrue(recs.all { it.reasonTag == "Recent" })
    }

    @Test
    fun addToActiveWorkoutRecommendsRecentSimilarMusclesOverUnrelatedRecent() {
        val workouts = listOf(
            workoutWith(1, 5_000_000L, squat),
            workoutWith(2, 4_000_000L, shoulderPressMachine)
        )
        val usage = ExerciseRecommender.computeRecentUsage(workouts)

        // Workout currently has Bench Press (Chest + Triceps + Shoulders)
        val recs = ExerciseRecommender.recommend(
            candidates = catalog,
            recentUsage = usage,
            contextExercises = listOf(benchPress),
            excludeIds = setOf(benchPress.id)
        )

        // Shoulder press machine is recent AND shares triceps/shoulders with bench press
        assertEquals(shoulderPressMachine.id, recs.first().exercise.id)
        assertEquals("Recent • Similar", recs.first().reasonTag)
        assertFalse(recs.any { it.exercise.id == squat.id })
    }
}
