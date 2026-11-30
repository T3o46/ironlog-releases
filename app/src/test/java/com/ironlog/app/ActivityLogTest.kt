package com.ironlog.app

import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutEntity
import com.ironlog.app.data.local.entity.WorkoutExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutExerciseWithSets
import com.ironlog.app.data.local.entity.WorkoutSetEntity
import com.ironlog.app.data.local.entity.WorkoutWithDetails
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.domain.AnalyticsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityLogTest {

    @Test
    fun `isActivityLog identifies non-lifting activity days and excludes them from routine volume charts`() {
        val now = System.currentTimeMillis()
        val climbing = WorkoutWithDetails(
            workout = WorkoutEntity(
                id = 1L,
                title = "Climbing",
                startTimeMillis = now,
                endTimeMillis = now,
                notes = "2hrs at the climbing center",
                totalVolumeKg = 0.0,
                totalSets = 0
            ),
            exercises = emptyList()
        )
        val bench = ExerciseEntity(id = 1L, name = "Bench Press", muscleGroup = MuscleGroup.CHEST, equipment = Equipment.BARBELL)
        val push = WorkoutWithDetails(
            workout = WorkoutEntity(
                id = 2L,
                title = "Push Day",
                startTimeMillis = now - 86_400_000L,
                endTimeMillis = now - 82_800_000L,
                totalVolumeKg = 1000.0,
                totalSets = 2
            ),
            exercises = listOf(
                WorkoutExerciseWithSets(
                    workoutExercise = WorkoutExerciseEntity(id = 10L, workoutId = 2L, exerciseId = 1L, orderIndex = 0),
                    exercise = bench,
                    sets = listOf(
                        WorkoutSetEntity(id = 1L, workoutExerciseId = 10L, setIndex = 1, weightKg = 100.0, reps = 5)
                    )
                )
            )
        )

        assertTrue(AnalyticsEngine.isActivityLog(climbing))
        assertFalse(AnalyticsEngine.isActivityLog(push))

        val routineNames = AnalyticsEngine.availableRoutineNames(listOf(climbing, push))
        assertEquals(listOf("Push Day"), routineNames)

        val series = AnalyticsEngine.computeRoutineSessionVolumeSeries(listOf(climbing, push), null)
        assertEquals(1, series.size)
        assertEquals(1000f, series.first().value, 0.01f)

        val stats = AnalyticsEngine.computeOverviewStats(listOf(climbing, push))
        assertEquals(2, stats.totalWorkouts)
        assertTrue(stats.currentStreakWeeks >= 1)
    }
}
