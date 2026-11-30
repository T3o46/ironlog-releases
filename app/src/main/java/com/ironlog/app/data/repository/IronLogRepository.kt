package com.ironlog.app.data.repository

import androidx.room.withTransaction
import com.ironlog.app.data.backup.HevyCsvImporter
import com.ironlog.app.data.backup.HevyMeasurementsImporter
import com.ironlog.app.data.local.IronLogDatabase
import com.ironlog.app.data.local.SeedData
import com.ironlog.app.data.local.entity.BodyMeasurementEntity
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.local.entity.RoutineEntity
import com.ironlog.app.data.local.entity.RoutineExerciseEntity
import com.ironlog.app.data.local.entity.RoutineWithExercises
import com.ironlog.app.data.local.entity.WorkoutEntity
import com.ironlog.app.data.local.entity.WorkoutExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutSetEntity
import com.ironlog.app.data.local.entity.WorkoutWithDetails
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MovementAnimationType
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.MuscleRank
import com.ironlog.app.data.model.RoutinePlannedSet
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.PrAchievementType
import com.ironlog.app.util.ExerciseNameCleaner
import com.ironlog.app.util.Formatters
import com.ironlog.app.util.GymTitleParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class RoutineExerciseDraft(
    val exerciseId: Long,
    val targetSets: Int,
    val targetReps: String,
    val restSeconds: Int,
    val notes: String = "",
    val backupExerciseIds: List<Long> = emptyList(),
    val plannedSets: List<RoutinePlannedSet> = emptyList()
)

data class WorkoutExerciseDraft(
    val exerciseId: Long,
    val restSeconds: Int,
    val notes: String,
    val sets: List<WorkoutSetDraft>
)

data class WorkoutSetDraft(
    val setType: SetType,
    val weightKg: Double,
    val reps: Int,
    val leftReps: Int? = null,
    val rightReps: Int? = null,
    val rpe: Float?,
    val isCompleted: Boolean,
    val clusterReps: String? = null,
    val clusterRestSeconds: Int? = null
)

data class SavedWorkoutSummary(
    val workoutId: Long,
    val title: String,
    val durationMillis: Long,
    val totalVolumeKg: Double,
    val totalSets: Int,
    val prCount: Int,
    val achievementCounts: Map<PrAchievementType, Int> = emptyMap()
)

class IronLogRepository(private val db: IronLogDatabase) {

    private val exerciseDao = db.exerciseDao()
    private val routineDao = db.routineDao()
    private val workoutDao = db.workoutDao()
    private val bodyMeasurementDao = db.bodyMeasurementDao()

    private val seedMutex = Mutex()
    @Volatile
    private var seeded = false

    val exercisesFlow: Flow<List<ExerciseEntity>> = exerciseDao.observeAll()
    val routinesFlow: Flow<List<RoutineWithExercises>> = routineDao.observeAllWithExercises()
    val workoutsFlow: Flow<List<WorkoutWithDetails>> = workoutDao.observeAllWithDetails()
    val bodyMeasurementsFlow: Flow<List<BodyMeasurementEntity>> = bodyMeasurementDao.observeAll()

    fun observeExercise(id: Long): Flow<ExerciseEntity?> = exerciseDao.observeById(id)
    fun observeWorkout(id: Long): Flow<WorkoutWithDetails?> = workoutDao.observeWithDetails(id)

