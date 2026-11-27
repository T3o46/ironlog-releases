package com.ironlog.app

import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.MuscleRank
import com.ironlog.app.domain.RecentExerciseStat
import com.ironlog.app.ui.components.ExerciseFilterSorter
import com.ironlog.app.ui.components.ExerciseSortMode
import org.junit.Assert.assertEquals
import org.junit.Test

class ExerciseFilterSorterTest {

    private val bench = ExerciseEntity(
        id = 1,
        name = "Bench Press",
        muscleGroup = MuscleGroup.CHEST,
        secondaryMuscleGroup = MuscleGroup.TRICEPS,
        equipment = Equipment.BARBELL,
        muscleRanks = listOf(
            MuscleRank(MuscleGroup.CHEST, 1, 100),
            MuscleRank(MuscleGroup.TRICEPS, 2, 60)
        )
    )

    private val pushdown = ExerciseEntity(
        id = 2,
        name = "Tricep Pushdown",
        muscleGroup = MuscleGroup.TRICEPS,
        equipment = Equipment.CABLE,
        muscleRanks = listOf(MuscleRank(MuscleGroup.TRICEPS, 1, 100))
    )

    private val curl = ExerciseEntity(
        id = 3,
        name = "Bicep Curl",
        muscleGroup = MuscleGroup.BICEPS,
        equipment = Equipment.DUMBBELL,
        muscleRanks = listOf(MuscleRank(MuscleGroup.BICEPS, 1, 100))
    )

    private val catalog = listOf(bench, pushdown, curl)

    private val stats = mapOf(
        1L to RecentExerciseStat(exerciseId = 1L, lastUsedMillis = 1_000L, sessionCount = 12),
        2L to RecentExerciseStat(exerciseId = 2L, lastUsedMillis = 5_000L, sessionCount = 4)
    )

    @Test
    fun sortFrequentlyUsed_ordersBySessionCountThenRecencyThenAlpha() {
        val result = ExerciseFilterSorter.filterAndSort(
            exercises = catalog,
            query = "",
            selectedMuscle = null,
            selectedEquipment = null,
            sortMode = ExerciseSortMode.FREQUENTLY_USED,
            usageStats = stats
        )
        assertEquals(listOf(bench.id, pushdown.id, curl.id), result.map { it.id })
    }

    @Test
    fun sortRecentlyUsed_ordersByLastUsedMillis() {
        val result = ExerciseFilterSorter.filterAndSort(
            exercises = catalog,
            query = "",
            selectedMuscle = null,
            selectedEquipment = null,
            sortMode = ExerciseSortMode.RECENTLY_USED,
            usageStats = stats
        )
        assertEquals(listOf(pushdown.id, bench.id, curl.id), result.map { it.id })
    }

    @Test
    fun sortAlphabetical_ordersByName() {
        val result = ExerciseFilterSorter.filterAndSort(
            exercises = catalog,
            query = "",
            selectedMuscle = null,
            selectedEquipment = null,
            sortMode = ExerciseSortMode.ALPHABETICAL,
            usageStats = stats
        )
        assertEquals(listOf(bench.id, curl.id, pushdown.id), result.map { it.id })
    }

    @Test
    fun filters_matchSecondaryMuscleAndCombineWithEquipmentAndQuery() {
        // Triceps filter matches both primary (pushdown) and secondary (bench)
        val tricepsAll = ExerciseFilterSorter.filterAndSort(
            exercises = catalog,
            query = "",
            selectedMuscle = MuscleGroup.TRICEPS,
            selectedEquipment = null,
            sortMode = ExerciseSortMode.FREQUENTLY_USED,
            usageStats = stats
        )
        assertEquals(listOf(bench.id, pushdown.id), tricepsAll.map { it.id })

        // Combining Triceps + Cable narrows to pushdown only
        val tricepsCable = ExerciseFilterSorter.filterAndSort(
            exercises = catalog,
            query = "push",
            selectedMuscle = MuscleGroup.TRICEPS,
            selectedEquipment = Equipment.CABLE,
            sortMode = ExerciseSortMode.FREQUENTLY_USED,
            usageStats = stats
        )
        assertEquals(listOf(pushdown.id), tricepsCable.map { it.id })
    }
}
