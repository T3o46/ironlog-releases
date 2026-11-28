package com.ironlog.app

import com.ironlog.app.data.local.entity.BodyMeasurementEntity
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutSetEntity
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.ChartPoint
import com.ironlog.app.domain.ExerciseHistorySession
import com.ironlog.app.util.ChartAiExportSource
import com.ironlog.app.util.ChartExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ChartExporterTest {

    private fun millisFor(year: Int, month: Int, day: Int): Long =
        LocalDate.of(year, month, day)
            .atTime(12, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    @Test
    fun `exercise sessions markdown omits BW column for weighted lift and respects filteredIndices`() {
        val exercise = ExerciseEntity(
            id = 1L,
            name = "Barbell Bench Press",
            muscleGroup = MuscleGroup.CHEST,
            equipment = Equipment.BARBELL
        )
        val s1 = ExerciseHistorySession(
            workoutId = 10L,
            workoutTitle = "Push A",
            gymName = "Main Gym",
            dateMillis = millisFor(2026, 10, 1),
            sets = listOf(
                WorkoutSetEntity(id = 1, workoutExerciseId = 1, setIndex = 0, setType = SetType.WARMUP, weightKg = 40.0, reps = 10, isCompleted = true),
                WorkoutSetEntity(id = 2, workoutExerciseId = 1, setIndex = 1, setType = SetType.NORMAL, weightKg = 80.0, reps = 8, rpe = 8.5f, isCompleted = true, isPr = false)
            ),
            bestE1RmKg = 101.33,
            maxWeightKg = 80.0,
            totalVolumeKg = 1040.0,
            bestSetVolumeKg = 640.0,
            bestSetVolumeReps = 8,
            bestSetVolumeLoadKg = 80.0
        )
        val s2 = ExerciseHistorySession(
            workoutId = 11L,
            workoutTitle = "Push B",
            gymName = "Main Gym",
            dateMillis = millisFor(2026, 11, 15),
            sets = listOf(
                WorkoutSetEntity(id = 3, workoutExerciseId = 1, setIndex = 0, setType = SetType.NORMAL, weightKg = 85.0, reps = 8, rpe = 9.0f, isCompleted = true, isPr = true)
            ),
            bestE1RmKg = 107.67,
            maxWeightKg = 85.0,
            totalVolumeKg = 680.0,
            bestSetVolumeKg = 680.0,
            bestSetVolumeReps = 8,
            bestSetVolumeLoadKg = 85.0
        )

        val allPoints = listOf(
            ChartPoint(label = "Oct 1", value = 101.33f, timestampMillis = s1.dateMillis),
            ChartPoint(label = "Nov 15", value = 107.67f, timestampMillis = s2.dateMillis)
        )

        val md = ChartExporter.buildMarkdownReport(
            title = "Barbell Bench Press • Est. 1RM",
            subtitle = "Main Gym",
            rangeLabel = "Last 3 Months",
            points = listOf(allPoints[1]),
            filteredIndices = listOf(1),
            valueFormatter = { "${it} kg" },
            aiExportSource = ChartAiExportSource.ExerciseSessions(
                exercise = exercise,
                metricName = "Est. 1RM",
                unit = WeightUnit.KG,
                gymScope = "Main Gym",
                chronologicalSessions = listOf(s1, s2)
            )
        )

        assertTrue(md.contains("# IronLog Progress Report: Barbell Bench Press"))
        assertTrue(md.contains("**Date Range:** Last 3 Months (1 session: 2026-11-15 to 2026-11-15)"))
        assertFalse(md.contains("| BW |"))
        assertFalse(md.contains("2026-10-01"))
        assertTrue(md.contains("2026-11-15"))
        assertTrue(md.contains("8×85 kg @9 [PR]"))
        assertTrue(md.contains("AI Coaching Prompt"))
    }

    @Test
    fun `exercise sessions markdown includes BW column, unilateral L R reps, and pinned notes`() {
        val exercise = ExerciseEntity(
            id = 2L,
            name = "Single-Arm Pull-Up",
            muscleGroup = MuscleGroup.BACK,
            equipment = Equipment.BODYWEIGHT,
            isUnilateral = true,
            usesBodyweight = true,
            bodyweightFactor = 1.0
        )
        val s1 = ExerciseHistorySession(
            workoutId = 20L,
            workoutTitle = "Pull Day",
            gymName = "Home",
            dateMillis = millisFor(2026, 11, 20),
            sets = listOf(
                WorkoutSetEntity(
                    id = 5,
                    workoutExerciseId = 2,
                    setIndex = 0,
                    setType = SetType.NORMAL,
                    weightKg = 10.0,
                    reps = 5,
                    leftReps = 5,
                    rightReps = 4,
                    rpe = 8.5f,
                    isCompleted = true,
                    isPr = true
                )
            ),
            bestE1RmKg = 105.0,
            maxWeightKg = 90.0,
            totalVolumeKg = 810.0,
            bestSetVolumeKg = 810.0,
            bestSetVolumeReps = 9,
            bestSetVolumeLoadKg = 90.0,
            effectiveBwLoadKg = 80.0,
            maxAddedWeightKg = 10.0,
            bestE1RmAddedWeightKg = 10.0,
            bestSetVolumeAddedWeightKg = 10.0,
            bodyweightKg = 80.0
        )
        val md = ChartExporter.buildMarkdownReport(
            title = "Single-Arm Pull-Up • Max Load",
            rangeLabel = "All Time",
            points = listOf(ChartPoint("Nov 20", 90f, timestampMillis = s1.dateMillis)),
            filteredIndices = listOf(0),
            valueFormatter = { "$it kg" },
            aiExportSource = ChartAiExportSource.ExerciseSessions(
                exercise = exercise,
                metricName = "Max Load",
                unit = WeightUnit.KG,
                gymScope = "Home",
                chronologicalSessions = listOf(s1),
                pinnedNote = "Home: Fat grip bar"
            )
        )

        assertTrue(md.contains("Unilateral (L+R)"))
        assertTrue(md.contains("Bodyweight (100% BW + added load)"))
        assertTrue(md.contains("**Pinned Notes:** Home: Fat grip bar"))
        assertTrue(md.contains("| BW |"))
        assertTrue(md.contains("BW 80 + 10 kg = 90 kg"))
        assertTrue(md.contains("L5/R4×BW+10 kg @8.5 [PR]"))
    }

    @Test
    fun `body weight markdown includes only populated measurement columns`() {
        val m1 = BodyMeasurementEntity(
            id = 1L,
            dateMillis = millisFor(2026, 11, 1),
            weightKg = 80.0,
            waistCm = 82.0
        )
        val m2 = BodyMeasurementEntity(
            id = 2L,
            dateMillis = millisFor(2026, 11, 15),
            weightKg = 79.0,
            waistCm = 81.0,
            notes = "Morning fasted"
        )
        val md = ChartExporter.buildMarkdownReport(
            title = "Body Weight Trend (kg)",
            rangeLabel = "All Time",
            points = listOf(
                ChartPoint("Nov 1", 80f, timestampMillis = m1.dateMillis),
                ChartPoint("Nov 15", 79f, timestampMillis = m2.dateMillis)
            ),
            filteredIndices = listOf(0, 1),
            valueFormatter = { "$it kg" },
            aiExportSource = ChartAiExportSource.BodyWeightLogs(
                unit = WeightUnit.KG,
                chronologicalMeasurements = listOf(m1, m2)
            )
        )

        assertTrue(md.contains("# IronLog Body Weight Report (kg)"))
        assertTrue(md.contains("Waist (cm)"))
        assertTrue(md.contains("Notes"))
        assertFalse(md.contains("Body Fat"))
        assertFalse(md.contains("Chest"))
        assertTrue(md.contains("Morning fasted"))
        assertTrue(md.contains("Change: -1 kg"))
    }

    @Test
    fun `escapeCsv and generic csv report quote special characters properly`() {
        assertEquals("\"hello, world\"", ChartExporter.escapeCsv("hello, world"))
        assertEquals("\"say \"\"hi\"\"\"", ChartExporter.escapeCsv("say \"hi\""))
        assertEquals("plain", ChartExporter.escapeCsv("plain"))

        val csv = ChartExporter.buildCsvReport(
            title = "Session Volume • Push, Day",
            points = listOf(
                ChartPoint("Nov 1", 5000f, detail = "5,000 kg", timestampMillis = millisFor(2026, 11, 1))
            ),
            valueFormatter = { "$it kg" }
        )

        assertTrue(csv.startsWith("date,label,value,detail"))
        assertTrue(csv.contains("2026-11-01,Nov 1,5000.0 kg,\"5,000 kg\""))
    }

    @Test
    fun `exercise sessions csv aligns columns and escapes workout names`() {
        val exercise = ExerciseEntity(
            id = 3L,
            name = "Squat",
            muscleGroup = MuscleGroup.QUADS,
            equipment = Equipment.BARBELL
        )
        val s = ExerciseHistorySession(
            workoutId = 30L,
            workoutTitle = "Legs, Heavy",
            gymName = "Gym \"A\"",
            dateMillis = millisFor(2026, 11, 10),
            sets = listOf(
                WorkoutSetEntity(id = 9, workoutExerciseId = 3, setIndex = 0, weightKg = 120.0, reps = 5, rpe = 8.0f, isCompleted = true)
            ),
            bestE1RmKg = 140.0,
            maxWeightKg = 120.0,
            totalVolumeKg = 600.0,
            bestSetVolumeKg = 600.0,
            bestSetVolumeReps = 5,
            bestSetVolumeLoadKg = 120.0
        )
        val csv = ChartExporter.buildCsvReport(
            title = "Squat • Est. 1RM",
            points = listOf(ChartPoint("Nov 10", 140f, timestampMillis = s.dateMillis)),
            filteredIndices = listOf(0),
            valueFormatter = { "$it kg" },
            aiExportSource = ChartAiExportSource.ExerciseSessions(
                exercise = exercise,
                metricName = "Est. 1RM",
                unit = WeightUnit.KG,
                gymScope = "All Gyms",
                chronologicalSessions = listOf(s)
            )
        )

        assertTrue(csv.contains("date,gym,workout,bodyweight_kg,max_load_kg,added_load_kg,est_1rm_kg,best_set_volume_kg,session_volume_kg,sets"))
        assertTrue(csv.contains("2026-11-10,\"Gym \"\"A\"\"\",\"Legs, Heavy\",,120,,140,600,600,5×120 kg @8"))
    }
}
