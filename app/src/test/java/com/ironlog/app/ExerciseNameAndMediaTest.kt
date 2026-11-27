package com.ironlog.app

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.ironlog.app.data.local.SeedData
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.media.ExerciseMediaCatalog
import com.ironlog.app.data.media.MediaCatalogEntry
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.util.ExerciseNameCleaner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExerciseNameAndMediaTest {

    @Test
    fun stripEquipmentSuffix_removesParentheticalEquipment() {
        assertEquals("Bench Press", ExerciseNameCleaner.stripEquipmentSuffix("Bench Press (Barbell)"))
        assertEquals("Bench Press", ExerciseNameCleaner.stripEquipmentSuffix("Bench Press (Dumbbell)"))
        assertEquals("Lat Pulldown", ExerciseNameCleaner.stripEquipmentSuffix("Lat Pulldown (Cable)"))
        assertEquals("Chest Press", ExerciseNameCleaner.stripEquipmentSuffix("Chest Press (Machine)"))
        assertEquals("Overhead Press", ExerciseNameCleaner.stripEquipmentSuffix("Overhead Press (Smith Machine)"))
        assertEquals("Skull Crushers", ExerciseNameCleaner.stripEquipmentSuffix("Skull Crushers (EZ Bar)"))
        assertEquals("Pull-Up", ExerciseNameCleaner.stripEquipmentSuffix("Pull-Up (Bodyweight)"))
        assertEquals("Face Pull", ExerciseNameCleaner.stripEquipmentSuffix("Face Pull (Band)"))
    }

    @Test
    fun stripEquipmentSuffix_preservesMeaningfulQualifiers() {
        assertEquals("Back Extension (Hyperextension)", ExerciseNameCleaner.stripEquipmentSuffix("Back Extension (Hyperextension)"))
        assertEquals("Pull-Up (Weighted)", ExerciseNameCleaner.stripEquipmentSuffix("Pull-Up (Weighted)"))
        assertEquals("Dip (Assisted)", ExerciseNameCleaner.stripEquipmentSuffix("Dip (Assisted)"))
    }

    @Test
    fun seedData_noRedundantEquipmentParenthesesInNames() {
        val forbidden = listOf("(Cable)", "(Machine)", "(Barbell)", "(Dumbbell)", "(Smith Machine)", "(EZ Bar)")
        for (ex in SeedData.defaultExercises) {
            for (tag in forbidden) {
                assertFalse("Unexpected tag $tag in ${ex.name}", ex.name.contains(tag, ignoreCase = true))
            }
        }
    }

    @Test
    fun mediaCatalog_matchesCommonGymExercisesWithDistinctEquipment() {
        val assetFile = File("src/main/assets/workout_guide_index.json")
        assertTrue("Expected workout_guide_index.json asset at ${assetFile.absolutePath}", assetFile.exists())

        val type = object : TypeToken<List<MediaCatalogEntry>>() {}.type
        val entries: List<MediaCatalogEntry> = Gson().fromJson(assetFile.readText(), type)
        assertTrue(entries.size >= 300)

        val barbellBench = ExerciseEntity(name = "Bench Press", muscleGroup = MuscleGroup.CHEST, equipment = Equipment.BARBELL)
        val dumbbellBench = ExerciseEntity(name = "Bench Press", muscleGroup = MuscleGroup.CHEST, equipment = Equipment.DUMBBELL)
        val latPulldown = ExerciseEntity(name = "Lat Pulldown", muscleGroup = MuscleGroup.BACK, equipment = Equipment.CABLE)
        val shoulderPressMachine = ExerciseEntity(name = "Shoulder Press", muscleGroup = MuscleGroup.SHOULDERS, equipment = Equipment.MACHINE)

        val bbUrls = ExerciseMediaCatalog.matchImageUrls(entries, barbellBench)
        val dbUrls = ExerciseMediaCatalog.matchImageUrls(entries, dumbbellBench)
        val lpUrls = ExerciseMediaCatalog.matchImageUrls(entries, latPulldown)
        val spUrls = ExerciseMediaCatalog.matchImageUrls(entries, shoulderPressMachine)

        assertTrue("Barbell Bench Press should have 3 SVG frames", bbUrls.size >= 3)
        assertTrue("Dumbbell Bench Press should have 3 SVG frames", dbUrls.size >= 3)
        assertTrue("Lat Pulldown should have 3 SVG frames", lpUrls.size >= 3)
        assertTrue("Shoulder Press Machine should have 3 SVG frames", spUrls.size >= 3)

        assertTrue("Expected SVG URL from bryllim/workout-guide: $bbUrls", bbUrls[0].endsWith(".svg"))
        assertTrue("Barbell bench URL should reference bench-press: $bbUrls", bbUrls[0].contains("bench-press", ignoreCase = true))
        assertTrue("Dumbbell bench URL should reference dumbbell: $dbUrls", dbUrls[0].contains("dumbbell", ignoreCase = true))
        assertTrue("Lat pulldown URL should reference pulldown: $lpUrls", lpUrls[0].contains("pulldown", ignoreCase = true))

        // Verify uniform coverage across SeedData catalog
        val matchedCount = SeedData.defaultExercises.count { ex ->
            ExerciseMediaCatalog.matchImageUrls(entries, ex).size >= 3
        }
        assertTrue(
            "Expected >= 95% uniform 3-frame SVG coverage across SeedData (got $matchedCount / ${SeedData.defaultExercises.size})",
            matchedCount >= (SeedData.defaultExercises.size * 0.95).toInt()
        )
    }
}