    /**
     * Non-destructively seeds and upgrades the built-in exercise catalog & default routines.
     * Existing user workouts, custom exercises, and admin-edited exercises are always preserved.
     */
    suspend fun ensureSeeded() {
        if (seeded) return
        seedMutex.withLock {
            if (seeded) return
            db.withTransaction {
                // Clean any redundant trailing equipment suffixes like "(Cable)", "(Machine)", "(Barbell)"
                // in-place while preserving exercise IDs, history, PRs, and routines.
                val existing = exerciseDao.getAll().map { ex ->
                    val cleaned = ExerciseNameCleaner.stripEquipmentSuffix(ex.name)
                    if (cleaned != ex.name) {
                        val updated = ex.copy(name = cleaned)
                        exerciseDao.update(updated)
                        updated
                    } else {
                        ex
                    }
                }

                val existingByKey = existing.associateBy {
                    HevyCsvImporter.normalizeExerciseName(it.name) to it.equipment
                }.toMutableMap()
                val existingByNorm = existing.associateBy {
                    HevyCsvImporter.normalizeExerciseName(it.name)
                }.toMutableMap()

                val toInsert = mutableListOf<ExerciseEntity>()

                for (seed in SeedData.defaultExercises) {
                    val norm = HevyCsvImporter.normalizeExerciseName(seed.name)
                    val match = existingByKey[norm to seed.equipment]
                    if (match == null) {
                        toInsert.add(seed)
                    } else if (!match.isCustom && match.muscleRanks.isEmpty()) {
                        // Backfill v2 metadata for exercises migrated from v1 without touching admin edits
                        exerciseDao.update(
                            match.copy(
                                muscleGroup = seed.muscleGroup,
                                secondaryMuscleGroup = seed.secondaryMuscleGroup,
                                muscleRanks = seed.muscleRanks,
                                isUnilateral = seed.isUnilateral,
                                usesBodyweight = seed.usesBodyweight,
                                bodyweightFactor = seed.bodyweightFactor,
                                movementType = seed.movementType,
                                instructions = match.instructions.ifBlank { seed.instructions }
                            )
                        )
                    }
                }

                if (toInsert.isNotEmpty()) {
                    val newIds = exerciseDao.insertAll(toInsert)
                    toInsert.zip(newIds).forEach { (ex, id) ->
                        val saved = ex.copy(id = id)
                        val norm = HevyCsvImporter.normalizeExerciseName(saved.name)
                        existingByKey[norm to saved.equipment] = saved
                        existingByNorm.putIfAbsent(norm, saved)
                    }
                }

                if (routineDao.count() == 0) {
                    val now = System.currentTimeMillis()
                    SeedData.defaultRoutineTemplates.forEachIndexed { idx, template ->
                        val routineId = routineDao.insertRoutine(
                            RoutineEntity(
                                name = template.name,
                                description = template.description,
                                createdAt = now - (idx * 60_000L),
                                isTemplate = true
                            )
                        )
                        val items = template.exercises.mapIndexedNotNull { exIdx, exSeed ->
                            val cleanSeedName = ExerciseNameCleaner.stripEquipmentSuffix(exSeed.exerciseName)
                            val seedNorm = HevyCsvImporter.normalizeExerciseName(cleanSeedName)
                            val seedEquip = HevyCsvImporter.inferEquipment(exSeed.exerciseName)
                            val exEntity = existingByKey[seedNorm to seedEquip]
                                ?: existingByNorm[seedNorm]
                                ?: return@mapIndexedNotNull null
                            RoutineExerciseEntity(
                                routineId = routineId,
                                exerciseId = exEntity.id,
                                orderIndex = exIdx,
                                targetSets = exSeed.targetSets,
                                targetReps = exSeed.targetReps,
                                restSeconds = exSeed.restSeconds
                            )
                        }
                        if (items.isNotEmpty()) {
                            routineDao.insertRoutineExercises(items)
                        }
                    }
                }
            }
            seeded = true
        }
    }

    suspend fun getExerciseById(id: Long): ExerciseEntity? = exerciseDao.getById(id)

    suspend fun updateExerciseBackups(exerciseId: Long, backupIds: List<Long>) {
        val current = exerciseDao.getById(exerciseId) ?: return
        val cleaned = backupIds.filter { it != exerciseId }.distinct()
        exerciseDao.update(current.copy(backupExerciseIds = cleaned))
    }

    suspend fun getRoutineWithExercises(routineId: Long): RoutineWithExercises? =
        routineDao.getWithExercises(routineId)

    suspend fun getLastSessionSets(exerciseId: Long, gymName: String = ""): List<WorkoutSetEntity> {
        val cleanGym = gymName.trim()
        if (cleanGym.isNotEmpty()) {
            val gymSets = workoutDao.getLastSessionSetsForExerciseInGym(exerciseId, cleanGym)
            if (gymSets.isNotEmpty()) return gymSets
        }
        return workoutDao.getLastSessionSetsForExercise(exerciseId)
    }

    suspend fun addCustomExercise(
        name: String,
        muscleGroup: MuscleGroup,
        secondaryMuscleGroup: MuscleGroup?,
        equipment: Equipment,
        instructions: String,
        defaultRestSeconds: Int = 90,
        isUnilateral: Boolean = false,
        usesBodyweight: Boolean = (equipment == Equipment.BODYWEIGHT),
        bodyweightFactor: Double = if (equipment == Equipment.BODYWEIGHT) 1.0 else 0.0,
        movementType: MovementAnimationType = MovementAnimationType.GENERAL
    ): Long {
        val ranks = buildList {
            add(MuscleRank(muscleGroup, 1, 100))
            if (secondaryMuscleGroup != null && secondaryMuscleGroup != muscleGroup) {
                add(MuscleRank(secondaryMuscleGroup, 2, 55))
            }
        }
        return exerciseDao.insert(
            ExerciseEntity(
                name = name.trim(),
                muscleGroup = muscleGroup,
                secondaryMuscleGroup = secondaryMuscleGroup,
                equipment = equipment,
                instructions = instructions.trim(),
                isCustom = true,
                defaultRestSeconds = defaultRestSeconds,
                muscleRanks = ranks,
                isUnilateral = isUnilateral,
                usesBodyweight = usesBodyweight,
                bodyweightFactor = if (usesBodyweight) bodyweightFactor.coerceIn(0.1, 1.5) else 0.0,
                movementType = movementType
            )
        )
    }

