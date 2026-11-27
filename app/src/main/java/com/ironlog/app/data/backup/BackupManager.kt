package com.ironlog.app.data.backup

import androidx.room.withTransaction
import com.google.gson.GsonBuilder
import com.ironlog.app.data.local.IronLogDatabase
import com.ironlog.app.data.local.entity.BodyMeasurementEntity
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.local.entity.RoutineEntity
import com.ironlog.app.data.local.entity.RoutineExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutEntity
import com.ironlog.app.data.local.entity.WorkoutExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutSetEntity
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.util.Formatters

data class BackupPayload(
    val version: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val exercises: List<ExerciseEntity> = emptyList(),
    val routines: List<RoutineEntity> = emptyList(),
    val routineExercises: List<RoutineExerciseEntity> = emptyList(),
    val workouts: List<WorkoutEntity> = emptyList(),
    val workoutExercises: List<WorkoutExerciseEntity> = emptyList(),
    val workoutSets: List<WorkoutSetEntity> = emptyList(),
    val bodyMeasurements: List<BodyMeasurementEntity> = emptyList()
)

data class BackupImportSummary(
    val exercisesCount: Int,
    val routinesCount: Int,
    val workoutsCount: Int,
    val measurementsCount: Int
)

class BackupManager(private val db: IronLogDatabase) {

    private val gson = GsonBuilder().setPrettyPrinting().create()

    suspend fun exportToJson(): String {
        val payload = BackupPayload(
            version = 1,
            exportedAtMillis = System.currentTimeMillis(),
            exercises = db.exerciseDao().getAll(),
            routines = db.routineDao().getAllRoutines(),
            routineExercises = db.routineDao().getAllRoutineExercises(),
            workouts = db.workoutDao().getAllWorkouts(),
            workoutExercises = db.workoutDao().getAllWorkoutExercises(),
            workoutSets = db.workoutDao().getAllWorkoutSets(),
            bodyMeasurements = db.bodyMeasurementDao().getAll()
        )
        return gson.toJson(payload)
    }

    suspend fun importFromJson(json: String): Result<BackupImportSummary> {
        return runCatching {
            val payload = gson.fromJson(json, BackupPayload::class.java)
                ?: throw IllegalArgumentException("Backup file is empty or invalid.")
            if (payload.exercises.isEmpty()) {
                throw IllegalArgumentException("Backup file contains no exercises.")
            }

            db.withTransaction {
                // Delete parent tables (cascades clean child tables)
                db.workoutDao().deleteAllWorkouts()
                db.routineDao().deleteAllRoutines()
                db.exerciseDao().deleteAll()
                db.bodyMeasurementDao().deleteAll()

                // Re-insert in foreign-key dependency order
                db.exerciseDao().insertAll(payload.exercises)
                if (payload.routines.isNotEmpty()) {
                    db.routineDao().insertRoutines(payload.routines)
                }
                if (payload.routineExercises.isNotEmpty()) {
                    db.routineDao().insertRoutineExercises(payload.routineExercises)
                }
                if (payload.workouts.isNotEmpty()) {
                    db.workoutDao().insertWorkouts(payload.workouts)
                }
                if (payload.workoutExercises.isNotEmpty()) {
                    db.workoutDao().insertWorkoutExercises(payload.workoutExercises)
                }
                if (payload.workoutSets.isNotEmpty()) {
                    db.workoutDao().insertWorkoutSets(payload.workoutSets)
                }
                if (payload.bodyMeasurements.isNotEmpty()) {
                    db.bodyMeasurementDao().insertAll(payload.bodyMeasurements)
                }
            }

            BackupImportSummary(
                exercisesCount = payload.exercises.size,
                routinesCount = payload.routines.size,
                workoutsCount = payload.workouts.size,
                measurementsCount = payload.bodyMeasurements.size
            )
        }
    }

    suspend fun exportWorkoutsToCsv(unit: WeightUnit): String {
        val exercisesById = db.exerciseDao().getAll().associateBy { it.id }
        val workouts = db.workoutDao().getAllWorkouts()
        val workoutExercisesByWorkout = db.workoutDao().getAllWorkoutExercises()
            .groupBy { it.workoutId }
        val setsByWorkoutExercise = db.workoutDao().getAllWorkoutSets()
            .groupBy { it.workoutExerciseId }

        val sb = StringBuilder()
        sb.appendLine("title,start_time,end_time,workout_notes,exercise_title,set_index,set_type,weight_${unit.label},reps,rpe,is_pr,exercise_notes")

        for (workout in workouts) {
            val startStr = Formatters.formatIsoDateTime(workout.startTimeMillis)
            val endStr = Formatters.formatIsoDateTime(workout.endTimeMillis)
            val wExercises = workoutExercisesByWorkout[workout.id].orEmpty().sortedBy { it.orderIndex }

            for (we in wExercises) {
                val exName = exercisesById[we.exerciseId]?.name ?: "Unknown Exercise"
                val sets = setsByWorkoutExercise[we.id].orEmpty().sortedBy { it.setIndex }
                for (set in sets) {
                    val weightVal = Formatters.formatNumber(Formatters.kgToDisplay(set.weightKg, unit))
                    val rpeStr = set.rpe?.let { Formatters.formatNumber(it.toDouble()) } ?: ""
                    sb.append(csvEscape(workout.title)).append(',')
                    sb.append(csvEscape(startStr)).append(',')
                    sb.append(csvEscape(endStr)).append(',')
                    sb.append(csvEscape(workout.notes)).append(',')
                    sb.append(csvEscape(exName)).append(',')
                    sb.append(set.setIndex).append(',')
                    sb.append(set.setType.displayName).append(',')
                    sb.append(weightVal).append(',')
                    sb.append(set.reps).append(',')
                    sb.append(rpeStr).append(',')
                    sb.append(if (set.isPr) "true" else "false").append(',')
                    sb.appendLine(csvEscape(we.notes))
                }
            }
        }
        return sb.toString()
    }

    private fun csvEscape(raw: String): String {
        val needsQuotes = raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
        if (!needsQuotes) return raw
        return "\"${raw.replace("\"", "\"\"")}\""
    }
}
