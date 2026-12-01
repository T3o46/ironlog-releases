package com.ironlog.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ironlog.app.IronLogApplication
import com.ironlog.app.data.backup.BackupImportSummary
import com.ironlog.app.data.backup.ExerciseBackupFileInfo
import com.ironlog.app.data.backup.HevyImportSummary
import com.ironlog.app.data.backup.MeasurementsImportSummary
import com.ironlog.app.data.local.ActiveExerciseSnapshot
import com.ironlog.app.data.local.ActiveSetSnapshot
import com.ironlog.app.data.local.ActiveWorkoutSnapshot
import com.ironlog.app.data.local.entity.BodyMeasurementEntity
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.local.entity.RoutineWithExercises
import com.ironlog.app.data.local.entity.WorkoutEntity
import com.ironlog.app.data.local.entity.WorkoutExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutExerciseWithSets
import com.ironlog.app.data.local.entity.WorkoutSetEntity
import com.ironlog.app.data.local.entity.WorkoutWithDetails
import com.ironlog.app.domain.AnalyticsEngine
import com.ironlog.app.data.model.AppThemeMode
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MovementAnimationType
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.RoutinePlannedSet
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.data.preferences.UserPreferences
import com.ironlog.app.data.repository.RoutineExerciseDraft
import com.ironlog.app.data.repository.SavedWorkoutSummary
import com.ironlog.app.data.repository.WorkoutExerciseDraft
import com.ironlog.app.data.repository.WorkoutSetDraft
import com.ironlog.app.service.RestTimerBus
import com.ironlog.app.service.RestTimerService
import com.ironlog.app.util.AppUpdater
import com.ironlog.app.util.ExerciseCloudSync
import com.ironlog.app.util.Formatters
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class ActiveSetUi(
    val localId: String = UUID.randomUUID().toString(),
    val setType: SetType = SetType.NORMAL,
    val weightText: String = "",
    val repsText: String = "",
    val leftRepsText: String = "",
    val rightRepsText: String = "",
    val rpeText: String = "",
    val isCompleted: Boolean = false,
    val clusterTargetMiniSets: Int = 4,
    val clusterRepsPerMini: Int = 1,
    val clusterIntraRestSeconds: Int = 30,
    val clusterCompletedReps: List<Int> = emptyList()
)

data class ActiveExerciseUi(
    val localId: String = UUID.randomUUID().toString(),
    val exercise: ExerciseEntity,
    val restSeconds: Int = 90,
    val notes: String = "",
    val backupExerciseIds: List<Long> = emptyList(),
    val previousSets: List<WorkoutSetEntity> = emptyList(),
    val sets: List<ActiveSetUi> = emptyList()
)

data class RestTimerUiState(
    val isRunning: Boolean = false,
    val remainingSeconds: Int = 0,
    val totalSeconds: Int = 90,
    val endTimeMillis: Long = 0L,
    val label: String = ""
)

sealed class PendingWorkoutStart {
    data object Empty : PendingWorkoutStart()
    data class FromRoutine(val routineId: Long) : PendingWorkoutStart()
    data class FromHistory(val workoutId: Long) : PendingWorkoutStart()
}

data class ActiveWorkoutUiState(
    val isActive: Boolean = false,
    val isMinimized: Boolean = false,
    val title: String = "Workout",
    val gymName: String = "",
    val bodyweightKg: Double = 75.0,
    val routineId: Long? = null,
    val startTimeMillis: Long = 0L,
    val elapsedMillis: Long = 0L,
    val notes: String = "",
    val exercises: List<ActiveExerciseUi> = emptyList(),
    val restTimer: RestTimerUiState = RestTimerUiState()
) {
    fun completedSetCount(): Int = exercises.sumOf { ex -> ex.sets.count { it.isCompleted } }

    fun liveVolumeDisplay(unit: WeightUnit, userBodyweightKg: Double): Double {
        return exercises.sumOf { ex ->
            val bwDisplay = if (ex.exercise.usesBodyweight) {
                Formatters.kgToDisplay(userBodyweightKg * ex.exercise.bodyweightFactor, unit)
            } else 0.0

            ex.sets.filter { it.isCompleted && it.setType != SetType.WARMUP }.sumOf { s ->
                val addedWeight = s.weightText.toDoubleOrNull() ?: 0.0
                val effectiveLoad = addedWeight + bwDisplay
                val totalReps = if (ex.exercise.isUnilateral) {
                    (s.leftRepsText.toIntOrNull() ?: 0) + (s.rightRepsText.toIntOrNull() ?: 0)
                } else {
                    s.repsText.toIntOrNull() ?: 0
                }
                effectiveLoad * totalReps
            }
        }
    }

    fun toLiveWorkoutWithDetails(unit: WeightUnit, fallbackBodyweightKg: Double): WorkoutWithDetails? {
        if (!isActive) return null
        val effectiveBw = bodyweightKg.takeIf { it > 0.0 } ?: fallbackBodyweightKg
        val liveTimestamp = startTimeMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
        val liveExercises = exercises.mapIndexedNotNull { exIdx, ex ->
            val weId = -(exIdx + 1L)
            val completedSets = ex.sets.filter { it.isCompleted }.mapIndexedNotNull { sIdx, s ->
                val weightDisplay = s.weightText.toDoubleOrNull() ?: 0.0
                val weightKg = Formatters.displayToKg(weightDisplay, unit).coerceAtLeast(0.0)
                val rpeVal = s.rpeText.toFloatOrNull()?.coerceIn(1f, 10f)
                val clusterRepsStr = if (s.setType == SetType.CLUSTER) {
                    Formatters.formatClusterRepsString(s.clusterCompletedReps)
                } else null
                val clusterRest = if (s.setType == SetType.CLUSTER) s.clusterIntraRestSeconds else null
                if (ex.exercise.isUnilateral) {
                    val l = s.leftRepsText.toIntOrNull() ?: 0
                    val r = s.rightRepsText.toIntOrNull() ?: 0
                    if (l <= 0 && r <= 0) return@mapIndexedNotNull null
                    WorkoutSetEntity(
                        id = -(exIdx * 100L + sIdx + 1L),
                        workoutExerciseId = weId,
                        setIndex = sIdx + 1,
                        setType = s.setType,
                        weightKg = weightKg,
                        reps = l + r,
                        leftReps = l,
                        rightReps = r,
                        rpe = rpeVal,
                        isCompleted = true,
                        isPr = false,
                        clusterReps = clusterRepsStr,
                        clusterRestSeconds = clusterRest
                    )
                } else {
                    val reps = s.repsText.toIntOrNull() ?: 0
                    if (reps <= 0) return@mapIndexedNotNull null
                    WorkoutSetEntity(
                        id = -(exIdx * 100L + sIdx + 1L),
                        workoutExerciseId = weId,
                        setIndex = sIdx + 1,
                        setType = s.setType,
                        weightKg = weightKg,
                        reps = reps,
                        rpe = rpeVal,
                        isCompleted = true,
                        isPr = false,
                        clusterReps = clusterRepsStr,
                        clusterRestSeconds = clusterRest
                    )
                }
            }
            if (completedSets.isEmpty()) return@mapIndexedNotNull null
            WorkoutExerciseWithSets(
                workoutExercise = WorkoutExerciseEntity(
                    id = weId,
                    workoutId = AnalyticsEngine.LIVE_WORKOUT_ID,
                    exerciseId = ex.exercise.id,
                    orderIndex = exIdx,
                    restSeconds = ex.restSeconds,
                    notes = ex.notes
                ),
                exercise = ex.exercise,
                sets = completedSets
            )
        }
        if (liveExercises.isEmpty()) return null
        return WorkoutWithDetails(
            workout = WorkoutEntity(
                id = AnalyticsEngine.LIVE_WORKOUT_ID,
                title = title.ifBlank { "Current Workout" },
                routineId = routineId,
                startTimeMillis = liveTimestamp,
                endTimeMillis = liveTimestamp,
                notes = notes,
                gymName = gymName.trim(),
                bodyweightKg = effectiveBw
            ),
            exercises = liveExercises
        )
    }
}

internal fun hasRoutineChanged(
    activeRoutine: RoutineWithExercises?,
    activeExercises: List<ActiveExerciseUi>
): Boolean {
    if (activeRoutine == null || activeRoutine.routine.isTemplate) return false
    val orig = activeRoutine.exercises.sortedBy { it.routineExercise.orderIndex }
    if (orig.size != activeExercises.size) return true

    return orig.zip(activeExercises).any { (rEx, aEx) ->
        val re = rEx.routineExercise
        if (re.exerciseId != aEx.exercise.id ||
            re.restSeconds != aEx.restSeconds ||
            re.notes.trim() != aEx.notes.trim()
        ) {
            return@any true
        }
        val planned = re.plannedSets
        if (planned.isNotEmpty()) {
            if (planned.size != aEx.sets.size) return@any true
            planned.zip(aEx.sets).any { (p, a) ->
                p.setType != a.setType || (
                    p.setType == SetType.CLUSTER && (
                        (p.clusterMiniSets ?: 4) != a.clusterTargetMiniSets ||
                            (p.clusterRepsPerMini ?: 1) != a.clusterRepsPerMini ||
                            (p.clusterIntraRestSeconds ?: 30) != a.clusterIntraRestSeconds
                        )
                    )
            }
        } else {
            val workingSets = aEx.sets.count { it.setType != SetType.WARMUP }.coerceAtLeast(1)
            re.targetSets != workingSets || aEx.sets.any { it.setType != SetType.NORMAL }
        }
    }
}

class IronLogViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as IronLogApplication
    private val repository = app.repository
    private val prefsRepo = app.preferencesRepository
    private val backupManager = app.backupManager
    private val exerciseBackupManager = app.exerciseBackupManager
    private val hevyImporter = app.hevyImporter
    private val measurementsImporter = app.measurementsImporter
    private val draftPersistence = app.activeWorkoutPersistence

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UserPreferences()
    )

    val exercises: StateFlow<List<ExerciseEntity>> = repository.exercisesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val routines: StateFlow<List<RoutineWithExercises>> = repository.routinesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val workouts: StateFlow<List<WorkoutWithDetails>> = repository.workoutsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val bodyMeasurements: StateFlow<List<BodyMeasurementEntity>> = repository.bodyMeasurementsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    private val _activeWorkout = MutableStateFlow(ActiveWorkoutUiState())
    val activeWorkout: StateFlow<ActiveWorkoutUiState> = _activeWorkout.asStateFlow()

    private val _savedSummary = MutableStateFlow<SavedWorkoutSummary?>(null)
    val savedSummary: StateFlow<SavedWorkoutSummary?> = _savedSummary.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _pendingWorkoutStart = MutableStateFlow<PendingWorkoutStart?>(null)
    val pendingWorkoutStart: StateFlow<PendingWorkoutStart?> = _pendingWorkoutStart.asStateFlow()

    private val _exerciseBackups = MutableStateFlow<List<ExerciseBackupFileInfo>>(emptyList())
    val exerciseBackups: StateFlow<List<ExerciseBackupFileInfo>> = _exerciseBackups.asStateFlow()

    private val _isCloudSyncing = MutableStateFlow(false)
    val isCloudSyncing: StateFlow<Boolean> = _isCloudSyncing.asStateFlow()

    private var clockJob: Job? = null
    private var saveDraftJob: Job? = null

    init {
        // Keep in-app rest timer synced in real time with RestTimerService (including lock-screen notification buttons!)
        viewModelScope.launch {
            RestTimerBus.state.collect { snap ->
                _activeWorkout.update { current ->
                    if (!current.isActive) current
                    else current.copy(
                        restTimer = RestTimerUiState(
                            isRunning = snap.isRunning,
                            remainingSeconds = snap.remainingSeconds,
                            totalSeconds = snap.totalSeconds,
                            endTimeMillis = snap.endTimeMillis,
                            label = snap.label
                        )
                    )
                }
            }
        }

        viewModelScope.launch {
            repository.ensureSeeded()
            val prefs = prefsRepo.preferencesFlow.first()

            if (!prefs.hasMigratedUnilateralAndBw) {
                val measurements = repository.bodyMeasurementsFlow.first()
                val bwKg = measurements.firstOrNull { it.weightKg != null }?.weightKg ?: prefs.userBodyweightKg
                val updatedCount = repository.upgradeAndRecalculateAllWorkouts(bwKg)
                prefsRepo.setMigratedUnilateralAndBw(true)
                if (updatedCount > 0) {
                    _statusMessage.value = "Updated $updatedCount imported workouts with L/R sets & bodyweight volume!"
                }
            }
            if (!prefs.hasMigratedGymNames || !prefs.hasStrippedGymTitles) {
                val (taggedCount, discoveredGyms) = repository.autoTagGymsFromTitles(
                    knownGyms = prefs.savedGyms,
                    overwriteExisting = false
                )
                if (discoveredGyms.isNotEmpty()) {
                    prefsRepo.addSavedGyms(discoveredGyms)
                }
                prefsRepo.setMigratedGymNames(true)
                prefsRepo.setStrippedGymTitles(true)
                if (taggedCount > 0) {
                    _statusMessage.value = "Cleaned $taggedCount workout titles across ${discoveredGyms.size} gyms!"
                }
            }
            if (!prefs.hasGeneratedRoutinesFromHistory) {
                val routineCount = repository.generateRoutinesFromWorkoutHistory()
                prefsRepo.setGeneratedRoutinesFromHistory(true)
                if (routineCount > 0) {
                    _statusMessage.value = "Added $routineCount routines from your Hevy workout history!"
                }
            }
            if (!prefs.hasFixedQuarterWeights) {
                val measurements = repository.bodyMeasurementsFlow.first()
                val bwKg = measurements.firstOrNull { it.weightKg != null }?.weightKg ?: prefs.userBodyweightKg
                val (fixedSets, affectedWorkouts) = repository.fixRoundedQuarterWeightsInHistory(
                    unit = prefs.weightUnit,
                    fallbackBodyweightKg = bwKg
                )
                prefsRepo.setFixedQuarterWeights(true)
                if (fixedSets > 0) {
                    _statusMessage.value = "Fixed $fixedSets history sets (.3 → .25, .8 → .75) across $affectedWorkouts workouts!"
                }
            }

            // Restore any in-progress workout if the app was closed or killed!
            restoreActiveWorkoutDraft(prefs)
            refreshExerciseBackups()
            if (!prefs.isAdminMode && !prefs.hasSyncedCloudExercises) {
                syncExercisesFromCloud(silentIfNoNetwork = true)
            }
        }
    }

    private suspend fun restoreActiveWorkoutDraft(prefs: UserPreferences) {
        val draft = draftPersistence.load() ?: return
        if (draft.startTimeMillis <= 0L) return

        val restoredExercises = draft.exercises.mapNotNull { exSnap ->
            val entity = repository.getExerciseById(exSnap.exerciseId) ?: return@mapNotNull null
            val prevSets = repository.getLastSessionSets(entity.id, draft.gymName)
            val mergedBackups = (exSnap.backupExerciseIds + entity.backupExerciseIds)
                .filter { it != entity.id }
                .distinct()
            ActiveExerciseUi(
                localId = exSnap.localId,
                exercise = entity,
                restSeconds = exSnap.restSeconds,
                notes = exSnap.notes,
                backupExerciseIds = mergedBackups,
                previousSets = prevSets,
                sets = exSnap.sets.map { s ->
                    ActiveSetUi(
                        localId = s.localId,
                        setType = s.setType,
                        weightText = s.weightText,
                        repsText = s.repsText,
                        leftRepsText = s.leftRepsText,
                        rightRepsText = s.rightRepsText,
                        rpeText = s.rpeText,
                        isCompleted = s.isCompleted,
                        clusterTargetMiniSets = (s.clusterTargetMiniSets ?: 4).coerceIn(2, 10),
                        clusterRepsPerMini = (s.clusterRepsPerMini ?: 1).coerceIn(1, 20),
                        clusterIntraRestSeconds = (s.clusterIntraRestSeconds ?: 30).coerceIn(5, 180),
                        clusterCompletedReps = s.clusterCompletedReps.orEmpty()
                    )
                }.ifEmpty { listOf(ActiveSetUi()) }
            )
        }

        val now = System.currentTimeMillis()
        val liveRest = RestTimerBus.state.value
        val resumedRest = if (liveRest.isRunning) {
            RestTimerUiState(
                isRunning = true,
                remainingSeconds = liveRest.remainingSeconds,
                totalSeconds = liveRest.totalSeconds,
                endTimeMillis = liveRest.endTimeMillis,
                label = liveRest.label
            )
        } else if (draft.restEndMillis > now) {
            val remSec = ((draft.restEndMillis - now + 999L) / 1000L).toInt().coerceAtLeast(1)
            RestTimerService.start(
                context = getApplication(),
                durationSeconds = draft.restTotalSeconds,
                label = draft.restLabel,
                soundEnabled = prefs.restTimerSound,
                vibrationEnabled = prefs.restTimerVibration,
                explicitEndTimeMillis = draft.restEndMillis
            )
            RestTimerUiState(
                isRunning = true,
                remainingSeconds = remSec,
                totalSeconds = draft.restTotalSeconds,
                endTimeMillis = draft.restEndMillis,
                label = draft.restLabel
            )
        } else {
            RestTimerUiState()
        }

        _activeWorkout.value = ActiveWorkoutUiState(
            isActive = true,
            isMinimized = draft.isMinimized,
            title = draft.title,
            gymName = draft.gymName,
            bodyweightKg = draft.bodyweightKg ?: currentUserBodyweightKg(),
            routineId = draft.routineId,
            startTimeMillis = draft.startTimeMillis,
            elapsedMillis = (now - draft.startTimeMillis).coerceAtLeast(0L),
            notes = draft.notes,
            exercises = restoredExercises,
            restTimer = resumedRest
        )
        startWorkoutClock()
    }

    private fun schedulePersistDraft() {
        val state = _activeWorkout.value
        if (!state.isActive) return
        saveDraftJob?.cancel()
        saveDraftJob = viewModelScope.launch {
            delay(180L)
            persistDraftNow()
        }
    }

    private suspend fun persistDraftNow() {
        val state = _activeWorkout.value
        if (!state.isActive) return
        val snapshot = ActiveWorkoutSnapshot(
            isMinimized = state.isMinimized,
            title = state.title,
            gymName = state.gymName,
            bodyweightKg = state.bodyweightKg,
            routineId = state.routineId,
            startTimeMillis = state.startTimeMillis,
            notes = state.notes,
            exercises = state.exercises.map { ex ->
                ActiveExerciseSnapshot(
                    localId = ex.localId,
                    exerciseId = ex.exercise.id,
                    restSeconds = ex.restSeconds,
                    notes = ex.notes,
                    backupExerciseIds = ex.backupExerciseIds,
                    sets = ex.sets.map { s ->
                        ActiveSetSnapshot(
                            localId = s.localId,
                            setType = s.setType,
                            weightText = s.weightText,
                            repsText = s.repsText,
                            leftRepsText = s.leftRepsText,
                            rightRepsText = s.rightRepsText,
                            rpeText = s.rpeText,
                            isCompleted = s.isCompleted,
                            clusterTargetMiniSets = s.clusterTargetMiniSets,
                            clusterRepsPerMini = s.clusterRepsPerMini,
                            clusterIntraRestSeconds = s.clusterIntraRestSeconds,
                            clusterCompletedReps = s.clusterCompletedReps
                        )
                    }
                )
            },
            restEndMillis = if (state.restTimer.isRunning) state.restTimer.endTimeMillis else 0L,
            restTotalSeconds = state.restTimer.totalSeconds,
            restLabel = state.restTimer.label
        )
        draftPersistence.save(snapshot)
    }

    fun requestStartEmptyWorkout() {
        _pendingWorkoutStart.value = PendingWorkoutStart.Empty
    }

    fun requestStartRoutine(routineId: Long) {
        _pendingWorkoutStart.value = PendingWorkoutStart.FromRoutine(routineId)
    }

    fun requestStartFromHistory(workoutId: Long) {
        _pendingWorkoutStart.value = PendingWorkoutStart.FromHistory(workoutId)
    }

    fun cancelPendingWorkoutStart() {
        _pendingWorkoutStart.value = null
    }

    fun confirmStartWorkoutWithGym(gymName: String) {
        val pending = _pendingWorkoutStart.value ?: return
        _pendingWorkoutStart.value = null
        val cleanGym = gymName.trim()
        if (cleanGym.isNotEmpty()) {
            viewModelScope.launch { prefsRepo.addSavedGym(cleanGym) }
        }
        when (pending) {
            PendingWorkoutStart.Empty -> startEmptyWorkout(cleanGym)
            is PendingWorkoutStart.FromRoutine -> startWorkoutFromRoutine(pending.routineId, cleanGym)
            is PendingWorkoutStart.FromHistory -> startWorkoutFromHistory(pending.workoutId, cleanGym)
        }
    }

    fun addSavedGym(gymName: String) {
        val clean = gymName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            prefsRepo.addSavedGym(clean)
            _statusMessage.value = "Added gym \"$clean\""
        }
    }

    fun removeSavedGym(gymName: String) {
        viewModelScope.launch {
            prefsRepo.removeSavedGym(gymName)
            _statusMessage.value = "Removed gym \"$gymName\""
        }
    }

    fun rescanGymsFromTitles() {
        viewModelScope.launch {
            val known = preferences.value.savedGyms
            val (updated, discovered) = repository.autoTagGymsFromTitles(
                knownGyms = known,
                overwriteExisting = true
            )
            if (discovered.isNotEmpty()) {
                prefsRepo.addSavedGyms(discovered)
            }
            _statusMessage.value = "Detected ${discovered.size} gyms and updated $updated workouts"
        }
    }

    fun syncRoutinesFromHistory() {
        viewModelScope.launch {
            val count = repository.generateRoutinesFromWorkoutHistory()
            _statusMessage.value = if (count > 0) {
                "Added $count routines from your workout history!"
            } else {
                "All routines from your workout history are already synced."
            }
        }
    }

    fun recalculateAllWorkouts() {
        viewModelScope.launch {
            val count = repository.upgradeAndRecalculateAllWorkouts(currentUserBodyweightKg())
            _statusMessage.value = "Recalculated $count workouts with current L/R & bodyweight settings"
        }
    }

    fun fixRoundedQuarterWeights() {
        viewModelScope.launch {
            val unit = preferences.value.weightUnit
            val (fixedSets, affectedWorkouts) = repository.fixRoundedQuarterWeightsInHistory(
                unit = unit,
                fallbackBodyweightKg = currentUserBodyweightKg()
            )
            prefsRepo.setFixedQuarterWeights(true)
            _statusMessage.value = if (fixedSets > 0) {
                "Fixed $fixedSets history sets (.3 → .25, .8 → .75) across $affectedWorkouts workouts!"
            } else {
                "No .3 or .8 weights found in workout history."
            }
        }
    }

    fun refreshExerciseBackups() {
        viewModelScope.launch {
            _exerciseBackups.value = exerciseBackupManager.listSnapshots()
        }
    }

    fun backupExercisesSnapshot() {
        viewModelScope.launch {
            val saved = exerciseBackupManager.saveCurrentExercisesSnapshot()
            _exerciseBackups.value = exerciseBackupManager.listSnapshots()
            _statusMessage.value = "Saved \"${saved.displayName}\" (${saved.exerciseCount} exercises)"
        }
    }

    suspend fun readExerciseBackupJson(fileName: String): String =
        exerciseBackupManager.readSnapshotJson(fileName)

    fun restoreExerciseBackupSnapshot(fileName: String) {
        viewModelScope.launch {
            val result = runCatching {
                val json = exerciseBackupManager.readSnapshotJson(fileName)
                exerciseBackupManager.restoreExercisesFromJson(json).getOrThrow()
            }
            result.onSuccess { summary ->
                repository.upgradeAndRecalculateAllWorkouts(currentUserBodyweightKg())
                _statusMessage.value = "Restored ${summary.updatedCount} exercises (+${summary.insertedCount} new) from $fileName"
            }.onFailure { err ->
                _statusMessage.value = "Restore failed: ${err.message}"
            }
        }
    }

    suspend fun importExercisesBackupJson(json: String) {
        exerciseBackupManager.restoreExercisesFromJson(json)
            .onSuccess { summary ->
                repository.upgradeAndRecalculateAllWorkouts(currentUserBodyweightKg())
                _exerciseBackups.value = exerciseBackupManager.listSnapshots()
                _statusMessage.value = "Imported ${summary.updatedCount} exercises (+${summary.insertedCount} new)"
            }
            .onFailure { err ->
                _statusMessage.value = "Exercise import failed: ${err.message}"
            }
    }

    fun setGithubAdminToken(token: String) {
        viewModelScope.launch {
            prefsRepo.setGithubAdminToken(token)
            _statusMessage.value = if (token.isBlank()) {
                "GitHub admin token cleared"
            } else {
                "GitHub admin token saved"
            }
        }
    }

    fun publishExercisesToCloud() {
        if (_isCloudSyncing.value) return
        val prefs = preferences.value
        val token = prefs.githubAdminToken.trim()
        if (token.isEmpty()) {
            _statusMessage.value = "Set your GitHub Admin Token first"
            return
        }
        val repoSlug = prefs.updateRepoSlug.ifBlank { AppUpdater.DEFAULT_REPO_SLUG }

        viewModelScope.launch {
            _isCloudSyncing.value = true
            try {
                val saved = exerciseBackupManager.saveCurrentExercisesSnapshot()
                val json = exerciseBackupManager.readSnapshotJson(saved.fileName)
                val result = ExerciseCloudSync.publishExercisesToGitHub(
                    repoSlug = repoSlug,
                    token = token,
                    json = json,
                    exerciseCount = saved.exerciseCount
                )
                _exerciseBackups.value = exerciseBackupManager.listSnapshots()
                result.onSuccess { pub ->
                    _statusMessage.value = "Published ${pub.datedFileName} & latest.json (${pub.exerciseCount} exercises)!"
                }.onFailure { err ->
                    _statusMessage.value = "Publish failed: ${err.message}"
                }
            } finally {
                _isCloudSyncing.value = false
            }
        }
    }

    fun syncExercisesFromCloud(silentIfNoNetwork: Boolean = false) {
        if (_isCloudSyncing.value) return
        val repoSlug = preferences.value.updateRepoSlug.ifBlank { AppUpdater.DEFAULT_REPO_SLUG }

        viewModelScope.launch {
            _isCloudSyncing.value = true
            try {
                val fetchResult = ExerciseCloudSync.fetchLatestExercisesJson(repoSlug)
                if (fetchResult.isFailure) {
                    if (!silentIfNoNetwork) {
                        _statusMessage.value = "Sync failed: ${fetchResult.exceptionOrNull()?.message}"
                    }
                    return@launch
                }
                val json = fetchResult.getOrThrow()
                exerciseBackupManager.restoreExercisesFromJson(json)
                    .onSuccess { summary ->
                        repository.upgradeAndRecalculateAllWorkouts(currentUserBodyweightKg())
                        prefsRepo.setSyncedCloudExercises(true)
                        _exerciseBackups.value = exerciseBackupManager.listSnapshots()
                        _statusMessage.value = "Synced ${summary.updatedCount} exercises (+${summary.insertedCount} new) from cloud!"
                    }
                    .onFailure { err ->
                        if (!silentIfNoNetwork) {
                            _statusMessage.value = "Sync failed: ${err.message}"
                        }
                    }
            } finally {
                _isCloudSyncing.value = false
            }
        }
    }

    fun currentUserBodyweightKg(): Double {
        return bodyMeasurements.value.firstOrNull { it.weightKg != null }?.weightKg
            ?: preferences.value.userBodyweightKg
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun dismissSavedSummary() {
        _savedSummary.value = null
    }

    fun logActivityDay(
        title: String,
        description: String,
        dateMillis: Long = System.currentTimeMillis()
    ) {
        val cleanTitle = title.trim().ifBlank { "Activity" }
        viewModelScope.launch {
            repository.saveActivityLog(
                title = cleanTitle,
                description = description,
                dateMillis = dateMillis
            )
            _statusMessage.value = "Logged \"$cleanTitle\"!"
        }
    }

    // ==================== LIVE WORKOUT LOGGER ====================

    fun startEmptyWorkout(gymName: String = "") {
        val now = System.currentTimeMillis()
        _activeWorkout.value = ActiveWorkoutUiState(
            isActive = true,
            isMinimized = false,
            title = defaultWorkoutTitle(),
            gymName = gymName.trim(),
            bodyweightKg = currentUserBodyweightKg(),
            routineId = null,
            startTimeMillis = now,
            elapsedMillis = 0L,
            notes = "",
            exercises = emptyList(),
            restTimer = RestTimerUiState()
        )
        startWorkoutClock()
        viewModelScope.launch { persistDraftNow() }
    }

    fun startWorkoutFromRoutine(routineId: Long, gymName: String = "") {
        viewModelScope.launch {
            val routineWithEx = repository.getRoutineWithExercises(routineId) ?: return@launch
            val unit = preferences.value.weightUnit
            val sorted = routineWithEx.exercises.sortedBy { it.routineExercise.orderIndex }

            val activeExercises = sorted.map { item ->
                val prevSets = repository.getLastSessionSets(item.exercise.id, gymName)
                val planned = item.routineExercise.plannedSets
                val sets = if (planned.isNotEmpty()) {
                    buildActiveSetsFromPlanned(planned, prevSets, item.exercise, unit)
                } else {
                    val targetCount = item.routineExercise.targetSets.coerceAtLeast(1)
                    (0 until targetCount).map { idx ->
                        val prev = prevSets.getOrNull(idx)
                        setFromPrevious(prev, item.exercise, unit)
                    }
                }
                val mergedBackups = (item.routineExercise.backupExerciseIds + item.exercise.backupExerciseIds)
                    .filter { it != item.exercise.id }
                    .distinct()
                ActiveExerciseUi(
                    exercise = item.exercise,
                    restSeconds = item.routineExercise.restSeconds,
                    notes = item.routineExercise.notes,
                    backupExerciseIds = mergedBackups,
                    previousSets = prevSets,
                    sets = sets
                )
            }

            _activeWorkout.value = ActiveWorkoutUiState(
                isActive = true,
                isMinimized = false,
                title = routineWithEx.routine.name,
                gymName = gymName.trim(),
                bodyweightKg = currentUserBodyweightKg(),
                routineId = routineWithEx.routine.id,
                startTimeMillis = System.currentTimeMillis(),
                elapsedMillis = 0L,
                notes = "",
                exercises = activeExercises,
                restTimer = RestTimerUiState()
            )
            startWorkoutClock()
            persistDraftNow()
        }
    }

    fun startWorkoutFromHistory(workoutId: Long, gymName: String = "") {
        viewModelScope.launch {
            val detail = workouts.value.firstOrNull { it.workout.id == workoutId } ?: return@launch
            val unit = preferences.value.weightUnit
            val effectiveGym = gymName.trim().ifBlank { detail.workout.gymName }
            val sorted = detail.exercises.sortedBy { it.workoutExercise.orderIndex }

            val activeExercises = sorted.map { item ->
                val prevSets = repository.getLastSessionSets(item.exercise.id, effectiveGym)
                val sets = item.sets.sortedBy { it.setIndex }.map { s ->
                    setFromPrevious(s, item.exercise, unit).copy(setType = s.setType)
                }.ifEmpty { listOf(ActiveSetUi()) }

                ActiveExerciseUi(
                    exercise = item.exercise,
                    restSeconds = item.workoutExercise.restSeconds,
                    notes = item.workoutExercise.notes,
                    backupExerciseIds = item.exercise.backupExerciseIds.filter { it != item.exercise.id },
                    previousSets = prevSets,
                    sets = sets
                )
            }

            _activeWorkout.value = ActiveWorkoutUiState(
                isActive = true,
                isMinimized = false,
                title = detail.workout.title,
                gymName = effectiveGym,
                bodyweightKg = currentUserBodyweightKg(),
                routineId = detail.workout.routineId,
                startTimeMillis = System.currentTimeMillis(),
                elapsedMillis = 0L,
                notes = "",
                exercises = activeExercises,
                restTimer = RestTimerUiState()
            )
            startWorkoutClock()
            persistDraftNow()
        }
    }

    fun updateActiveWorkoutBodyweightDisplay(value: Double) {
        val kg = Formatters.displayToKg(value, preferences.value.weightUnit).coerceIn(25.0, 300.0)
        _activeWorkout.update { it.copy(bodyweightKg = kg) }
        schedulePersistDraft()
    }

    fun updateActiveWorkoutGym(gymName: String) {
        val clean = gymName.trim()
        _activeWorkout.update { it.copy(gymName = clean) }
        if (clean.isNotEmpty()) {
            viewModelScope.launch { prefsRepo.addSavedGym(clean) }
        }
        viewModelScope.launch {
            val currentExercises = _activeWorkout.value.exercises
            val refreshed = currentExercises.map { ex ->
                ex.copy(previousSets = repository.getLastSessionSets(ex.exercise.id, clean))
            }
            _activeWorkout.update { it.copy(exercises = refreshed) }
            persistDraftNow()
        }
    }

    private fun buildActiveSetsFromPlanned(
        plannedSets: List<RoutinePlannedSet>,
        prevSets: List<WorkoutSetEntity>,
        exercise: ExerciseEntity,
        unit: WeightUnit
    ): List<ActiveSetUi> {
        val prevWorking = prevSets.filter { it.setType != SetType.WARMUP }
        var workingIdx = 0
        return plannedSets.map { planned ->
            val prevMatch = if (planned.setType == SetType.WARMUP) {
                null
            } else {
                prevWorking.getOrNull(workingIdx++) ?: prevWorking.lastOrNull()
            }
            val weightText = planned.targetWeightKg?.takeIf { it > 0.0 }?.let {
                Formatters.formatNumber(Formatters.kgToDisplay(it, unit))
            } ?: prevMatch?.takeIf { it.weightKg > 0.0 }?.let {
                Formatters.formatNumber(Formatters.kgToDisplay(it.weightKg, unit))
            } ?: ""
            val rpeText = planned.targetRpe?.let { Formatters.formatNumber(it.toDouble()) } ?: ""

            if (planned.setType == SetType.CLUSTER) {
                ActiveSetUi(
                    setType = SetType.CLUSTER,
                    weightText = weightText,
                    rpeText = rpeText,
                    clusterTargetMiniSets = (planned.clusterMiniSets ?: 4).coerceIn(2, 10),
                    clusterRepsPerMini = (planned.clusterRepsPerMini ?: 1).coerceIn(1, 20),
                    clusterIntraRestSeconds = (planned.clusterIntraRestSeconds ?: 30).coerceIn(5, 180),
                    clusterCompletedReps = emptyList()
                )
            } else {
                val firstPlannedRep = Regex("""\d+""").find(planned.targetReps)?.value ?: ""
                if (exercise.isUnilateral) {
                    val l = prevMatch?.let { it.leftReps ?: (if (it.reps > 0) it.reps / 2 else null) }
                        ?.takeIf { it > 0 }?.toString() ?: firstPlannedRep
                    val r = prevMatch?.let { it.rightReps ?: (if (it.reps > 0) it.reps / 2 else null) }
                        ?.takeIf { it > 0 }?.toString() ?: firstPlannedRep
                    ActiveSetUi(
                        setType = planned.setType,
                        weightText = weightText,
                        leftRepsText = l,
                        rightRepsText = r,
                        rpeText = rpeText
                    )
                } else {
                    val reps = prevMatch?.takeIf { it.reps > 0 }?.reps?.toString() ?: firstPlannedRep
                    ActiveSetUi(
                        setType = planned.setType,
                        weightText = weightText,
                        repsText = reps,
                        rpeText = rpeText
                    )
                }
            }
        }
    }

    private fun setFromPrevious(
        prev: WorkoutSetEntity?,
        exercise: ExerciseEntity,
        unit: WeightUnit
    ): ActiveSetUi {
        if (prev == null) return ActiveSetUi()
        val weightStr = prev.takeIf { it.weightKg > 0.0 }?.let {
            Formatters.formatNumber(Formatters.kgToDisplay(it.weightKg, unit))
        } ?: ""
        if (prev.setType == SetType.CLUSTER) {
            val parsedMini = Formatters.parseClusterReps(prev.clusterReps)
            val targetMini = parsedMini.size.takeIf { it >= 2 }?.coerceIn(2, 10) ?: 4
            val repsPerMini = parsedMini.firstOrNull()?.coerceIn(1, 20) ?: 1
            val intraRest = (prev.clusterRestSeconds ?: 30).coerceIn(5, 180)
            return ActiveSetUi(
                setType = SetType.CLUSTER,
                weightText = weightStr,
                clusterTargetMiniSets = targetMini,
                clusterRepsPerMini = repsPerMini,
                clusterIntraRestSeconds = intraRest,
                clusterCompletedReps = emptyList()
            )
        }
        return if (exercise.isUnilateral) {
            val l = prev.leftReps ?: (if (prev.reps > 0) prev.reps / 2 else null)
            val r = prev.rightReps ?: (if (prev.reps > 0) prev.reps / 2 else null)
            ActiveSetUi(
                weightText = weightStr,
                leftRepsText = l?.takeIf { it > 0 }?.toString() ?: "",
                rightRepsText = r?.takeIf { it > 0 }?.toString() ?: ""
            )
        } else {
            ActiveSetUi(
                weightText = weightStr,
                repsText = prev.takeIf { it.reps > 0 }?.reps?.toString() ?: ""
            )
        }
    }

    fun minimizeWorkout() {
        _activeWorkout.update { it.copy(isMinimized = true) }
        schedulePersistDraft()
    }

    fun expandWorkout() {
        _activeWorkout.update { it.copy(isMinimized = false) }
        schedulePersistDraft()
    }

    fun updateWorkoutTitle(title: String) {
        _activeWorkout.update { it.copy(title = title) }
        schedulePersistDraft()
    }

    fun updateWorkoutNotes(notes: String) {
        _activeWorkout.update { it.copy(notes = notes) }
        schedulePersistDraft()
    }

    fun addExerciseToActiveWorkout(exercise: ExerciseEntity) {
        viewModelScope.launch {
            val currentGym = _activeWorkout.value.gymName
            val prevSets = repository.getLastSessionSets(exercise.id, currentGym)
            val unit = preferences.value.weightUnit
            val initialSet = setFromPrevious(prevSets.firstOrNull(), exercise, unit)
            val restSec = if (exercise.defaultRestSeconds > 0) {
                exercise.defaultRestSeconds
            } else {
                preferences.value.defaultRestSeconds
            }

            _activeWorkout.update { state ->
                state.copy(
                    exercises = state.exercises + ActiveExerciseUi(
                        exercise = exercise,
                        restSeconds = restSec,
                        backupExerciseIds = exercise.backupExerciseIds.filter { it != exercise.id },
                        previousSets = prevSets,
                        sets = listOf(initialSet)
                    )
                )
            }
            persistDraftNow()
        }
    }

    /**
     * Swaps an active exercise to a backup/replacement exercise (e.g. Smith Machine -> Shoulder Press Machine),
     * loading the new exercise's gym-specific PREVIOUS sets and putting the old exercise in the backup ring
     * so the user can swipe right back anytime.
     */
    fun swapActiveExercise(exerciseLocalId: String, targetExercise: ExerciseEntity) {
        viewModelScope.launch {
            val state = _activeWorkout.value
            val current = state.exercises.firstOrNull { it.localId == exerciseLocalId } ?: return@launch
            if (current.exercise.id == targetExercise.id) return@launch

            val prevSets = repository.getLastSessionSets(targetExercise.id, state.gymName)
            val unit = preferences.value.weightUnit

            // Rotate backups: remaining backups + previous exercise at the end (plus any saved backups on target)
            val newBackups = (
                current.backupExerciseIds.filter { it != targetExercise.id } +
                    listOf(current.exercise.id) +
                    targetExercise.backupExerciseIds
                ).filter { it != targetExercise.id }.distinct()

            val updatedSets = current.sets.mapIndexed { idx, s ->
                if (s.isCompleted) {
                    s
                } else {
                    val prev = prevSets.getOrNull(idx)
                    if (prev != null) {
                        setFromPrevious(prev, targetExercise, unit).copy(
                            localId = s.localId,
                            setType = s.setType,
                            clusterTargetMiniSets = s.clusterTargetMiniSets,
                            clusterRepsPerMini = s.clusterRepsPerMini,
                            clusterIntraRestSeconds = s.clusterIntraRestSeconds,
                            clusterCompletedReps = s.clusterCompletedReps
                        )
                    } else {
                        s.copy(weightText = "", repsText = "", leftRepsText = "", rightRepsText = "")
                    }
                }
            }

            _activeWorkout.update { st ->
                st.copy(
                    exercises = st.exercises.map { ex ->
                        if (ex.localId == exerciseLocalId) {
                            ex.copy(
                                exercise = targetExercise,
                                backupExerciseIds = newBackups,
                                previousSets = prevSets,
                                sets = updatedSets
                            )
                        } else ex
                    }
                )
            }
            _statusMessage.value = "Swapped to ${targetExercise.name}"
            persistDraftNow()
        }
    }

    fun addBackupExerciseToActive(exerciseLocalId: String, backupExerciseId: Long) {
        viewModelScope.launch {
            val current = _activeWorkout.value.exercises.firstOrNull { it.localId == exerciseLocalId } ?: return@launch
            if (backupExerciseId == current.exercise.id) return@launch
            val updatedIds = (current.backupExerciseIds + backupExerciseId)
                .filter { it != current.exercise.id }
                .distinct()

            _activeWorkout.update { st ->
                st.copy(
                    exercises = st.exercises.map { ex ->
                        if (ex.localId == exerciseLocalId) ex.copy(backupExerciseIds = updatedIds) else ex
                    }
                )
            }
            repository.updateExerciseBackups(current.exercise.id, updatedIds)
            persistDraftNow()
        }
    }

    fun removeBackupExerciseFromActive(exerciseLocalId: String, backupExerciseId: Long) {
        viewModelScope.launch {
            val current = _activeWorkout.value.exercises.firstOrNull { it.localId == exerciseLocalId } ?: return@launch
            val updatedIds = current.backupExerciseIds.filterNot { it == backupExerciseId }
            _activeWorkout.update { st ->
                st.copy(
                    exercises = st.exercises.map { ex ->
                        if (ex.localId == exerciseLocalId) ex.copy(backupExerciseIds = updatedIds) else ex
                    }
                )
            }
            repository.updateExerciseBackups(current.exercise.id, updatedIds)
            persistDraftNow()
        }
    }

    fun removeExerciseFromActiveWorkout(exerciseLocalId: String) {
        _activeWorkout.update { state ->
            state.copy(exercises = state.exercises.filterNot { it.localId == exerciseLocalId })
        }
        schedulePersistDraft()
    }

    fun moveExerciseInActiveWorkout(exerciseLocalId: String, direction: Int) {
        _activeWorkout.update { state ->
            val list = state.exercises.toMutableList()
            val idx = list.indexOfFirst { it.localId == exerciseLocalId }
            val target = idx + direction
            if (idx in list.indices && target in list.indices) {
                val item = list.removeAt(idx)
                list.add(target, item)
            }
            state.copy(exercises = list)
        }
        schedulePersistDraft()
    }

    fun updateExerciseNotes(exerciseLocalId: String, notes: String) {
        _activeWorkout.update { state ->
            state.copy(
                exercises = state.exercises.map {
                    if (it.localId == exerciseLocalId) it.copy(notes = notes) else it
                }
            )
        }
        schedulePersistDraft()
    }

    fun updateExerciseRestSeconds(exerciseLocalId: String, restSeconds: Int) {
        _activeWorkout.update { state ->
            state.copy(
                exercises = state.exercises.map {
                    if (it.localId == exerciseLocalId) {
                        it.copy(restSeconds = restSeconds.coerceIn(15, 600))
                    } else it
                }
            )
        }
        schedulePersistDraft()
    }

    fun setPinnedExerciseNote(exerciseId: Long, gymName: String, note: String) {
        viewModelScope.launch {
            prefsRepo.setPinnedExerciseNote(exerciseId, gymName, note)
            _statusMessage.value = if (note.isBlank()) {
                "Pinned note cleared"
            } else {
                val gymLabel = gymName.trim().ifEmpty { "All Gyms" }
                "Pinned note saved for $gymLabel"
            }
        }
    }

    fun addWarmupSets(exerciseLocalId: String) {
        val state = _activeWorkout.value
        val unit = preferences.value.weightUnit
        val targetEx = state.exercises.firstOrNull { it.localId == exerciseLocalId } ?: return

        val workingWeightDisplay = targetEx.sets
            .firstOrNull { it.setType != SetType.WARMUP }
            ?.weightText
            ?.toDoubleOrNull()
            ?.takeIf { it > 0.0 }
            ?: targetEx.previousSets
                .filter { it.setType != SetType.WARMUP }
                .maxOfOrNull { it.weightKg }
                ?.takeIf { it > 0.0 }
                ?.let { Formatters.kgToDisplay(it, unit) }
            ?: 0.0

        val warmups = AnalyticsEngine.generateWarmupSets(workingWeightDisplay, unit)
        if (warmups.isEmpty()) {
            _statusMessage.value = "Enter a working weight first to generate warmup sets"
            return
        }

        val isUni = targetEx.exercise.isUnilateral
        val generatedSets = warmups.map { (weight, reps) ->
            ActiveSetUi(
                setType = SetType.WARMUP,
                weightText = Formatters.formatNumber(weight),
                repsText = if (isUni) "" else reps.toString(),
                leftRepsText = if (isUni) reps.toString() else "",
                rightRepsText = if (isUni) reps.toString() else "",
                rpeText = "",
                isCompleted = false
            )
        }

        _activeWorkout.update { current ->
            current.copy(
                exercises = current.exercises.map { ex ->
                    if (ex.localId == exerciseLocalId) {
                        val completedWarmups = ex.sets.filter { it.setType == SetType.WARMUP && it.isCompleted }
                        val nonWarmups = ex.sets.filter { it.setType != SetType.WARMUP }
                        ex.copy(sets = completedWarmups + generatedSets + nonWarmups)
                    } else ex
                }
            )
        }
        schedulePersistDraft()
        _statusMessage.value = "Added ${generatedSets.size} warmup sets"
    }

    fun addClusterSets(
        exerciseLocalId: String,
        setCount: Int = 4,
        miniSetsPerSet: Int = 4,
        repsPerMini: Int = 1,
        intraRestSeconds: Int = 30,
        interSetRestSeconds: Int = 240
    ) {
        val state = _activeWorkout.value
        val unit = preferences.value.weightUnit
        val targetEx = state.exercises.firstOrNull { it.localId == exerciseLocalId } ?: return

        val workingWeightDisplay = targetEx.sets
            .firstOrNull { it.setType != SetType.WARMUP }
            ?.weightText
            ?.toDoubleOrNull()
            ?.takeIf { it > 0.0 }
            ?: targetEx.previousSets
                .filter { it.setType != SetType.WARMUP }
                .maxOfOrNull { it.weightKg }
                ?.takeIf { it > 0.0 }
                ?.let { Formatters.kgToDisplay(it, unit) }
            ?: 0.0

        val weightStr = if (workingWeightDisplay > 0.0) Formatters.formatNumber(workingWeightDisplay) else ""
        val count = setCount.coerceIn(1, 10)
        val mini = miniSetsPerSet.coerceIn(2, 10)
        val reps = repsPerMini.coerceIn(1, 20)
        val intra = intraRestSeconds.coerceIn(5, 180)
        val inter = interSetRestSeconds.coerceIn(15, 600)

        val generated = List(count) {
            ActiveSetUi(
                setType = SetType.CLUSTER,
                weightText = weightStr,
                clusterTargetMiniSets = mini,
                clusterRepsPerMini = reps,
                clusterIntraRestSeconds = intra,
                clusterCompletedReps = emptyList()
            )
        }

        _activeWorkout.update { current ->
            current.copy(
                exercises = current.exercises.map { ex ->
                    if (ex.localId == exerciseLocalId) {
                        val preserved = ex.sets.filter { it.isCompleted || it.setType == SetType.WARMUP }
                        ex.copy(
                            restSeconds = inter,
                            sets = preserved + generated
                        )
                    } else ex
                }
            )
        }
        schedulePersistDraft()
        _statusMessage.value = "Added $count cluster sets (${mini}×${reps} • ${intra}s intra • ${Formatters.formatRestSeconds(inter)} rest)"
    }

    fun addSet(exerciseLocalId: String) {
        _activeWorkout.update { state ->
            state.copy(
                exercises = state.exercises.map { ex ->
                    if (ex.localId == exerciseLocalId) {
                        val last = ex.sets.lastOrNull()
                        val nextSet = if (last?.setType == SetType.CLUSTER) {
                            ActiveSetUi(
                                setType = SetType.CLUSTER,
                                weightText = last.weightText,
                                clusterTargetMiniSets = last.clusterTargetMiniSets,
                                clusterRepsPerMini = last.clusterRepsPerMini,
                                clusterIntraRestSeconds = last.clusterIntraRestSeconds,
                                clusterCompletedReps = emptyList()
                            )
                        } else {
                            ActiveSetUi(
                                setType = SetType.NORMAL,
                                weightText = last?.weightText ?: "",
                                repsText = last?.repsText ?: "",
                                leftRepsText = last?.leftRepsText ?: "",
                                rightRepsText = last?.rightRepsText ?: "",
                                rpeText = "",
                                isCompleted = false
                            )
                        }
                        ex.copy(sets = ex.sets + nextSet)
                    } else ex
                }
            )
        }
        schedulePersistDraft()
    }

    fun removeSet(exerciseLocalId: String, setLocalId: String) {
        _activeWorkout.update { state ->
            state.copy(
                exercises = state.exercises.map { ex ->
                    if (ex.localId == exerciseLocalId) {
                        val remaining = ex.sets.filterNot { it.localId == setLocalId }
                        ex.copy(sets = remaining.ifEmpty { listOf(ActiveSetUi()) })
                    } else ex
                }
            )
        }
        schedulePersistDraft()
    }

    fun cycleSetType(exerciseLocalId: String, setLocalId: String) {
        updateSet(exerciseLocalId, setLocalId) { s ->
            val nextType = s.setType.next()
            if (nextType == SetType.CLUSTER) {
                s.copy(setType = nextType, clusterCompletedReps = emptyList())
            } else {
                s.copy(setType = nextType)
            }
        }
    }

    fun completeNextClusterMiniSet(exerciseLocalId: String, setLocalId: String) {
        var timerToStart: Pair<Int, String>? = null

        _activeWorkout.update { state ->
            state.copy(
                exercises = state.exercises.map { ex ->
                    if (ex.localId == exerciseLocalId) {
                        val isUni = ex.exercise.isUnilateral
                        ex.copy(
                            sets = ex.sets.map { s ->
                                if (s.localId == setLocalId) {
                                    val repsToAdd = s.clusterRepsPerMini.coerceAtLeast(1)
                                    val newCompleted = s.clusterCompletedReps + repsToAdd
                                    val totalReps = newCompleted.sum()
                                    val finishedSet = newCompleted.size >= s.clusterTargetMiniSets
                                    timerToStart = if (finishedSet) {
                                        ex.restSeconds to "Set Rest • ${ex.exercise.name}"
                                    } else {
                                        s.clusterIntraRestSeconds to "Cluster ${newCompleted.size}/${s.clusterTargetMiniSets} • ${ex.exercise.name}"
                                    }
                                    s.copy(
                                        setType = SetType.CLUSTER,
                                        clusterCompletedReps = newCompleted,
                                        repsText = if (isUni) s.repsText else totalReps.toString(),
                                        leftRepsText = if (isUni) totalReps.toString() else s.leftRepsText,
                                        rightRepsText = if (isUni) totalReps.toString() else s.rightRepsText,
                                        isCompleted = finishedSet
                                    )
                                } else s
                            }
                        )
                    } else ex
                }
            )
        }

        timerToStart?.let { (sec, label) -> startRestTimer(sec, label) }
        schedulePersistDraft()
    }

    fun undoLastClusterMiniSet(exerciseLocalId: String, setLocalId: String) {
        _activeWorkout.update { state ->
            state.copy(
                exercises = state.exercises.map { ex ->
                    if (ex.localId == exerciseLocalId) {
                        val isUni = ex.exercise.isUnilateral
                        ex.copy(
                            sets = ex.sets.map { s ->
                                if (s.localId == setLocalId && s.clusterCompletedReps.isNotEmpty()) {
                                    val updated = s.clusterCompletedReps.dropLast(1)
                                    val totalStr = updated.sum().takeIf { it > 0 }?.toString() ?: ""
                                    s.copy(
                                        clusterCompletedReps = updated,
                                        repsText = if (isUni) s.repsText else totalStr,
                                        leftRepsText = if (isUni) totalStr else s.leftRepsText,
                                        rightRepsText = if (isUni) totalStr else s.rightRepsText,
                                        isCompleted = false
                                    )
                                } else s
                            }
                        )
                    } else ex
                }
            )
        }
        schedulePersistDraft()
    }

    fun addExtraClusterMiniSlot(exerciseLocalId: String, setLocalId: String) {
        updateSet(exerciseLocalId, setLocalId) { s ->
            s.copy(
                clusterTargetMiniSets = (s.clusterTargetMiniSets + 1).coerceAtMost(10),
                isCompleted = false
            )
        }
    }

    fun removeClusterMiniSlot(exerciseLocalId: String, setLocalId: String) {
        var timerToStart: Pair<Int, String>? = null
        _activeWorkout.update { state ->
            state.copy(
                exercises = state.exercises.map { ex ->
                    if (ex.localId == exerciseLocalId) {
                        ex.copy(
                            sets = ex.sets.map { s ->
                                if (s.localId == setLocalId) {
                                    val minAllowed = maxOf(2, s.clusterCompletedReps.size)
                                    val newTarget = (s.clusterTargetMiniSets - 1).coerceAtLeast(minAllowed)
                                    val nowFinished = !s.isCompleted &&
                                        s.clusterCompletedReps.isNotEmpty() &&
                                        s.clusterCompletedReps.size >= newTarget &&
                                        newTarget < s.clusterTargetMiniSets
                                    if (nowFinished) {
                                        timerToStart = ex.restSeconds to "Set Rest • ${ex.exercise.name}"
                                    }
                                    s.copy(
                                        clusterTargetMiniSets = newTarget,
                                        isCompleted = if (nowFinished) true else s.isCompleted
                                    )
                                } else s
                            }
                        )
                    } else ex
                }
            )
        }
        timerToStart?.let { (sec, label) -> startRestTimer(sec, label) }
        schedulePersistDraft()
    }

    fun updateClusterConfig(
        exerciseLocalId: String,
        setLocalId: String,
        targetMiniSets: Int,
        repsPerMini: Int,
        intraRestSeconds: Int,
        applyToAllClusterSets: Boolean
    ) {
        val safeTarget = targetMiniSets.coerceIn(2, 10)
        val safeReps = repsPerMini.coerceIn(1, 20)
        val safeIntra = intraRestSeconds.coerceIn(5, 180)
        _activeWorkout.update { state ->
            state.copy(
                exercises = state.exercises.map { ex ->
                    if (ex.localId == exerciseLocalId) {
                        ex.copy(
                            sets = ex.sets.map { s ->
                                if (s.localId == setLocalId || (applyToAllClusterSets && s.setType == SetType.CLUSTER && !s.isCompleted)) {
                                    s.copy(
                                        clusterTargetMiniSets = safeTarget,
                                        clusterRepsPerMini = safeReps,
                                        clusterIntraRestSeconds = safeIntra
                                    )
                                } else s
                            }
                        )
                    } else ex
                }
            )
        }
        schedulePersistDraft()
    }

    fun updateSetWeight(exerciseLocalId: String, setLocalId: String, text: String) {
        val cleaned = text.filter { it.isDigit() || it == '.' }.take(8)
        updateSet(exerciseLocalId, setLocalId) { it.copy(weightText = cleaned) }
    }

    fun updateSetReps(exerciseLocalId: String, setLocalId: String, text: String) {
        val cleaned = text.filter { it.isDigit() }.take(4)
        updateSet(exerciseLocalId, setLocalId) { it.copy(repsText = cleaned) }
    }

    fun updateSetLeftReps(exerciseLocalId: String, setLocalId: String, text: String) {
        val cleaned = text.filter { it.isDigit() }.take(3)
        updateSet(exerciseLocalId, setLocalId) { it.copy(leftRepsText = cleaned) }
    }

    fun updateSetRightReps(exerciseLocalId: String, setLocalId: String, text: String) {
        val cleaned = text.filter { it.isDigit() }.take(3)
        updateSet(exerciseLocalId, setLocalId) { it.copy(rightRepsText = cleaned) }
    }

    fun updateSetRpe(exerciseLocalId: String, setLocalId: String, text: String) {
        val cleaned = text.filter { it.isDigit() || it == '.' }.take(5)
        updateSet(exerciseLocalId, setLocalId) { it.copy(rpeText = cleaned) }
    }

    fun toggleSetCompleted(exerciseLocalId: String, setLocalId: String) {
        var triggerRestForExercise: ActiveExerciseUi? = null

        _activeWorkout.update { state ->
            state.copy(
                exercises = state.exercises.map { ex ->
                    if (ex.localId == exerciseLocalId) {
                        val isUni = ex.exercise.isUnilateral
                        ex.copy(
                            sets = ex.sets.map { s ->
                                if (s.localId == setLocalId) {
                                    val nowCompleted = !s.isCompleted
                                    if (nowCompleted) {
                                        triggerRestForExercise = ex
                                    }
                                    if (nowCompleted && s.setType == SetType.CLUSTER) {
                                        val completedList = when {
                                            s.clusterCompletedReps.isNotEmpty() -> s.clusterCompletedReps
                                            isUni -> {
                                                val perSide = maxOf(
                                                    s.leftRepsText.toIntOrNull() ?: 0,
                                                    s.rightRepsText.toIntOrNull() ?: 0
                                                )
                                                if (perSide > 0) listOf(perSide)
                                                else List(s.clusterTargetMiniSets) { s.clusterRepsPerMini }
                                            }
                                            else -> {
                                                val typed = s.repsText.toIntOrNull() ?: 0
                                                if (typed > 0) listOf(typed)
                                                else List(s.clusterTargetMiniSets) { s.clusterRepsPerMini }
                                            }
                                        }
                                        val totalReps = completedList.sum().toString()
                                        s.copy(
                                            clusterCompletedReps = completedList,
                                            repsText = if (isUni) s.repsText else totalReps,
                                            leftRepsText = if (isUni && s.leftRepsText.isBlank()) totalReps else s.leftRepsText,
                                            rightRepsText = if (isUni && s.rightRepsText.isBlank()) totalReps else s.rightRepsText,
                                            isCompleted = true
                                        )
                                    } else {
                                        s.copy(isCompleted = nowCompleted)
                                    }
                                } else s
                            }
                        )
                    } else ex
                }
            )
        }

        triggerRestForExercise?.let { ex ->
            startRestTimer(ex.restSeconds, "Set Rest • ${ex.exercise.name}")
        }
        schedulePersistDraft()
    }

    private fun updateSet(
        exerciseLocalId: String,
        setLocalId: String,
        transform: (ActiveSetUi) -> ActiveSetUi
    ) {
        _activeWorkout.update { state ->
            state.copy(
                exercises = state.exercises.map { ex ->
                    if (ex.localId == exerciseLocalId) {
                        ex.copy(
                            sets = ex.sets.map { s ->
                                if (s.localId == setLocalId) transform(s) else s
                            }
                        )
                    } else ex
                }
            )
        }
        schedulePersistDraft()
    }

    // ==================== REST TIMER (FOREGROUND SERVICE + NOTIFICATION) ====================

    fun startRestTimer(seconds: Int, label: String = "Rest") {
        val duration = seconds.coerceIn(5, 600)
        val prefs = preferences.value
        val endMillis = System.currentTimeMillis() + duration * 1000L
        _activeWorkout.update {
            it.copy(
                restTimer = RestTimerUiState(
                    isRunning = true,
                    remainingSeconds = duration,
                    totalSeconds = duration,
                    endTimeMillis = endMillis,
                    label = label
                )
            )
        }
        RestTimerService.start(
            context = getApplication(),
            durationSeconds = duration,
            label = label,
            soundEnabled = prefs.restTimerSound,
            vibrationEnabled = prefs.restTimerVibration,
            explicitEndTimeMillis = endMillis
        )
        schedulePersistDraft()
    }

    fun adjustRestTimer(deltaSeconds: Int) {
        RestTimerService.adjust(getApplication(), deltaSeconds)
        schedulePersistDraft()
    }

    fun skipRestTimer() {
        RestTimerService.skip(getApplication())
        _activeWorkout.update { it.copy(restTimer = RestTimerUiState()) }
        schedulePersistDraft()
    }

    private fun startWorkoutClock() {
        clockJob?.cancel()
        clockJob = viewModelScope.launch {
            while (isActive) {
                val state = _activeWorkout.value
                if (!state.isActive) break
                val elapsed = (System.currentTimeMillis() - state.startTimeMillis).coerceAtLeast(0L)
                _activeWorkout.update { it.copy(elapsedMillis = elapsed) }
                delay(1_000L)
            }
        }
    }

    fun discardActiveWorkout() {
        clockJob?.cancel()
        saveDraftJob?.cancel()
        RestTimerService.skip(getApplication())
        _activeWorkout.value = ActiveWorkoutUiState()
        viewModelScope.launch {
            draftPersistence.clear()
        }
        _statusMessage.value = "Workout discarded"
    }

    fun finishActiveWorkout(
        saveAsNewRoutine: Boolean = false,
        newRoutineName: String = "",
        updateOriginalRoutine: Boolean = false
    ) {
        val state = _activeWorkout.value
        if (!state.isActive) return

        val unit = preferences.value.weightUnit
        val bwKg = state.bodyweightKg.takeIf { it > 0.0 } ?: currentUserBodyweightKg()

        val drafts = state.exercises.map { ex ->
            WorkoutExerciseDraft(
                exerciseId = ex.exercise.id,
                restSeconds = ex.restSeconds,
                notes = ex.notes,
                sets = ex.sets.map { s ->
                    val displayWeight = s.weightText.toDoubleOrNull() ?: 0.0
                    val weightKg = Formatters.displayToKg(displayWeight, unit)
                    val rpe = s.rpeText.toFloatOrNull()?.coerceIn(1f, 10f)
                    val clusterRepsStr = if (s.setType == SetType.CLUSTER) {
                        Formatters.formatClusterRepsString(s.clusterCompletedReps)
                    } else null
                    val clusterRest = if (s.setType == SetType.CLUSTER) s.clusterIntraRestSeconds else null
                    if (ex.exercise.isUnilateral) {
                        val l = s.leftRepsText.toIntOrNull() ?: 0
                        val r = s.rightRepsText.toIntOrNull() ?: 0
                        WorkoutSetDraft(
                            setType = s.setType,
                            weightKg = weightKg,
                            reps = l + r,
                            leftReps = l,
                            rightReps = r,
                            rpe = rpe,
                            isCompleted = s.isCompleted,
                            clusterReps = clusterRepsStr,
                            clusterRestSeconds = clusterRest
                        )
                    } else {
                        WorkoutSetDraft(
                            setType = s.setType,
                            weightKg = weightKg,
                            reps = s.repsText.toIntOrNull() ?: 0,
                            leftReps = null,
                            rightReps = null,
                            rpe = rpe,
                            isCompleted = s.isCompleted,
                            clusterReps = clusterRepsStr,
                            clusterRestSeconds = clusterRest
                        )
                    }
                }
            )
        }

        val hasCompleted = drafts.any { ex -> ex.sets.any { it.isCompleted } }
        if (!hasCompleted) {
            _statusMessage.value = "Complete at least one set before finishing."
            return
        }

        viewModelScope.launch {
            val endMillis = System.currentTimeMillis()
            val summary = repository.saveCompletedWorkout(
                title = state.title,
                routineId = state.routineId,
                startTimeMillis = state.startTimeMillis,
                endTimeMillis = endMillis,
                notes = state.notes,
                gymName = state.gymName,
                exercises = drafts,
                userBodyweightKg = bwKg
            )
            if (saveAsNewRoutine) {
                repository.createRoutineFromWorkout(
                    workoutId = summary.workoutId,
                    routineName = newRoutineName.ifBlank { state.title }
                )
            } else if (updateOriginalRoutine && state.routineId != null) {
                val existingRoutine = repository.getRoutineWithExercises(state.routineId)
                if (existingRoutine != null) {
                    val existingByExId = existingRoutine.exercises.associateBy { it.routineExercise.exerciseId }
                    val updatedItems = state.exercises.map { ex ->
                        val workingSets = ex.sets.filter { it.setType != SetType.WARMUP }
                        val evalSets = workingSets.ifEmpty { ex.sets }
                        val targetSets = evalSets.size.coerceIn(1, 20)
                        val repsList = evalSets.mapNotNull { s ->
                            if (ex.exercise.isUnilateral) {
                                maxOf(s.leftRepsText.toIntOrNull() ?: 0, s.rightRepsText.toIntOrNull() ?: 0)
                                    .takeIf { it > 0 }
                            } else {
                                s.repsText.toIntOrNull()?.takeIf { it > 0 }
                            }
                        }
                        val targetReps = when {
                            repsList.isEmpty() -> existingByExId[ex.exercise.id]?.routineExercise?.targetReps ?: "8-12"
                            repsList.min() == repsList.max() -> repsList.first().toString()
                            else -> "${repsList.min()}-${repsList.max()}"
                        }
                        val plannedSets = ex.sets.map { s ->
                            val weightKg = s.weightText.toDoubleOrNull()?.takeIf { it > 0.0 }?.let {
                                Formatters.displayToKg(it, unit)
                            }
                            val repsStr = if (ex.exercise.isUnilateral) {
                                val l = s.leftRepsText.toIntOrNull() ?: 0
                                val r = s.rightRepsText.toIntOrNull() ?: 0
                                maxOf(l, r).takeIf { it > 0 }?.toString() ?: "8-12"
                            } else if (s.setType == SetType.CLUSTER) {
                                s.repsText.ifBlank { (s.clusterTargetMiniSets * s.clusterRepsPerMini).toString() }
                            } else {
                                s.repsText.ifBlank { "8-12" }
                            }
                            val rpeVal = s.rpeText.toFloatOrNull()?.coerceIn(1f, 10f)
                            RoutinePlannedSet(
                                setType = s.setType,
                                targetWeightKg = weightKg,
                                targetReps = repsStr,
                                targetRpe = rpeVal,
                                clusterMiniSets = if (s.setType == SetType.CLUSTER) s.clusterTargetMiniSets else null,
                                clusterRepsPerMini = if (s.setType == SetType.CLUSTER) s.clusterRepsPerMini else null,
                                clusterIntraRestSeconds = if (s.setType == SetType.CLUSTER) s.clusterIntraRestSeconds else null
                            )
                        }
                        RoutineExerciseDraft(
                            exerciseId = ex.exercise.id,
                            targetSets = targetSets,
                            targetReps = targetReps,
                            restSeconds = ex.restSeconds,
                            notes = ex.notes,
                            backupExerciseIds = ex.backupExerciseIds,
                            plannedSets = plannedSets
                        )
                    }
                    repository.saveRoutine(
                        existingRoutineId = existingRoutine.routine.id,
                        name = existingRoutine.routine.name,
                        description = existingRoutine.routine.description,
                        items = updatedItems
                    )
                }
            }
            clockJob?.cancel()
            saveDraftJob?.cancel()
            RestTimerService.skip(getApplication())
            draftPersistence.clear()
            _activeWorkout.value = ActiveWorkoutUiState()
            _savedSummary.value = summary
        }
    }

    // ==================== ROUTINES ====================

    fun saveRoutine(
        existingId: Long?,
        name: String,
        description: String,
        items: List<RoutineExerciseDraft>,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.saveRoutine(existingId, name, description, items)
            _statusMessage.value = if (existingId != null && existingId > 0) {
                "Routine updated"
            } else {
                "Routine created"
            }
            onComplete()
        }
    }

    fun duplicateRoutine(routineId: Long) {
        viewModelScope.launch {
            repository.duplicateRoutine(routineId)
            _statusMessage.value = "Routine duplicated"
        }
    }

    fun deleteRoutine(routineId: Long) {
        viewModelScope.launch {
            repository.deleteRoutine(routineId)
            _statusMessage.value = "Routine deleted"
        }
    }

    // ==================== EXERCISES & ADMIN MODE ====================

    fun addCustomExercise(
        name: String,
        muscleGroup: MuscleGroup,
        secondaryMuscleGroup: MuscleGroup?,
        equipment: Equipment,
        instructions: String,
        defaultRestSeconds: Int,
        isUnilateral: Boolean = false,
        usesBodyweight: Boolean = (equipment == Equipment.BODYWEIGHT),
        bodyweightFactor: Double = 1.0,
        movementType: MovementAnimationType = MovementAnimationType.GENERAL
    ) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.addCustomExercise(
                name = name,
                muscleGroup = muscleGroup,
                secondaryMuscleGroup = secondaryMuscleGroup,
                equipment = equipment,
                instructions = instructions,
                defaultRestSeconds = defaultRestSeconds,
                isUnilateral = isUnilateral,
                usesBodyweight = usesBodyweight,
                bodyweightFactor = bodyweightFactor,
                movementType = movementType
            )
            _statusMessage.value = "Added \"$name\""
        }
    }

    fun updateExerciseAsAdmin(updated: ExerciseEntity) {
        viewModelScope.launch {
            val previous = repository.getExerciseById(updated.id)
            repository.updateExercise(updated)

            _activeWorkout.update { state ->
                state.copy(
                    exercises = state.exercises.map { ex ->
                        if (ex.exercise.id != updated.id) {
                            ex
                        } else {
                            val updatedSets = when {
                                updated.isUnilateral && previous?.isUnilateral != true -> {
                                    ex.sets.map { s ->
                                        if (s.leftRepsText.isBlank() && s.rightRepsText.isBlank() && s.repsText.isNotBlank()) {
                                            s.copy(leftRepsText = s.repsText, rightRepsText = s.repsText)
                                        } else s
                                    }
                                }
                                !updated.isUnilateral && previous?.isUnilateral == true -> {
                                    ex.sets.map { s ->
                                        if (s.repsText.isBlank() && (s.leftRepsText.isNotBlank() || s.rightRepsText.isNotBlank())) {
                                            s.copy(repsText = s.leftRepsText.ifBlank { s.rightRepsText })
                                        } else s
                                    }
                                }
                                else -> ex.sets
                            }
                            ex.copy(exercise = updated, sets = updatedSets)
                        }
                    }
                )
            }

            val affectsHistory = previous == null ||
                previous.isUnilateral != updated.isUnilateral ||
                previous.usesBodyweight != updated.usesBodyweight ||
                previous.bodyweightFactor != updated.bodyweightFactor

            if (affectsHistory) {
                val count = repository.upgradeAndRecalculateAllWorkouts(currentUserBodyweightKg())
                _statusMessage.value = "Updated \"${updated.name}\" & recalculated $count workouts"
            } else {
                _statusMessage.value = "Updated \"${updated.name}\""
            }
        }
    }

    fun deleteCustomExercise(exercise: ExerciseEntity) {
        if (!exercise.isCustom && !preferences.value.isAdminMode) return
        viewModelScope.launch {
            repository.deleteExercise(exercise)
            _statusMessage.value = "Deleted \"${exercise.name}\""
        }
    }

    // ==================== HISTORY ====================

    fun updateWorkoutMeta(
        workoutId: Long,
        title: String,
        notes: String,
        gymName: String? = null,
        bodyweightDisplay: Double? = null
    ) {
        viewModelScope.launch {
            val bwKg = bodyweightDisplay?.let {
                Formatters.displayToKg(it, preferences.value.weightUnit).coerceIn(25.0, 300.0)
            }
            repository.updateWorkoutMeta(workoutId, title, notes, gymName, bwKg)
            if (!gymName.isNullOrBlank()) {
                prefsRepo.addSavedGym(gymName)
            }
            _statusMessage.value = "Workout updated"
        }
    }

    fun deleteWorkout(workoutId: Long) {
        viewModelScope.launch {
            repository.deleteWorkout(workoutId)
            _statusMessage.value = "Workout deleted"
        }
    }

    fun saveWorkoutAsRoutine(workoutId: Long, routineName: String) {
        viewModelScope.launch {
            repository.createRoutineFromWorkout(workoutId, routineName)
            _statusMessage.value = "Saved as routine"
        }
    }

    // ==================== BODY MEASUREMENTS ====================

    fun addBodyMeasurement(
        weightDisplay: Double?,
        bodyFatPercent: Double?,
        chestDisplay: Double?,
        waistDisplay: Double?,
        armsDisplay: Double?,
        thighsDisplay: Double?,
        notes: String
    ) {
        val unit = preferences.value.weightUnit
        val weightKg = weightDisplay?.let { Formatters.displayToKg(it, unit) }
        val entity = BodyMeasurementEntity(
            dateMillis = System.currentTimeMillis(),
            weightKg = weightKg,
            bodyFatPercent = bodyFatPercent,
            chestCm = chestDisplay?.let { Formatters.displayToCm(it, unit) },
            waistCm = waistDisplay?.let { Formatters.displayToCm(it, unit) },
            armsCm = armsDisplay?.let { Formatters.displayToCm(it, unit) },
            thighsCm = thighsDisplay?.let { Formatters.displayToCm(it, unit) },
            notes = notes.trim()
        )
        viewModelScope.launch {
            repository.saveBodyMeasurement(entity)
            if (weightKg != null) {
                prefsRepo.setUserBodyweightKg(weightKg)
            }
            _statusMessage.value = "Measurement logged"
        }
    }

    fun deleteBodyMeasurement(measurement: BodyMeasurementEntity) {
        viewModelScope.launch {
            repository.deleteBodyMeasurement(measurement)
            _statusMessage.value = "Measurement deleted"
        }
    }

    // ==================== PREFERENCES ====================

    fun setWeightUnit(unit: WeightUnit) = viewModelScope.launch { prefsRepo.setWeightUnit(unit) }
    fun setDefaultRestSeconds(seconds: Int) = viewModelScope.launch { prefsRepo.setDefaultRestSeconds(seconds) }
    fun setRestTimerSound(enabled: Boolean) = viewModelScope.launch { prefsRepo.setRestTimerSound(enabled) }
    fun setRestTimerVibration(enabled: Boolean) = viewModelScope.launch { prefsRepo.setRestTimerVibration(enabled) }
    fun setThemeMode(mode: AppThemeMode) = viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    fun setAdminMode(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setAdminMode(enabled)
        _statusMessage.value = if (enabled) "Admin Mode enabled" else "Admin Mode disabled"
    }
    fun setUpdateRepoSlug(slug: String) = viewModelScope.launch {
        val normalized = com.ironlog.app.util.AppUpdater.normalizeRepoSlug(slug)
        prefsRepo.setUpdateRepoSlug(normalized)
        _statusMessage.value = if (normalized.isNotBlank()) "Update repo saved: $normalized" else "Update repo cleared"
    }
    fun setUserBodyweightDisplay(value: Double) = viewModelScope.launch {
        val kg = Formatters.displayToKg(value, preferences.value.weightUnit)
        prefsRepo.setUserBodyweightKg(kg)
        _statusMessage.value = "Bodyweight updated to ${Formatters.formatWeight(kg, preferences.value.weightUnit)}"
    }

    // ==================== BACKUP & EXPORT ====================

    suspend fun buildJsonBackup(): String = backupManager.exportToJson()

    suspend fun restoreJsonBackup(json: String): Result<BackupImportSummary> {
        val result = backupManager.importFromJson(json)
        result.onSuccess { summary ->
            _statusMessage.value = "Restored ${summary.workoutsCount} workouts & ${summary.routinesCount} routines"
        }.onFailure { err ->
            _statusMessage.value = "Restore failed: ${err.message ?: "Invalid file"}"
        }
        return result
    }

    suspend fun buildCsvExport(): String = backupManager.exportWorkoutsToCsv(preferences.value.weightUnit)

    suspend fun importHevyCsv(
        csvText: String,
        extractGymsFromTitles: Boolean = false,
        defaultGymName: String = ""
    ): Result<HevyImportSummary> {
        val cleanDefaultGym = defaultGymName.trim()
        val known = (preferences.value.savedGyms + cleanDefaultGym)
            .filter { it.isNotBlank() }
            .distinct()
        val result = hevyImporter.importCsv(
            csvText = csvText,
            userBodyweightKg = currentUserBodyweightKg(),
            knownGyms = known,
            extractGymsFromTitles = extractGymsFromTitles,
            defaultGymName = cleanDefaultGym
        )
        result.onSuccess { summary ->
            if (cleanDefaultGym.isNotEmpty()) {
                prefsRepo.addSavedGym(cleanDefaultGym)
            }
            if (extractGymsFromTitles) {
                val (_, discovered) = repository.autoTagGymsFromTitles(known, overwriteExisting = false)
                if (discovered.isNotEmpty()) {
                    prefsRepo.addSavedGyms(discovered)
                }
            }
            val addedRoutines = repository.generateRoutinesFromWorkoutHistory()
            val dupNote = if (summary.skippedDuplicates > 0) " (${summary.skippedDuplicates} skipped)" else ""
            val routineNote = if (addedRoutines > 0) " + $addedRoutines routines" else ""
            val gymNote = if (cleanDefaultGym.isNotEmpty() && !extractGymsFromTitles) " @ $cleanDefaultGym" else ""
            _statusMessage.value =
                "Imported ${summary.importedWorkouts} workouts$gymNote$routineNote from Hevy$dupNote"
        }.onFailure { err ->
            _statusMessage.value = "Hevy import failed: ${err.message ?: "Invalid CSV"}"
        }
        return result
    }

    suspend fun importHevyMeasurementsCsv(csvText: String): Result<MeasurementsImportSummary> {
        val result = measurementsImporter.importCsv(csvText)
        result.onSuccess { summary ->
            val latestKg = summary.latestWeightKg ?: currentUserBodyweightKg()
            if (summary.latestWeightKg != null) {
                prefsRepo.setUserBodyweightKg(summary.latestWeightKg)
            }
            val updatedWorkouts = repository.upgradeAndRecalculateAllWorkouts(
                fallbackBodyweightKg = latestKg,
                overwriteBodyweightFromMeasurements = true
            )
            val dupNote = if (summary.skippedDuplicates > 0) " (${summary.skippedDuplicates} skipped)" else ""
            _statusMessage.value =
                "Imported ${summary.importedEntries} measurements$dupNote & updated $updatedWorkouts workouts' bodyweight!"
        }.onFailure { err ->
            _statusMessage.value = "Measurements import failed: ${err.message ?: "Invalid CSV"}"
        }
        return result
    }

    private fun defaultWorkoutTitle(): String {
        val hour = java.time.LocalTime.now().hour
        return when {
            hour < 12 -> "Morning Workout"
            hour < 17 -> "Afternoon Workout"
            else -> "Evening Workout"
        }
    }
}