    suspend fun updateExercise(exercise: ExerciseEntity) {
        val normalizedRanks = exercise.effectiveMuscleRanks()
            .sortedBy { it.rank }
            .mapIndexed { idx, r -> r.copy(rank = idx + 1) }
        val primary = normalizedRanks.firstOrNull()?.muscleGroup ?: exercise.muscleGroup
        val secondary = normalizedRanks.getOrNull(1)?.muscleGroup
        exerciseDao.update(
            exercise.copy(
                muscleGroup = primary,
                secondaryMuscleGroup = secondary,
                muscleRanks = normalizedRanks,
                bodyweightFactor = if (exercise.usesBodyweight) {
                    exercise.bodyweightFactor.coerceIn(0.1, 1.5)
                } else 0.0
            )
        )
    }

    suspend fun deleteExercise(exercise: ExerciseEntity) {
        exerciseDao.delete(exercise)
    }

    suspend fun saveRoutine(
        existingRoutineId: Long?,
        name: String,
        description: String,
        items: List<RoutineExerciseDraft>
    ): Long {
        return db.withTransaction {
            val routineId = if (existingRoutineId != null && existingRoutineId > 0) {
                val existing = routineDao.getWithExercises(existingRoutineId)?.routine
                routineDao.updateRoutine(
                    RoutineEntity(
                        id = existingRoutineId,
                        name = name.trim(),
                        description = description.trim(),
                        createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                        isTemplate = false
                    )
                )
                routineDao.deleteRoutineExercises(existingRoutineId)
                existingRoutineId
            } else {
                routineDao.insertRoutine(
                    RoutineEntity(
                        name = name.trim(),
                        description = description.trim(),
                        createdAt = System.currentTimeMillis(),
                        isTemplate = false
                    )
                )
            }

            val entities = items.mapIndexed { idx, draft ->
                RoutineExerciseEntity(
                    routineId = routineId,
                    exerciseId = draft.exerciseId,
                    orderIndex = idx,
                    targetSets = draft.targetSets.coerceIn(1, 20),
                    targetReps = draft.targetReps.ifBlank { "8-12" },
                    restSeconds = draft.restSeconds.coerceIn(15, 600),
                    notes = draft.notes,
                    backupExerciseIds = draft.backupExerciseIds.filter { it != draft.exerciseId }.distinct(),
                    plannedSets = draft.plannedSets
                )
            }
            if (entities.isNotEmpty()) {
                routineDao.insertRoutineExercises(entities)
            }
            routineId
        }
    }

    suspend fun duplicateRoutine(routineId: Long): Long? {
        val original = routineDao.getWithExercises(routineId) ?: return null
        val sortedExercises = original.exercises.sortedBy { it.routineExercise.orderIndex }
        return saveRoutine(
            existingRoutineId = null,
            name = "${original.routine.name} (Copy)",
            description = original.routine.description,
            items = sortedExercises.map {
                RoutineExerciseDraft(
                    exerciseId = it.routineExercise.exerciseId,
                    targetSets = it.routineExercise.targetSets,
                    targetReps = it.routineExercise.targetReps,
                    restSeconds = it.routineExercise.restSeconds,
                    notes = it.routineExercise.notes,
                    backupExerciseIds = it.routineExercise.backupExerciseIds,
                    plannedSets = it.routineExercise.plannedSets
                )
            }
        )
    }

    suspend fun deleteRoutine(routineId: Long) {
        routineDao.deleteRoutineById(routineId)
    }

    suspend fun createRoutineFromWorkout(workoutId: Long, routineName: String): Long? {
        val workout = workoutDao.getWithDetails(workoutId) ?: return null
        val sorted = workout.exercises.sortedBy { it.workoutExercise.orderIndex }
        if (sorted.isEmpty()) return null
        return saveRoutine(
            existingRoutineId = null,
            name = routineName.ifBlank { workout.workout.title },
            description = "Saved from ${Formatters.formatShortDate(workout.workout.startTimeMillis)} workout",
            items = sorted.map { ex ->
                val workingSets = ex.sets.filter { it.isCompleted && it.setType != SetType.WARMUP }
                val setCount = workingSets.size.coerceAtLeast(ex.sets.size).coerceAtLeast(1)
                val avgReps = workingSets.map { it.reps }.filter { it > 0 }.average()
                val repStr = if (avgReps.isNaN()) "8-12" else avgReps.toInt().toString()
                val sourceSets = ex.sets.filter { it.isCompleted }.ifEmpty { ex.sets }
                val plannedSets = sourceSets.sortedBy { it.setIndex }.map { s ->
                    val parsedCluster = if (s.setType == SetType.CLUSTER) Formatters.parseClusterReps(s.clusterReps) else emptyList()
                    RoutinePlannedSet(
                        setType = s.setType,
                        targetWeightKg = s.weightKg.takeIf { it > 0.0 },
                        targetReps = s.reps.takeIf { it > 0 }?.toString() ?: "8-12",
                        targetRpe = s.rpe,
                        clusterMiniSets = if (s.setType == SetType.CLUSTER) parsedCluster.size.takeIf { it >= 2 } ?: 4 else null,
                        clusterRepsPerMini = if (s.setType == SetType.CLUSTER) parsedCluster.firstOrNull() ?: 1 else null,
                        clusterIntraRestSeconds = if (s.setType == SetType.CLUSTER) s.clusterRestSeconds ?: 30 else null
                    )
                }
                RoutineExerciseDraft(
                    exerciseId = ex.workoutExercise.exerciseId,
                    targetSets = setCount,
                    targetReps = repStr,
                    restSeconds = ex.workoutExercise.restSeconds,
                    notes = ex.workoutExercise.notes,
                    plannedSets = plannedSets
                )
            }
        )
    }

