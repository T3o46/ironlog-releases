package com.ironlog.app

import com.ironlog.app.data.backup.HevyCsvImporter
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.SetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class HevyCsvImporterTest {

    @Test
    fun parseHevyCsv_lbsAndQuotedTimestamps() {
        val csv = """
            title,start_time,end_time,description,exercise_title,superset_id,exercise_notes,set_index,set_type,weight_lbs,reps,distance_miles,duration_seconds,rpe
            "Push Day","15 Jul 2026, 09:52","15 Jul 2026, 10:48","Felt strong, great pump","Bench Press (Barbell)",,"Pause at bottom",0,warmup,135,10,,,
            "Push Day","15 Jul 2026, 09:52","15 Jul 2026, 10:48","Felt strong, great pump","Bench Press (Barbell)",,"Pause at bottom",1,normal,225,5,,,8.5
            "Push Day","15 Jul 2026, 09:52","15 Jul 2026, 10:48","Felt strong, great pump","Lateral Raise (Dumbbell)",,,0,dropset,25,15,,,9
            "Push Day","15 Jul 2026, 09:52","15 Jul 2026, 10:48","Felt strong, great pump","Plank",,,0,failure,,,,60,
        """.trimIndent()

        val rows = HevyCsvImporter.parseCsvRows(csv)
        assertEquals(4, rows.size)

        assertEquals("Push Day", rows[0].title)
        assertEquals(SetType.WARMUP, rows[0].setType)
        assertEquals(61.23, rows[0].weightKg, 0.05)
        assertEquals(10, rows[0].reps)
        assertEquals("Felt strong, great pump", rows[0].workoutNotes)

        assertEquals(SetType.NORMAL, rows[1].setType)
        assertEquals(102.05, rows[1].weightKg, 0.05)
        assertEquals(8.5f, rows[1].rpe)

        assertEquals(SetType.DROP_SET, rows[2].setType)
        assertEquals(SetType.FAILURE, rows[3].setType)
        assertEquals(60, rows[3].reps)
    }

    @Test
    fun parseHevyCsv_kgFormatAndInference() {
        val csv = """
            title,start_time,end_time,description,exercise_title,superset_id,exercise_notes,set_index,set_type,weight_kg,reps,distance_km,duration_seconds,rpe
            "Leg Day","4 Nov 2026, 18:10","4 Nov 2026, 19:05","","Squat (Barbell)",,"",0,normal,100,8,,,8
        """.trimIndent()

        val rows = HevyCsvImporter.parseCsvRows(csv)
        assertEquals(1, rows.size)
        assertEquals(100.0, rows[0].weightKg, 0.001)
        assertNotNull(HevyCsvImporter.parseTimestampMillis("4 Nov 2026, 18:10"))
        assertEquals(MuscleGroup.QUADS, HevyCsvImporter.inferMuscleGroup("Squat (Barbell)"))
        assertEquals(Equipment.BARBELL, HevyCsvImporter.inferEquipment("Squat (Barbell)"))
        assertEquals(MuscleGroup.CHEST, HevyCsvImporter.inferMuscleGroup("Incline Bench Press (Dumbbell)"))
        assertEquals(Equipment.DUMBBELL, HevyCsvImporter.inferEquipment("Incline Bench Press (Dumbbell)"))
    }

    @Test
    fun resolveWorkoutTitleAndGym_respectsToggleAndDefaultGym() {
        // Extraction disabled: keeps title intact and tags under defaultGymName
        assertEquals(
            "Chest Triceps" to "Gold's Gym",
            HevyCsvImporter.resolveWorkoutTitleAndGym(
                rawTitle = "Chest Triceps",
                knownGyms = emptyList(),
                extractGymsFromTitles = false,
                defaultGymName = "Gold's Gym"
            )
        )

        // Extraction enabled: strips trailing gym, falls back to defaultGymName when none found
        assertEquals(
            "Push Day" to "Pulse",
            HevyCsvImporter.resolveWorkoutTitleAndGym(
                rawTitle = "Push Day Pulse",
                knownGyms = listOf("Pulse"),
                extractGymsFromTitles = true,
                defaultGymName = "Home Gym"
            )
        )
        assertEquals(
            "Push Day" to "Home Gym",
            HevyCsvImporter.resolveWorkoutTitleAndGym(
                rawTitle = "Push Day",
                knownGyms = listOf("Pulse"),
                extractGymsFromTitles = true,
                defaultGymName = "Home Gym"
            )
        )
    }
}
