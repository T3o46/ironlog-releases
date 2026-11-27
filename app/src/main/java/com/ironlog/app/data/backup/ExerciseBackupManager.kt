package com.ironlog.app.data.backup

import android.content.Context
import androidx.room.withTransaction
import com.google.gson.GsonBuilder
import com.ironlog.app.data.local.IronLogDatabase
import com.ironlog.app.data.local.SeedData
import com.ironlog.app.data.local.entity.ExerciseEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ExerciseCatalogBackup(
    val version: Int = 1,
    val label: String = "",
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val exercises: List<ExerciseEntity> = emptyList()
)

data class ExerciseBackupFileInfo(
    val fileName: String,
    val displayName: String,
    val exerciseCount: Int,
    val lastModifiedMillis: Long,
    val isOriginal: Boolean
)

data class ExerciseRestoreSummary(
    val updatedCount: Int,
    val insertedCount: Int
)

class ExerciseBackupManager(
    private val context: Context,
    private val db: IronLogDatabase
) {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    private fun backupDir(): File {
        val dir = File(context.filesDir, "exercise_backups")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun validateFileName(fileName: String): File {
        require(fileName.isNotBlank() && !fileName.contains('/') && !fileName.contains('\\') && !fileName.contains("..")) {
            "Invalid backup file name"
        }
        return File(backupDir(), fileName)
    }

    suspend fun ensureOriginalSnapshot() {
        withContext(Dispatchers.IO) {
            val originalFile = File(backupDir(), ORIGINAL_FILE_NAME)
            if (!originalFile.exists()) {
                val payload = ExerciseCatalogBackup(
                    version = 1,
                    label = "original",
                    exportedAtMillis = System.currentTimeMillis(),
                    exercises = SeedData.defaultExercises
                )
                originalFile.writeText(gson.toJson(payload), Charsets.UTF_8)
            }
        }
    }

    suspend fun listSnapshots(): List<ExerciseBackupFileInfo> {
        ensureOriginalSnapshot()
        return withContext(Dispatchers.IO) {
            val files = backupDir().listFiles { f -> f.isFile && f.extension.equals("json", ignoreCase = true) }
                ?.toList()
                .orEmpty()

            files.map { file ->
                val parsed = runCatching {
                    gson.fromJson(file.readText(Charsets.UTF_8), ExerciseCatalogBackup::class.java)
                }.getOrNull()
                val isOriginal = file.name.equals(ORIGINAL_FILE_NAME, ignoreCase = true)
                ExerciseBackupFileInfo(
                    fileName = file.name,
                    displayName = file.nameWithoutExtension,
                    exerciseCount = parsed?.exercises?.size ?: 0,
                    lastModifiedMillis = file.lastModified(),
                    isOriginal = isOriginal
                )
            }.sortedWith(
                compareByDescending<ExerciseBackupFileInfo> { it.isOriginal }
                    .thenByDescending { it.lastModifiedMillis }
            )
        }
    }

    suspend fun saveCurrentExercisesSnapshot(date: LocalDate = LocalDate.now()): ExerciseBackupFileInfo {
        ensureOriginalSnapshot()
        val currentExercises = db.exerciseDao().getAll()
        return withContext(Dispatchers.IO) {
            val dir = backupDir()
            val existing = dir.list()?.toSet().orEmpty()
            val fileName = buildDatedFileName(date, existing)
            val file = File(dir, fileName)
            val payload = ExerciseCatalogBackup(
                version = 1,
                label = file.nameWithoutExtension,
                exportedAtMillis = System.currentTimeMillis(),
                exercises = currentExercises
            )
            file.writeText(gson.toJson(payload), Charsets.UTF_8)
            ExerciseBackupFileInfo(
                fileName = file.name,
                displayName = file.nameWithoutExtension,
                exerciseCount = currentExercises.size,
                lastModifiedMillis = file.lastModified(),
                isOriginal = false
            )
        }
    }

    suspend fun readSnapshotJson(fileName: String): String {
        return withContext(Dispatchers.IO) {
            val file = validateFileName(fileName)
            if (!file.exists()) throw IllegalStateException("Backup file not found: $fileName")
            file.readText(Charsets.UTF_8)
        }
    }

    /**
     * Restores exercise settings/ranks/flags from JSON without deleting existing exercise rows,
     * preserving all workout history and routine foreign keys.
     */
    suspend fun restoreExercisesFromJson(json: String): Result<ExerciseRestoreSummary> {
        return runCatching {
            val payload = gson.fromJson(json, ExerciseCatalogBackup::class.java)
                ?: throw IllegalArgumentException("Exercise backup file is empty or invalid.")
            if (payload.exercises.isEmpty()) {
                throw IllegalArgumentException("Exercise backup contains no exercises.")
            }

            db.withTransaction {
                val existing = db.exerciseDao().getAll()
                val byKey = existing.associateBy {
                    HevyCsvImporter.normalizeExerciseName(it.name) to it.equipment
                }.toMutableMap()
                val byNorm = existing.associateBy {
                    HevyCsvImporter.normalizeExerciseName(it.name)
                }.toMutableMap()

                var updated = 0
                var inserted = 0

                for (incoming in payload.exercises) {
                    val norm = HevyCsvImporter.normalizeExerciseName(incoming.name)
                    val match = byKey[norm to incoming.equipment] ?: byNorm[norm]
                    if (match != null) {
                        val merged = incoming.copy(id = match.id)
                        db.exerciseDao().update(merged)
                        updated++
                    } else {
                        val newId = db.exerciseDao().insert(incoming.copy(id = 0))
                        val created = incoming.copy(id = newId)
                        byKey[norm to created.equipment] = created
                        byNorm[norm] = created
                        inserted++
                    }
                }

                ExerciseRestoreSummary(updatedCount = updated, insertedCount = inserted)
            }
        }
    }

    companion object {
        const val ORIGINAL_FILE_NAME = "original.json"
        private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.US)

        fun buildDatedFileName(date: LocalDate, existingNames: Set<String>): String {
            val lowerSet = existingNames.map { it.lowercase(Locale.US) }.toSet()
            val base = "exercise update ${date.format(DATE_FORMATTER)}"
            val first = "$base.json"
            if (!lowerSet.contains(first.lowercase(Locale.US))) return first

            var suffix = 2
            while (true) {
                val candidate = "$base ($suffix).json"
                if (!lowerSet.contains(candidate.lowercase(Locale.US))) return candidate
                suffix++
            }
        }
    }
}