    /**
     * Persists a completed workout, automatically computing volume (including user's bodyweight
     * on bodyweight exercises and L+R reps on unilateral exercises) and Personal Records.
     */
    suspend fun saveCompletedWorkout(
        title: String,
        routineId: Long?,
        startTimeMillis: Long,
        endTimeMillis: Long,
        notes: String,
        gymName: String,
        exercises: List<WorkoutExerciseDraft>,
        userBodyweightKg: Double
    ): SavedWorkoutSummary {
        return db.withTransaction {
            var totalVolumeKg = 0.0
            var totalCompletedSets = 0
            var totalPrs = 0
            val achievementCounts = linkedMapOf<PrAchievementType, Int>()

            data class PreparedExercise(
                val draft: WorkoutExerciseDraft,
                val setsWithPr: List<Pair<WorkoutSetDraft, Boolean>>
            )

            val prepared = exercises.mapNotNull { exDraft ->
                val completedSets = exDraft.sets.filter { it.isCompleted }
                if (completedSets.isEmpty()) return@mapNotNull null

                val exerciseEntity = exerciseDao.getById(exDraft.exerciseId)
                val bwAddition = if (exerciseEntity?.usesBodyweight == true) {
                    userBodyweightKg * exerciseEntity.bodyweightFactor
                } else 0.0
                val isUnilateral = exerciseEntity?.isUnilateral == true

                val historySets = workoutDao.getAllCompletedSetsForExercise(exDraft.exerciseId)
                val workingHistory = historySets.filter { it.setType != SetType.WARMUP }
                val hasHistory = workingHistory.isNotEmpty()
                var bestHistLoad = workingHistory.maxOfOrNull { it.weightKg + bwAddition } ?: 0.0
                var bestHistE1Rm = workingHistory.maxOfOrNull { s ->
                    val perSideReps = if (isUnilateral && s.leftReps != null && s.rightReps != null) {
                        maxOf(s.leftReps, s.rightReps)
                    } else s.reps
                    Formatters.estimateOneRepMax(s.weightKg + bwAddition, perSideReps)
                } ?: 0.0
                var bestHistSetVol = workingHistory.maxOfOrNull { s ->
                    val totalReps = if (isUnilateral && s.leftReps != null && s.rightReps != null) {
                        s.leftReps + s.rightReps
                    } else s.reps
                    (s.weightKg + bwAddition) * totalReps
                } ?: 0.0
                val bestHistSessionVol = workingHistory
                    .groupBy { it.workoutExerciseId }
                    .values
                    .maxOfOrNull { exSets ->
                        exSets.sumOf { s ->
                            val totalReps = if (isUnilateral && s.leftReps != null && s.rightReps != null) {
                                s.leftReps + s.rightReps
                            } else s.reps
                            (s.weightKg + bwAddition) * totalReps
                        }
                    } ?: 0.0

                var currentExSessionVol = 0.0
                val tagged = completedSets.map { set ->
                    val effectiveLoad = set.weightKg + bwAddition
                    val totalReps = if (isUnilateral && set.leftReps != null && set.rightReps != null) {
                        set.leftReps + set.rightReps
                    } else set.reps
                    val perSideReps = if (isUnilateral && set.leftReps != null && set.rightReps != null) {
                        maxOf(set.leftReps, set.rightReps)
                    } else set.reps

                    val setVol = effectiveLoad * totalReps
                    if (set.setType != SetType.WARMUP) {
                        totalVolumeKg += setVol
                        currentExSessionVol += setVol
                    }
                    totalCompletedSets += 1

                    val e1rm = Formatters.estimateOneRepMax(effectiveLoad, perSideReps)
                    var isPr = false
                    if (hasHistory && set.setType != SetType.WARMUP && effectiveLoad > 0.0 && perSideReps > 0) {
                        if (effectiveLoad > bestHistLoad + 1e-4) {
                            bestHistLoad = effectiveLoad
                            achievementCounts[PrAchievementType.MAX_LOAD] =
                                (achievementCounts[PrAchievementType.MAX_LOAD] ?: 0) + 1
                            totalPrs += 1
                            isPr = true
                        }
                        if (e1rm > bestHistE1Rm + 1e-4) {
                            bestHistE1Rm = e1rm
                            achievementCounts[PrAchievementType.EST_1RM] =
                                (achievementCounts[PrAchievementType.EST_1RM] ?: 0) + 1
                            totalPrs += 1
                            isPr = true
                        }
                        if (setVol > bestHistSetVol + 1e-4) {
                            bestHistSetVol = setVol
                            achievementCounts[PrAchievementType.BEST_SET_VOLUME] =
                                (achievementCounts[PrAchievementType.BEST_SET_VOLUME] ?: 0) + 1
                            totalPrs += 1
                            isPr = true
                        }
                    }
                    set.copy(reps = totalReps) to isPr
                }
                if (hasHistory && currentExSessionVol > bestHistSessionVol + 1e-4) {
                    achievementCounts[PrAchievementType.SESSION_VOLUME] =
                        (achievementCounts[PrAchievementType.SESSION_VOLUME] ?: 0) + 1
                    totalPrs += 1
                }
                PreparedExercise(exDraft, tagged)
            }

            val workoutId = workoutDao.insertWorkout(
                WorkoutEntity(
                    title = title.ifBlank { "Workout" },
                    routineId = routineId,
                    startTimeMillis = startTimeMillis,
                    endTimeMillis = endTimeMillis,
                    notes = notes.trim(),
                    gymName = gymName.trim(),
                    bodyweightKg = userBodyweightKg,
                    totalVolumeKg = totalVolumeKg,
                    totalSets = totalCompletedSets,
                    prCount = totalPrs
                )
            )

            prepared.forEachIndexed { exIdx, item ->
                val workoutExId = workoutDao.insertWorkoutExercise(
                    WorkoutExerciseEntity(
                        workoutId = workoutId,
                        exerciseId = item.draft.exerciseId,
                        orderIndex = exIdx,
                        restSeconds = item.draft.restSeconds,
                        notes = item.draft.notes.trim()
                    )
                )
                val setEntities = item.setsWithPr.mapIndexed { sIdx, (setDraft, isPr) ->
                    WorkoutSetEntity(
                        workoutExerciseId = workoutExId,
                        setIndex = sIdx + 1,
                        setType = setDraft.setType,
                        weightKg = setDraft.weightKg,
                        reps = setDraft.reps,
                        leftReps = setDraft.leftReps,
                        rightReps = setDraft.rightReps,
                        rpe = setDraft.rpe,
                        isCompleted = true,
                        isPr = isPr,
                        clusterReps = setDraft.clusterReps,
                        clusterRestSeconds = setDraft.clusterRestSeconds
                    )
                }
                workoutDao.insertWorkoutSets(setEntities)
            }

            SavedWorkoutSummary(
                workoutId = workoutId,
                title = title.ifBlank { "Workout" },
                durationMillis = (endTimeMillis - startTimeMillis).coerceAtLeast(0L),
                totalVolumeKg = totalVolumeKg,
                totalSets = totalCompletedSets,
                prCount = totalPrs,
                achievementCounts = achievementCounts
            )
        }
    }

