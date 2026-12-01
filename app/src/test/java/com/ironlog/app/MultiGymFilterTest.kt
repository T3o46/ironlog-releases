package com.ironlog.app

import com.ironlog.app.data.local.entity.WorkoutEntity
import com.ironlog.app.data.local.entity.WorkoutWithDetails
import com.ironlog.app.domain.AnalyticsEngine
import com.ironlog.app.domain.ExerciseHistorySession
import org.junit.Assert.assertEquals
import org.junit.Test

class MultiGymFilterTest {

    @Test
    fun `toggleGymSelection supports adding, removing, and case-insensitive toggling`() {
        val step1 = AnalyticsEngine.toggleGymSelection(emptySet(), "Pulse")
        assertEquals(setOf("Pulse"), step1)

        val step2 = AnalyticsEngine.toggleGymSelection(step1, "Titanium")
        assertEquals(setOf("Pulse", "Titanium"), step2)

        val step3 = AnalyticsEngine.toggleGymSelection(step2, "pulse")
        assertEquals(setOf("Titanium"), step3)

        val step4 = AnalyticsEngine.toggleGymSelection(step3, "Titanium")
        assertEquals(emptySet<String>(), step4)
    }

    @Test
    fun `filterWorkoutsByGyms and filterHistoryByGyms match any selected gym`() {
        val w1 = WorkoutWithDetails(WorkoutEntity(id = 1, title = "A", startTimeMillis = 1L, endTimeMillis = 2L, gymName = "Pulse"), emptyList())
        val w2 = WorkoutWithDetails(WorkoutEntity(id = 2, title = "B", startTimeMillis = 3L, endTimeMillis = 4L, gymName = "Titanium"), emptyList())
        val w3 = WorkoutWithDetails(WorkoutEntity(id = 3, title = "C", startTimeMillis = 5L, endTimeMillis = 6L, gymName = "Home"), emptyList())

        val all = listOf(w1, w2, w3)
        assertEquals(3, AnalyticsEngine.filterWorkoutsByGyms(all, emptySet()).size)
        assertEquals(listOf(1L, 2L), AnalyticsEngine.filterWorkoutsByGyms(all, setOf("pulse", "Titanium")).map { it.workout.id })

        val h1 = ExerciseHistorySession(1L, "A", "Pulse", 1L, emptyList(), 100.0, 80.0, 500.0)
        val h2 = ExerciseHistorySession(2L, "B", "Titanium", 2L, emptyList(), 110.0, 85.0, 550.0)
        val h3 = ExerciseHistorySession(3L, "C", "Home", 3L, emptyList(), 90.0, 70.0, 400.0)
        val hist = listOf(h1, h2, h3)

        assertEquals(3, AnalyticsEngine.filterHistoryByGyms(hist, emptySet()).size)
        assertEquals(listOf(1L, 3L), AnalyticsEngine.filterHistoryByGyms(hist, setOf("Pulse", "Home")).map { it.workoutId })
    }

    @Test
    fun `formatSelectedGymsLabel orders selected gyms and handles empty set`() {
        assertEquals("All Gyms", AnalyticsEngine.formatSelectedGymsLabel(emptySet(), listOf("Pulse", "Titanium")))
        assertEquals(
            "Pulse, Titanium",
            AnalyticsEngine.formatSelectedGymsLabel(setOf("Titanium", "Pulse"), listOf("Pulse", "Home", "Titanium"))
        )
    }
}
