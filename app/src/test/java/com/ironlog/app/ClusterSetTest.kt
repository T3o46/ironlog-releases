package com.ironlog.app

import com.ironlog.app.data.backup.HevyCsvImporter
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutEntity
import com.ironlog.app.data.local.entity.WorkoutExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutExerciseWithSets
import com.ironlog.app.data.local.entity.WorkoutSetEntity
import com.ironlog.app.data.local.entity.WorkoutWithDetails
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.AnalyticsEngine
import com.ironlog.app.util.ChartExporter
import com.ironlog.app.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClusterSetTest {

    @Test
    fun `SetType cycles cleanly through CLUSTER and back to NORMAL`() {
        assertTrue(SetType.entries.contains(SetType.CLUSTER))
        assertEquals(SetType.CLUSTER, SetType.FAILURE.next())
        assertEquals(SetType.NORMAL, SetType.CLUSTER.next())
        assertEquals("C", SetType.CLUSTER.badge)
        assertEquals("Cluster", SetType.CLUSTER.displayName)
    }

    @Test
    fun `Formatters cluster helpers parse and format mini-sets cleanly`() {
        assertEquals(listOf(1, 1, 1, 1), Formatters.parseClusterReps("1+1+1+1"))
        assertEquals(listOf(2, 2, 1), Formatters.parseClusterReps(" 2 + 2 + 1 "))
        assertTrue(Formatters.parseClusterReps(null).isEmpty())
        assertTrue(Formatters.parseClusterReps("   ").isEmpty())

        assertEquals("1+1+1+1", Formatters.formatClusterRepsString(listOf(1, 1, 1, 1)))
        assertNull(Formatters.formatClusterRepsString(emptyList()))
        assertNull(Formatters.formatClusterRepsString(listOf(0, -1)))

        assertEquals("1+1+1+1 • 30s intra", Formatters.formatClusterSummary("1+1+1+1", 30))
        assertEquals("1+1+1", Formatters.formatClusterSummary("1+1+1", null))
        assertNull(Formatters.formatClusterSummary("", 30))
    }

    @Test
    fun `ChartExporter formatSetForAi includes cluster badge and intra-rest`() {
        val ex = ExerciseEntity(
            id = 1L,
            name = "Back Squat",
            muscleGroup = MuscleGroup.QUADS,
            equipment = Equipment.BARBELL
        )
        val set = WorkoutSetEntity(
            id = 10L,
            workoutExerciseId = 1L,
            setIndex = 1,
            setType = SetType.CLUSTER,
            weightKg = 140.0,
            reps = 4,
            rpe = 9.0f,
            isCompleted = true,
            isPr = true,
            clusterReps = "1+1+1+1",
            clusterRestSeconds = 30
        )

        val formatted = ChartExporter.formatSetForAi(set, ex, WeightUnit.KG)
        assertEquals("[C] 4×140 kg (1+1+1+1 @30s) @9 [PR]", formatted)
    }

    @Test
    fun `AnalyticsEngine includes CLUSTER sets in volume and PR records`() {
        val ex = ExerciseEntity(
            id = 5L,
            name = "Deadlift",
            muscleGroup = MuscleGroup.BACK,
            equipment = Equipment.BARBELL
        )
        val clusterSet = WorkoutSetEntity(
            id = 50L,
            workoutExerciseId = 500L,
            setIndex = 1,
            setType = SetType.CLUSTER,
            weightKg = 180.0,
            reps = 4,
            isCompleted = true,
            clusterReps = "1+1+1+1",
            clusterRestSeconds = 30
        )
        val workout = WorkoutWithDetails(
            workout = WorkoutEntity(
                id = 100L,
                title = "Cluster Pull",
                startTimeMillis = 1_700_000_000_000L,
                endTimeMillis = 1_700_003_600_000L,
                totalVolumeKg = 720.0,
                totalSets = 1
            ),
            exercises = listOf(
                WorkoutExerciseWithSets(
                    workoutExercise = WorkoutExerciseEntity(
                        id = 500L,
                        workoutId = 100L,
                        exerciseId = 5L,
                        orderIndex = 0
                    ),
                    exercise = ex,
                    sets = listOf(clusterSet)
                )
            )
        )

        val history = AnalyticsEngine.computeExerciseHistory(5L, listOf(workout))
        assertEquals(1, history.size)
        assertEquals(180.0, history.first().maxWeightKg, 0.01)
        assertEquals(720.0, history.first().totalVolumeKg, 0.01)

        val prs = AnalyticsEngine.computeExercisePrRecords(listOf(workout))
        assertEquals(1, prs.size)
        assertEquals(180.0, prs.first().bestWeightKg, 0.01)
        assertEquals(720.0, prs.first().bestSetVolumeKg, 0.01)
    }

    @Test
    fun `HevyCsvImporter parses cluster set type`() {
        val csv = """
            "title","start_time","end_time","description","exercise_title","superset_id","exercise_notes","set_index","set_type","weight_kg","reps","distance_km","duration_seconds","rpe"
            "Cluster Day","15 Jul 2026, 09:52","15 Jul 2026, 10:48","","Back Squat",,,0,cluster,140,4,,,9
            "Cluster Day","15 Jul 2026, 09:52","15 Jul 2026, 10:48","","Back Squat",,,1,c,140,3,,,9
        """.trimIndent()

        val rows = HevyCsvImporter.parseCsvRows(csv)
        assertEquals(2, rows.size)
        assertEquals(SetType.CLUSTER, rows[0].setType)
        assertEquals(SetType.CLUSTER, rows[1].setType)
    }
}