    suspend fun saveActivityLog(
        title: String,
        description: String,
        dateMillis: Long = System.currentTimeMillis()
    ): Long {
        return workoutDao.insertWorkout(
            WorkoutEntity(
                title = title.trim().ifBlank { "Activity" },
                routineId = null,
                startTimeMillis = dateMillis,
                endTimeMillis = dateMillis,
                notes = description.trim(),
                gymName = "",
                bodyweightKg = null,
                totalVolumeKg = 0.0,
                totalSets = 0,
                prCount = 0
            )
        )
    }

    suspend fun updateWorkoutMeta(
        workoutId: Long,
        title: String,
        notes: String,
        gymName: String? = null,
        bodyweightKg: Double? = null
    ) {
        val detail = workoutDao.getWithDetails(workoutId) ?: return
        val current = detail.workout
        val finalBw = bodyweightKg ?: current.bodyweightKg
        val bwChanged = bodyweightKg != null && bodyweightKg != current.bodyweightKg

        val updatedVolume = if (bwChanged && finalBw != null) {
            detail.exercises.sumOf { exWithSets ->
                val bwAdd = if (exWithSets.exercise.usesBodyweight) {
                    finalBw * exWithSets.exercise.bodyweightFactor
                } else 0.0
                exWithSets.sets
                    .filter { it.isCompleted && it.setType != SetType.WARMUP }
                    .sumOf { s ->
                        val reps = if (exWithSets.exercise.isUnilateral && s.leftReps != null && s.rightReps != null) {
                            s.leftReps + s.rightReps
                        } else s.reps
                        (s.weightKg + bwAdd) * reps
                    }
            }
        } else {
            current.totalVolumeKg
        }

        workoutDao.updateWorkout(
            current.copy(
                title = title.ifBlank { current.title },
                notes = notes.trim(),
                gymName = gymName?.trim() ?: current.gymName,
                bodyweightKg = finalBw,
                totalVolumeKg = updatedVolume
            )
        )
    }

    /**
     * Scans workout titles and extracts the gym name at the end of each workout title.
     * Returns (updatedWorkoutsCount, allDiscoveredGymNames).
     */
    suspend fun autoTagGymsFromTitles(
        knownGyms: Collection<String>,
        overwriteExisting: Boolean = false
    ): Pair<Int, Set<String>> {
        return db.withTransaction {
            val allWorkouts = workoutDao.getAllWorkouts()
            val discovered = linkedSetOf<String>()
            var updated = 0

            for (w in allWorkouts) {
                var finalGym = w.gymName.trim()
                if (overwriteExisting || finalGym.isBlank()) {
                    val parsed = GymTitleParser.extractGymFromTitle(w.title, knownGyms)
                    if (parsed.isNotBlank()) {
                        finalGym = parsed
                    }
                }
                if (finalGym.isNotBlank()) {
                    discovered.add(finalGym)
                }
                val cleanedTitle = if (finalGym.isNotBlank()) {
                    GymTitleParser.stripGymFromTitle(w.title, finalGym)
                } else {
                    w.title
                }
                if (!finalGym.equals(w.gymName, ignoreCase = true) || cleanedTitle != w.title) {
                    workoutDao.updateWorkout(w.copy(title = cleanedTitle, gymName = finalGym))
                    updated++
                }
            }
            updated to discovered
        }
    }

