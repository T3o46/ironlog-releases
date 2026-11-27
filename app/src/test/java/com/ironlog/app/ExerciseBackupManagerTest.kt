package com.ironlog.app

import com.ironlog.app.data.backup.ExerciseBackupManager
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ExerciseBackupManagerTest {

    @Test
    fun buildDatedFileName_formatsDateAndDeduplicatesCollisions() {
        val date = LocalDate.of(2026, 11, 27)
        assertEquals(
            "exercise update 27.11.2026.json",
            ExerciseBackupManager.buildDatedFileName(date, emptySet())
        )
        assertEquals(
            "exercise update 27.11.2026 (2).json",
            ExerciseBackupManager.buildDatedFileName(
                date,
                setOf("original.json", "Exercise Update 27.11.2026.json")
            )
        )
        assertEquals(
            "exercise update 27.11.2026 (3).json",
            ExerciseBackupManager.buildDatedFileName(
                date,
                setOf(
                    "original.json",
                    "exercise update 27.11.2026.json",
                    "exercise update 27.11.2026 (2).json"
                )
            )
        )
    }
}
