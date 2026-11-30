package com.ironlog.app.data.local

import android.content.Context
import com.google.gson.Gson
import com.ironlog.app.data.model.SetType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class ActiveSetSnapshot(
    val localId: String,
    val setType: SetType,
    val weightText: String,
    val repsText: String,
    val leftRepsText: String,
    val rightRepsText: String,
    val rpeText: String,
    val isCompleted: Boolean,
    val clusterTargetMiniSets: Int? = null,
    val clusterRepsPerMini: Int? = null,
    val clusterIntraRestSeconds: Int? = null,
    val clusterCompletedReps: List<Int>? = null
)

data class ActiveExerciseSnapshot(
    val localId: String,
    val exerciseId: Long,
    val restSeconds: Int,
    val notes: String,
    val backupExerciseIds: List<Long>,
    val sets: List<ActiveSetSnapshot>
)

data class ActiveWorkoutSnapshot(
    val isMinimized: Boolean = false,
    val title: String = "Workout",
    val gymName: String = "",
    val bodyweightKg: Double? = null,
    val routineId: Long? = null,
    val startTimeMillis: Long = 0L,
    val notes: String = "",
    val exercises: List<ActiveExerciseSnapshot> = emptyList(),
    val restEndMillis: Long = 0L,
    val restTotalSeconds: Int = 90,
    val restLabel: String = ""
)

class ActiveWorkoutPersistence(context: Context) {

    private val gson = Gson()
    private val file = File(context.filesDir, "active_workout_draft.json")

    suspend fun save(snapshot: ActiveWorkoutSnapshot) = withContext(Dispatchers.IO) {
        runCatching {
            val json = gson.toJson(snapshot)
            val tmp = File(file.parentFile, "active_workout_draft.tmp")
            tmp.writeText(json, Charsets.UTF_8)
            tmp.renameTo(file)
        }
    }

    suspend fun load(): ActiveWorkoutSnapshot? = withContext(Dispatchers.IO) {
        runCatching {
            if (!file.exists()) return@withContext null
            val json = file.readText(Charsets.UTF_8)
            if (json.isBlank()) return@withContext null
            gson.fromJson(json, ActiveWorkoutSnapshot::class.java)
        }.getOrNull()
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        runCatching {
            if (file.exists()) file.delete()
        }
    }
}