    /**
     * Reconstructs routines from the user's logged/imported workout history by taking the most recent
     * session for each distinct workout title, preserving exact exercise order, working set count,
     * and observed rep range. Skips generic default titles and existing non-template routines.
     */
    suspend fun generateRoutinesFromWorkoutHistory(): Int {
        val ignoredTitles = setOf(
            "workout", "hevy workout", "morning workout", "afternoon workout", "evening workout"
        )

        return db.withTransaction {
            val allWorkouts = workoutDao.getAllWorkouts().sortedByDescending { it.startTimeMillis }
            if (allWorkouts.isEmpty()) return@withTransaction 0

            val existingRoutines = routineDao.getAllRoutines()
            val existingByLower = existingRoutines.associateBy { it.name.trim().lowercase() }.toMutableMap()

            // Group workouts by normalized title; list is already newest-first
            val grouped = linkedMapOf<String, MutableList<WorkoutEntity>>()
            for (w in allWorkouts) {
                val cleanTitle = w.title.trim()
                val lower = cleanTitle.lowercase()
                if (cleanTitle.isEmpty() || lower in ignoredTitles) continue
                grouped.getOrPut(lower) { mutableListOf() }.add(w)
            }

            val allExercisesById = exerciseDao.getAll().associateBy { it.id }
            val allWeByWorkout = workoutDao.getAllWorkoutExercises().groupBy { it.workoutId }
            val allSetsByWe = workoutDao.getAllWorkoutSets().groupBy { it.workoutExerciseId }

            var createdOrUpdated = 0

            for ((lowerTitle, sessions) in grouped) {
                val existing = existingByLower[lowerTitle]
                // Never overwrite a routine the user already created/edited manually
                if (existing != null && !existing.isTemplate) continue

                // Pick the most recent session with exercises
                val latestWithExercises = sessions.firstOrNull { w ->
                    allWeByWorkout[w.id].orEmpty().isNotEmpty()
                } ?: continue

                val wExercises = allWeByWorkout[latestWithExercises.id].orEmpty()
                    .sortedBy { it.orderIndex }

                val routineName = latestWithExercises.title.trim()
                val description = "Synced from your workout history (${sessions.size} ${if (sessions.size == 1) "session" else "sessions"})"

                val routineId = if (existing != null) {
                    routineDao.updateRoutine(
                        existing.copy(
                            name = routineName,
                            description = description,
                            createdAt = latestWithExercises.startTimeMillis,
                            isTemplate = false
                        )
                    )
                    routineDao.deleteRoutineExercises(existing.id)
                    existing.id
                } else {
                    routineDao.insertRoutine(
                        RoutineEntity(
                            name = routineName,
                            description = description,
                            createdAt = latestWithExercises.startTimeMillis,
                            isTemplate = false
                        )
                    )
                }

                val routineExercises = wExercises.mapIndexed { idx, we ->
                    val ex = allExercisesById[we.exerciseId]
                    val sets = allSetsByWe[we.id].orEmpty().sortedBy { it.setIndex }
                    val workingSets = sets.filter { it.isCompleted && it.setType != SetType.WARMUP }
                    val evalSets = workingSets.ifEmpty { sets }

                    val targetSets = evalSets.size.coerceIn(1, 20)
                    val perSideReps = evalSets.map { s ->
                        if (ex?.isUnilateral == true && s.leftReps != null && s.rightReps != null) {
                            maxOf(s.leftReps, s.rightReps)
                        } else s.reps
                    }.filter { it > 0 }

                    val repRange = when {
                        perSideReps.isEmpty() -> "8-12"
                        perSideReps.min() == perSideReps.max() -> perSideReps.first().toString()
                        else -> "${perSideReps.min()}-${perSideReps.max()}"
                    }

                    RoutineExerciseEntity(
                        routineId = routineId,
                        exerciseId = we.exerciseId,
                        orderIndex = idx,
                        targetSets = targetSets,
                        targetReps = repRange,
                        restSeconds = ex?.defaultRestSeconds ?: we.restSeconds,
                        notes = we.notes
                    )
                }

                if (routineExercises.isNotEmpty()) {
                    routineDao.insertRoutineExercises(routineExercises)
                    createdOrUpdated++
                    existingByLower[lowerTitle] = RoutineEntity(
                        id = routineId,
                        name = routineName,
                        description = description,
                        createdAt = latestWithExercises.startTimeMillis,
                        isTemplate = false
                    )
                }
            }
            createdOrUpdated
        }
    }

    suspend fun deleteWorkout(workoutId: Long) {
        workoutDao.deleteWorkoutById(workoutId)
    }

    suspend fun saveBodyMeasurement(measurement: BodyMeasurementEntity): Long {
        return bodyMeasurementDao.insert(measurement)
    }

    suspend fun deleteBodyMeasurement(measurement: BodyMeasurementEntity) {
        bodyMeasurementDao.delete(measurement)
    }

    /**
     * Retroactively updates all existing exercises (inferring unilateral/bodyweight/ranks for imported
     * custom exercises that haven't been configured yet) and migrates & recalculates every workout:
     * - Unilateral exercises: > 4 sets => pair consecutive sets as L/R; <= 4 sets => same reps for L & R.
     * - Bodyweight exercises: adds userBodyweightKg * bodyweightFactor to volume & PR calculations.
     * - Chronologically recalculates totalVolumeKg, totalSets, and PR flags across all workouts.
     */
    suspend fun upgradeAndRecalculateAllWorkouts(
        fallbackBodyweightKg: Double,
        overwriteBodyweightFromMeasurements: Boolean = false
    ): Int {
        return db.withTransaction {
            val allMeasurements = bodyMeasurementDao.getAll()
            val hasWeightLogs = allMeasurements.any { it.weightKg != null && it.weightKg > 0.0 }

            // 1. Backfill unilateral/bodyweight/movement/ranks for any imported custom exercises
            val allExercises = exerciseDao.getAll()
            val exerciseById = HashMap<Long, ExerciseEntity>(allExercises.size)
            for (ex in allExercises) {
                val updated = if (ex.muscleRanks.isEmpty()) {
                    val inferredMuscle = ex.muscleGroup
                    val inferredUni = ex.isUnilateral || HevyCsvImporter.inferIsUnilateral(ex.name)
                    val inferredBw = ex.usesBodyweight || HevyCsvImporter.inferUsesBodyweight(ex.name, ex.equipment)
                    val inferredBwFactor = if (inferredBw) {
                        if (ex.bodyweightFactor > 0.0) ex.bodyweightFactor else HevyCsvImporter.inferBodyweightFactor(ex.name)
                    } else 0.0
                    val inferredMove = if (ex.movementType == MovementAnimationType.GENERAL) {
                        HevyCsvImporter.inferMovementType(ex.name, inferredMuscle)
                    } else ex.movementType

                    ex.copy(
                        muscleRanks = listOf(MuscleRank(inferredMuscle, 1, 100)),
                        isUnilateral = inferredUni,
                        usesBodyweight = inferredBw,
                        bodyweightFactor = inferredBwFactor,
                        movementType = inferredMove
                    ).also { exerciseDao.update(it) }
                } else {
                    ex
                }
                exerciseById[updated.id] = updated
            }

            // 2. Load all workouts chronologically (oldest -> newest)
            val workouts = workoutDao.getAllWorkouts().sortedBy { it.startTimeMillis }
            val allWorkoutExercises = workoutDao.getAllWorkoutExercises().groupBy { it.workoutId }
            val allSetsByWe = workoutDao.getAllWorkoutSets().groupBy { it.workoutExerciseId }

            val bestLoadByEx = HashMap<Long, Double>()
            val bestE1RmByEx = HashMap<Long, Double>()
            val bestSetVolByEx = HashMap<Long, Double>()
            val bestSessionVolByEx = HashMap<Long, Double>()
            val hasHistoryByEx = HashSet<Long>()

            for (workout in workouts) {
                val workoutBwKg = if (overwriteBodyweightFromMeasurements && hasWeightLogs) {
                    HevyMeasurementsImporter.resolveBodyweightForTimestamp(
                        workout.startTimeMillis,
                        allMeasurements,
                        fallbackBodyweightKg
                    )
                } else {
                    workout.bodyweightKg ?: HevyMeasurementsImporter.resolveBodyweightForTimestamp(
                        workout.startTimeMillis,
                        allMeasurements,
                        fallbackBodyweightKg
                    )
                }

                val wExercises = allWorkoutExercises[workout.id].orEmpty().sortedBy { it.orderIndex }
                var totalVolumeKg = 0.0
                var totalCompletedSets = 0
                var totalPrs = 0

                for (we in wExercises) {
                    val ex = exerciseById[we.exerciseId] ?: continue
                    val origSets = allSetsByWe[we.id].orEmpty().sortedBy { it.setIndex }
                    if (origSets.isEmpty()) continue

                    // Apply unilateral L/R rule (>4 sets => pair consecutive arms; <=4 => both arms equal)
                    // or clear L/R reps cleanly if unilateral mode was turned off.
                    val migratedSets = if (ex.isUnilateral) {
                        HevyCsvImporter.normalizeUnilateralSets(origSets)
                    } else {
                        origSets.map { s ->
                            if (s.leftReps != null || s.rightReps != null) {
                                val singleReps = maxOf(s.leftReps ?: 0, s.rightReps ?: 0).takeIf { it > 0 } ?: s.reps
                                s.copy(reps = singleReps, leftReps = null, rightReps = null)
                            } else s
                        }
                    }

                    val hadHistory = hasHistoryByEx.contains(ex.id)
                    var bestLoad = bestLoadByEx[ex.id] ?: 0.0
                    var bestE1Rm = bestE1RmByEx[ex.id] ?: 0.0
                    var bestSetVol = bestSetVolByEx[ex.id] ?: 0.0
                    val prevBestSessionVol = bestSessionVolByEx[ex.id] ?: 0.0
                    var currentSessionVol = 0.0
                    val bwAddition = if (ex.usesBodyweight) workoutBwKg * ex.bodyweightFactor else 0.0

                    val finalSets = migratedSets.mapIndexed { idx, set ->
                        val effectiveLoad = set.weightKg + bwAddition
                        val totalReps = if (ex.isUnilateral && set.leftReps != null && set.rightReps != null) {
                            set.leftReps + set.rightReps
                        } else set.reps
                        val perSideReps = if (ex.isUnilateral && set.leftReps != null && set.rightReps != null) {
                            maxOf(set.leftReps, set.rightReps)
                        } else set.reps

                        var isPr = false
                        if (set.isCompleted) {
                            val setVol = effectiveLoad * totalReps
                            if (set.setType != SetType.WARMUP) {
                                totalVolumeKg += setVol
                                currentSessionVol += setVol
                            }
                            totalCompletedSets++

                            val e1rm = Formatters.estimateOneRepMax(effectiveLoad, perSideReps)
                            if (hadHistory && set.setType != SetType.WARMUP && effectiveLoad > 0.0 && perSideReps > 0) {
                                if (effectiveLoad > bestLoad + 1e-4) {
                                    bestLoad = effectiveLoad
                                    totalPrs++
                                    isPr = true
                                }
                                if (e1rm > bestE1Rm + 1e-4) {
                                    bestE1Rm = e1rm
                                    totalPrs++
                                    isPr = true
                                }
                                if (setVol > bestSetVol + 1e-4) {
                                    bestSetVol = setVol
                                    totalPrs++
                                    isPr = true
                                }
                            } else if (set.setType != SetType.WARMUP) {
                                if (effectiveLoad > bestLoad) bestLoad = effectiveLoad
                                if (e1rm > bestE1Rm) bestE1Rm = e1rm
                                if (setVol > bestSetVol) bestSetVol = setVol
                            }
                        }

                        set.copy(
                            id = 0,
                            workoutExerciseId = we.id,
                            setIndex = idx + 1,
                            reps = totalReps,
                            isPr = isPr
                        )
                    }

                    if (currentSessionVol > prevBestSessionVol + 1e-4) {
                        bestSessionVolByEx[ex.id] = currentSessionVol
                        if (hadHistory) totalPrs++
                    }

                    if (finalSets.any { it.isCompleted }) {
                        hasHistoryByEx.add(ex.id)
                        bestLoadByEx[ex.id] = bestLoad
                        bestE1RmByEx[ex.id] = bestE1Rm
                        bestSetVolByEx[ex.id] = bestSetVol
                    }

                    workoutDao.deleteSetsForWorkoutExercise(we.id)
                    workoutDao.insertWorkoutSets(finalSets)
                }

                workoutDao.updateWorkout(
                    workout.copy(
                        bodyweightKg = workoutBwKg,
                        totalVolumeKg = totalVolumeKg,
                        totalSets = totalCompletedSets,
                        prCount = totalPrs
                    )
                )
            }
            workouts.size
        }
    }

    /**
     * Restores workout set weights that were previously rounded to 1 decimal place
     * (`.3` -> `.25` and `.8` -> `.75`) and recalculates all workout volumes and PRs.
     */
    suspend fun fixRoundedQuarterWeightsInHistory(
        unit: WeightUnit,
        fallbackBodyweightKg: Double
    ): Pair<Int, Int> {
        return db.withTransaction {
            val allSets = workoutDao.getAllWorkoutSets()
            val workoutIdByWeId = workoutDao.getAllWorkoutExercises().associate { it.id to it.workoutId }
            val updatedSets = mutableListOf<WorkoutSetEntity>()
            val affectedWorkoutIds = HashSet<Long>()

            for (set in allSets) {
                if (set.weightKg <= 0.0) continue
                val displayWeight = Formatters.kgToDisplay(set.weightKg, unit)
                val fixedDisplay = Formatters.fixRoundedQuarterWeight(displayWeight)
                if (fixedDisplay != displayWeight) {
                    val fixedKg = Formatters.displayToKg(fixedDisplay, unit)
                    updatedSets.add(set.copy(weightKg = fixedKg))
                    workoutIdByWeId[set.workoutExerciseId]?.let { affectedWorkoutIds.add(it) }
                }
            }

            if (updatedSets.isNotEmpty()) {
                workoutDao.insertWorkoutSets(updatedSets)
                upgradeAndRecalculateAllWorkouts(fallbackBodyweightKg)
            }

            updatedSets.size to affectedWorkoutIds.size
        }
    }
}
