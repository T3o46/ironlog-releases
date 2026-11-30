package com.ironlog.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.local.entity.RoutineWithExercises
import com.ironlog.app.data.local.entity.WorkoutWithDetails
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.data.preferences.UserPreferences
import com.ironlog.app.data.repository.SavedWorkoutSummary
import com.ironlog.app.domain.AnalyticsEngine
import com.ironlog.app.domain.ExercisePrTargets
import com.ironlog.app.domain.ExerciseRecommender
import com.ironlog.app.domain.PrAchievementType
import com.ironlog.app.domain.RecentExerciseStat
import com.ironlog.app.ui.components.AchievementBadgesRow
import com.ironlog.app.ui.components.ExerciseMovementIcon
import com.ironlog.app.ui.components.ExercisePickerDialog
import com.ironlog.app.ui.components.ExercisePreviewDialog
import com.ironlog.app.ui.components.GymBadge
import com.ironlog.app.ui.components.PrBadge
import com.ironlog.app.ui.components.RestTimerWheelDialog
import com.ironlog.app.ui.components.SelectGymDialog
import com.ironlog.app.ui.components.SetTypePill
import com.ironlog.app.ui.components.TagChip
import com.ironlog.app.ui.components.WorkoutAchievementSummaryRow
import com.ironlog.app.ui.theme.BrandBlue
import com.ironlog.app.ui.theme.ClusterCyan
import com.ironlog.app.ui.theme.DropSetPurple
import com.ironlog.app.ui.theme.EmeraldGreen
import com.ironlog.app.ui.theme.FailureRed
import com.ironlog.app.ui.theme.GoldPr
import com.ironlog.app.ui.theme.WarmupAmber
import com.ironlog.app.ui.viewmodel.ActiveExerciseUi
import com.ironlog.app.ui.viewmodel.ActiveSetUi
import com.ironlog.app.ui.viewmodel.ActiveWorkoutUiState
import com.ironlog.app.ui.viewmodel.RestTimerUiState
import com.ironlog.app.ui.viewmodel.hasRoutineChanged
import com.ironlog.app.util.Formatters
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ActiveWorkoutScreen(
    state: ActiveWorkoutUiState,
    allExercises: List<ExerciseEntity>,
    recentExerciseUsage: Map<Long, RecentExerciseStat> = emptyMap(),
    workouts: List<WorkoutWithDetails> = emptyList(),
    activeRoutine: RoutineWithExercises? = null,
    pinnedExerciseNotes: Map<String, String> = emptyMap(),
    availableGyms: List<String>,
    unit: WeightUnit,
    userBodyweightKg: Double,
    defaultRestSeconds: Int,
    isAdminMode: Boolean = false,
    onUpdateExerciseAsAdmin: (ExerciseEntity) -> Unit = {},
    onSavePinnedExerciseNote: (Long, String, String) -> Unit = { _, _, _ -> },
    onGenerateWarmups: (String) -> Unit = {},
    onSetupClusterSets: (String, Int, Int, Int, Int, Int) -> Unit = { _, _, _, _, _, _ -> },
    onCompleteClusterMiniSet: (String, String) -> Unit = { _, _ -> },
    onUndoClusterMiniSet: (String, String) -> Unit = { _, _ -> },
    onAddClusterMiniSlot: (String, String) -> Unit = { _, _ -> },
    onRemoveClusterMiniSlot: (String, String) -> Unit = { _, _ -> },
    onUpdateClusterConfig: (String, String, Int, Int, Int, Boolean) -> Unit = { _, _, _, _, _, _ -> },
    onMinimize: () -> Unit,
    onUpdateTitle: (String) -> Unit,
    onUpdateNotes: (String) -> Unit,
    onUpdateGym: (String) -> Unit,
    onUpdateWorkoutBodyweight: (Double) -> Unit,
    onAddExercise: (ExerciseEntity) -> Unit,
    onSwapExercise: (String, ExerciseEntity) -> Unit,
    onAddBackupExercise: (String, Long) -> Unit,
    onRemoveBackupExercise: (String, Long) -> Unit,
    onRemoveExercise: (String) -> Unit,
    onMoveExercise: (String, Int) -> Unit,
    onUpdateExerciseNotes: (String, String) -> Unit,
    onUpdateExerciseRest: (String, Int) -> Unit,
    onAddSet: (String) -> Unit,
    onRemoveSet: (String, String) -> Unit,
    onCycleSetType: (String, String) -> Unit,
    onUpdateWeight: (String, String, String) -> Unit,
    onUpdateReps: (String, String, String) -> Unit,
    onUpdateLeftReps: (String, String, String) -> Unit,
    onUpdateRightReps: (String, String, String) -> Unit,
    onUpdateRpe: (String, String, String) -> Unit,
    onToggleSetCompleted: (String, String) -> Unit,
    onStartManualRest: (Int, String) -> Unit,
    onAdjustRest: (Int) -> Unit,
    onSkipRest: () -> Unit,
    onDiscard: () -> Unit,
    onFinish: (saveAsRoutine: Boolean, routineName: String, updateOriginalRoutine: Boolean) -> Unit
) {
    var showExercisePicker by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var showFinishDialog by remember { mutableStateOf(false) }
    var showGymPicker by remember { mutableStateOf(false) }
    var showBwDialog by remember { mutableStateOf(false) }
    var showManualTimerWheel by remember { mutableStateOf(false) }
    var swapDialogExerciseId by remember { mutableStateOf<String?>(null) }
    var historyExercise by remember { mutableStateOf<ExerciseEntity?>(null) }
    var previewExercise by remember { mutableStateOf<ExerciseEntity?>(null) }
    var pinNoteTarget by remember { mutableStateOf<ExerciseEntity?>(null) }
    val prefsSnapshot = remember(pinnedExerciseNotes) {
        UserPreferences(pinnedExerciseNotes = pinnedExerciseNotes)
    }

    val exercisesById = remember(allExercises) { allExercises.associateBy { it.id } }
    val workoutBwKg = state.bodyweightKg.takeIf { it > 0.0 } ?: userBodyweightKg
    val workoutsWithLive = remember(
        workouts,
        state.isActive,
        state.title,
        state.gymName,
        state.notes,
        state.routineId,
        state.startTimeMillis,
        state.exercises,
        unit,
        workoutBwKg
    ) {
        val live = state.toLiveWorkoutWithDetails(unit, workoutBwKg)
        if (live != null) listOf(live) + workouts else workouts
    }
    val completedSets = state.completedSetCount()
    val liveVol = Formatters.formatNumber(state.liveVolumeDisplay(unit, workoutBwKg))

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Action Bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onMinimize) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Minimize workout"
                                )
                            }
                            if (state.gymName.isNotBlank()) {
                                GymBadge(
                                    gymName = state.gymName,
                                    onClick = { showGymPicker = true }
                                )
                            } else {
                                TextButton(
                                    onClick = { showGymPicker = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Set Gym", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = { showManualTimerWheel = true }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Timer,
                                    contentDescription = "Start rest timer",
                                    tint = if (state.restTimer.isRunning) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }

                            IconButton(onClick = { showDiscardConfirm = true }) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Discard workout",
                                    tint = FailureRed
                                )
                            }

                            Button(
                                onClick = { showFinishDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text("Finish", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Live Metrics Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiveMetricItem("Duration", Formatters.formatElapsedClock(state.elapsedMillis))
                        LiveMetricItem("Volume", "$liveVol ${unit.label}")
                        LiveMetricItem("Sets", completedSets.toString())
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showBwDialog = true }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "BW ✎",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.formatWeight(workoutBwKg, unit),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldGreen
                            )
                        }
                    }
                }
            }

            // Active Rest Timer Bar (with prominent Skip Rest button)
            AnimatedVisibility(visible = state.restTimer.isRunning) {
                RestTimerBanner(
                    timer = state.restTimer,
                    onAdjust = onAdjustRest,
                    onSkip = onSkipRest
                )
            }

            // Main scrollable body
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = state.title,
                        onValueChange = onUpdateTitle,
                        label = { Text("Workout Title") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.notes,
                        onValueChange = onUpdateNotes,
                        placeholder = { Text("Workout notes (energy, sleep, pump...)") },
                        maxLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                itemsIndexed(state.exercises, key = { _, ex -> ex.localId }) { idx, activeEx ->
                    val primaryBackup = activeEx.backupExerciseIds.firstOrNull()?.let { exercisesById[it] }
                    val prTargets = remember(workouts, activeEx.exercise.id, workoutBwKg) {
                        AnalyticsEngine.computeExercisePrTargets(activeEx.exercise.id, workouts, workoutBwKg)
                    }
                    val pinnedNote = prefsSnapshot.pinnedNoteFor(activeEx.exercise.id, state.gymName)
                    ActiveExerciseCard(
                        item = activeEx,
                        primaryBackup = primaryBackup,
                        gymName = state.gymName,
                        pinnedNote = pinnedNote,
                        prTargets = prTargets,
                        unit = unit,
                        userBodyweightKg = workoutBwKg,
                        canMoveUp = idx > 0,
                        canMoveDown = idx < state.exercises.lastIndex,
                        onSwipeSwap = {
                            if (primaryBackup != null) {
                                onSwapExercise(activeEx.localId, primaryBackup)
                            } else {
                                swapDialogExerciseId = activeEx.localId
                            }
                        },
                        onOpenSwapDialog = { swapDialogExerciseId = activeEx.localId },
                        onOpenHistory = { historyExercise = activeEx.exercise },
                        onOpenPreview = { previewExercise = activeEx.exercise },
                        onEditPinnedNote = { pinNoteTarget = activeEx.exercise },
                        onGenerateWarmups = { onGenerateWarmups(activeEx.localId) },
                        onSetupClusterSets = { sets, mini, reps, intra, inter ->
                            onSetupClusterSets(activeEx.localId, sets, mini, reps, intra, inter)
                        },
                        onCompleteClusterMiniSet = { setId -> onCompleteClusterMiniSet(activeEx.localId, setId) },
                        onUndoClusterMiniSet = { setId -> onUndoClusterMiniSet(activeEx.localId, setId) },
                        onAddClusterMiniSlot = { setId -> onAddClusterMiniSlot(activeEx.localId, setId) },
                        onRemoveClusterMiniSlot = { setId -> onRemoveClusterMiniSlot(activeEx.localId, setId) },
                        onUpdateClusterConfig = { setId, target, reps, intra, applyAll ->
                            onUpdateClusterConfig(activeEx.localId, setId, target, reps, intra, applyAll)
                        },
                        onMoveUp = { onMoveExercise(activeEx.localId, -1) },
                        onMoveDown = { onMoveExercise(activeEx.localId, 1) },
                        onRemove = { onRemoveExercise(activeEx.localId) },
                        onUpdateNotes = { onUpdateExerciseNotes(activeEx.localId, it) },
                        onUpdateRestSeconds = { onUpdateExerciseRest(activeEx.localId, it) },
                        onAddSet = { onAddSet(activeEx.localId) },
                        onRemoveSet = { setId -> onRemoveSet(activeEx.localId, setId) },
                        onCycleSetType = { setId -> onCycleSetType(activeEx.localId, setId) },
                        onUpdateWeight = { setId, w -> onUpdateWeight(activeEx.localId, setId, w) },
                        onUpdateReps = { setId, r -> onUpdateReps(activeEx.localId, setId, r) },
                        onUpdateLeftReps = { setId, l -> onUpdateLeftReps(activeEx.localId, setId, l) },
                        onUpdateRightReps = { setId, r -> onUpdateRightReps(activeEx.localId, setId, r) },
                        onUpdateRpe = { setId, rpe -> onUpdateRpe(activeEx.localId, setId, rpe) },
                        onToggleCompleted = { setId -> onToggleSetCompleted(activeEx.localId, setId) }
                    )
                }

                item {
                    Button(
                        onClick = { showExercisePicker = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Add Exercise", fontWeight = FontWeight.SemiBold)
                    }

                    Spacer(Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = { showDiscardConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Discard Workout", fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

    if (showManualTimerWheel) {
        RestTimerWheelDialog(
            initialSeconds = if (state.restTimer.isRunning) state.restTimer.remainingSeconds else defaultRestSeconds,
            title = "Start Rest Timer",
            confirmLabel = "Start",
            onDismiss = { showManualTimerWheel = false },
            onConfirm = { sec ->
                onStartManualRest(sec, "Rest Timer")
                showManualTimerWheel = false
            }
        )
    }

    if (showBwDialog) {
        var bwInput by remember(workoutBwKg, unit) {
            mutableStateOf(Formatters.formatNumber(Formatters.kgToDisplay(workoutBwKg, unit)))
        }
        AlertDialog(
            onDismissRequest = { showBwDialog = false },
            title = { Text("Workout Bodyweight") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Saved with this workout for bodyweight exercise volume (Pull-Ups, Dips, Push-Ups, etc.).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = bwInput,
                        onValueChange = { v -> bwInput = v.filter { it.isDigit() || it == '.' }.take(6) },
                        label = { Text("Bodyweight (${unit.label})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = (bwInput.toDoubleOrNull() ?: 0.0) > 20.0,
                    onClick = {
                        bwInput.toDoubleOrNull()?.let { onUpdateWorkoutBodyweight(it) }
                        showBwDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showBwDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showGymPicker) {
        SelectGymDialog(
            gyms = availableGyms,
            lastUsedGym = state.gymName,
            title = "Change Gym",
            onDismiss = { showGymPicker = false },
            onSelectGym = { selected ->
                onUpdateGym(selected)
                showGymPicker = false
            }
        )
    }

    if (showExercisePicker) {
        ExercisePickerDialog(
            exercises = allExercises,
            title = "Add Exercise",
            recentUsage = recentExerciseUsage,
            contextExercises = state.exercises.map { it.exercise },
            excludeIds = state.exercises.map { it.exercise.id }.toSet(),
            onDismiss = { showExercisePicker = false },
            onSelect = { ex ->
                onAddExercise(ex)
                showExercisePicker = false
            }
        )
    }

    swapDialogExerciseId?.let { exLocalId ->
        val activeEx = state.exercises.firstOrNull { it.localId == exLocalId }
        if (activeEx != null) {
            SwapAndBackupDialog(
                activeExercise = activeEx,
                allExercises = allExercises,
                recentExerciseUsage = recentExerciseUsage,
                onDismiss = { swapDialogExerciseId = null },
                onSwapTo = { target ->
                    onSwapExercise(exLocalId, target)
                    swapDialogExerciseId = null
                },
                onAddBackup = { backupId ->
                    onAddBackupExercise(exLocalId, backupId)
                },
                onRemoveBackup = { backupId ->
                    onRemoveBackupExercise(exLocalId, backupId)
                }
            )
        }
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            title = { Text("Discard Workout?", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to discard this workout? All logged sets in this session will be permanently lost.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardConfirm = false
                        onDiscard()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FailureRed)
                ) {
                    Text("Yes, Discard")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) {
                    Text("Keep Lifting")
                }
            }
        )
    }

    if (showFinishDialog) {
        var routineName by remember { mutableStateOf(state.title) }
        val routineChanged = remember(activeRoutine, state.exercises) {
            hasRoutineChanged(activeRoutine, state.exercises)
        }
        // 0 = Neither (just save workout), 1 = Update original routine, 2 = Save as new routine
        var routineChoice by remember(routineChanged) { mutableIntStateOf(0) }

        AlertDialog(
            onDismissRequest = { showFinishDialog = false },
            title = { Text("Finish Workout?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (completedSets == 0) {
                            "You haven't checked off any sets yet. Check off your completed sets first."
                        } else {
                            "Ready to save $completedSets completed sets ($liveVol ${unit.label} total volume)?"
                        }
                    )
                    if (completedSets > 0 && activeRoutine != null && !activeRoutine.routine.isTemplate && routineChanged) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "You changed this workout — update your routine?",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        listOf(
                            0 to "Neither — just save workout",
                            1 to "Update \"${activeRoutine.routine.name}\"",
                            2 to "Save as a new routine"
                        ).forEach { (option, label) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { routineChoice = option }
                            ) {
                                RadioButton(
                                    selected = routineChoice == option,
                                    onClick = { routineChoice = option }
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        if (routineChoice == 2) {
                            OutlinedTextField(
                                value = routineName,
                                onValueChange = { routineName = it },
                                label = { Text("Routine Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else if (completedSets > 0 && state.exercises.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable {
                                routineChoice = if (routineChoice == 2) 0 else 2
                            }
                        ) {
                            Checkbox(
                                checked = routineChoice == 2,
                                onCheckedChange = { routineChoice = if (it) 2 else 0 }
                            )
                            Text("Save exercises as a new routine")
                        }
                        if (routineChoice == 2) {
                            OutlinedTextField(
                                value = routineName,
                                onValueChange = { routineName = it },
                                label = { Text("Routine Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFinishDialog = false
                        onFinish(
                            routineChoice == 2,
                            routineName,
                            routineChoice == 1
                        )
                    },
                    enabled = completedSets > 0,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen)
                ) {
                    Text("Save Workout")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFinishDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    pinNoteTarget?.let { targetEx ->
        val currentGymLabel = state.gymName.trim().ifEmpty { "All Gyms" }
        var noteInput by remember(targetEx.id, state.gymName) {
            mutableStateOf(prefsSnapshot.exactPinnedNoteFor(targetEx.id, state.gymName))
        }
        AlertDialog(
            onDismissRequest = { pinNoteTarget = null },
            title = { Text("Pin Note • ${targetEx.name}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Gym: $currentGymLabel (e.g. seat height, pin setting, handle)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        placeholder = { Text("Seat 4, pin 2, neutral grip...") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSavePinnedExerciseNote(targetEx.id, state.gymName, noteInput)
                    pinNoteTarget = null
                }) {
                    Text("Save Pin")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (noteInput.isNotBlank()) {
                        TextButton(onClick = {
                            onSavePinnedExerciseNote(targetEx.id, state.gymName, "")
                            pinNoteTarget = null
                        }) {
                            Text("Clear", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { pinNoteTarget = null }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    historyExercise?.let { targetEx ->
        Dialog(
            onDismissRequest = { historyExercise = null },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                ExerciseDetailScreen(
                    exercise = targetEx,
                    workouts = workoutsWithLive,
                    availableGyms = availableGyms,
                    unit = unit,
                    userBodyweightKg = workoutBwKg,
                    isAdminMode = isAdminMode,
                    pinnedExerciseNotes = pinnedExerciseNotes,
                    onSavePinnedExerciseNote = onSavePinnedExerciseNote,
                    initialTab = 1,
                    initialGym = state.gymName.takeIf { it.isNotBlank() },
                    allowDelete = false,
                    onBack = { historyExercise = null },
                    onUpdateExerciseAsAdmin = onUpdateExerciseAsAdmin,
                    onDeleteCustom = {}
                )
            }
        }
    }

    previewExercise?.let { targetEx ->
        ExercisePreviewDialog(
            exercise = targetEx,
            workouts = workoutsWithLive,
            availableGyms = availableGyms,
            unit = unit,
            userBodyweightKg = workoutBwKg,
            initialGym = state.gymName.takeIf { it.isNotBlank() },
            showHistorySection = true,
            onDismiss = { previewExercise = null }
        )
    }
}

@Composable
private fun SwapAndBackupDialog(
    activeExercise: ActiveExerciseUi,
    allExercises: List<ExerciseEntity>,
    recentExerciseUsage: Map<Long, RecentExerciseStat>,
    onDismiss: () -> Unit,
    onSwapTo: (ExerciseEntity) -> Unit,
    onAddBackup: (Long) -> Unit,
    onRemoveBackup: (Long) -> Unit
) {
    var showAddBackupPicker by remember { mutableStateOf(false) }
    var showAnySwapPicker by remember { mutableStateOf(false) }

    val exercisesById = remember(allExercises) { allExercises.associateBy { it.id } }
    val savedBackups = remember(activeExercise.backupExerciseIds, exercisesById) {
        activeExercise.backupExerciseIds.mapNotNull { exercisesById[it] }
    }
    val suggested = remember(activeExercise, allExercises, savedBackups, recentExerciseUsage) {
        val excludeIds = (savedBackups.map { it.id } + activeExercise.exercise.id).toSet()
        ExerciseRecommender.recommend(
            candidates = allExercises,
            recentUsage = recentExerciseUsage,
            referenceExercise = activeExercise.exercise,
            excludeIds = excludeIds,
            maxResults = 6
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Swap / Backup Exercises", fontWeight = FontWeight.Bold)
                Text(
                    text = "Current: ${activeExercise.exercise.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Your Backups (Swipe to Cycle)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = { showAddBackupPicker = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("Add")
                    }
                }

                if (savedBackups.isEmpty()) {
                    Text(
                        text = "No backups set yet. Tap + Add to pin a backup (e.g. Shoulder Press Machine) so you can swipe-swap anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    savedBackups.forEach { backup ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSwapTo(backup) },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = backup.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Tap to swap • ${backup.equipment.displayName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveBackup(backup.id) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Remove backup", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                if (suggested.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "Recommended Alternatives (${activeExercise.exercise.muscleGroup.displayName})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    suggested.forEach { rec ->
                        val alt = rec.exercise
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSwapTo(alt) },
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = alt.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = alt.equipment.displayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (rec.isRecent) {
                                            TagChip(
                                                text = "Recent",
                                                color = EmeraldGreen
                                            )
                                        }
                                    }
                                }
                                Icon(
                                    Icons.Default.SwapHoriz,
                                    contentDescription = "Swap",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = { showAnySwapPicker = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Swap with Any Exercise...")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )

    if (showAddBackupPicker) {
        ExercisePickerDialog(
            exercises = allExercises,
            title = "Add Backup Exercise",
            subtitle = "Backup for: ${activeExercise.exercise.name}",
            recentUsage = recentExerciseUsage,
            referenceExercise = activeExercise.exercise,
            excludeIds = (savedBackups.map { it.id } + activeExercise.exercise.id).toSet(),
            onDismiss = { showAddBackupPicker = false },
            onSelect = { picked ->
                onAddBackup(picked.id)
                showAddBackupPicker = false
            }
        )
    }

    if (showAnySwapPicker) {
        ExercisePickerDialog(
            exercises = allExercises,
            title = "Swap Exercise",
            subtitle = "Replacing: ${activeExercise.exercise.name}",
            recentUsage = recentExerciseUsage,
            referenceExercise = activeExercise.exercise,
            excludeIds = setOf(activeExercise.exercise.id),
            onDismiss = { showAnySwapPicker = false },
            onSelect = { picked ->
                showAnySwapPicker = false
                onSwapTo(picked)
            }
        )
    }
}

@Composable
private fun LiveMetricItem(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun RestTimerBanner(
    timer: RestTimerUiState,
    onAdjust: (Int) -> Unit,
    onSkip: () -> Unit
) {
    val progress = (timer.remainingSeconds.toFloat() / timer.totalSeconds.coerceAtLeast(1).toFloat())
        .coerceIn(0f, 1f)

    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = Formatters.formatRestSeconds(timer.remainingSeconds),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (timer.label.isNotBlank()) {
                            Text(
                                text = timer.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = { onAdjust(-15) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("-15s", style = MaterialTheme.typography.labelMedium)
                    }
                    FilledTonalButton(
                        onClick = { onAdjust(15) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("+15s", style = MaterialTheme.typography.labelMedium)
                    }
                    Button(
                        onClick = onSkip,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("Skip", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primaryContainer
            )
        }
    }
}

@Composable
private fun ActiveExerciseCard(
    item: ActiveExerciseUi,
    primaryBackup: ExerciseEntity?,
    gymName: String,
    pinnedNote: String,
    prTargets: ExercisePrTargets,
    unit: WeightUnit,
    userBodyweightKg: Double,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onSwipeSwap: () -> Unit,
    onOpenSwapDialog: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenPreview: () -> Unit,
    onEditPinnedNote: () -> Unit,
    onGenerateWarmups: () -> Unit,
    onSetupClusterSets: (Int, Int, Int, Int, Int) -> Unit,
    onCompleteClusterMiniSet: (String) -> Unit,
    onUndoClusterMiniSet: (String) -> Unit,
    onAddClusterMiniSlot: (String) -> Unit,
    onRemoveClusterMiniSlot: (String) -> Unit,
    onUpdateClusterConfig: (String, Int, Int, Int, Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
    onUpdateNotes: (String) -> Unit,
    onUpdateRestSeconds: (Int) -> Unit,
    onAddSet: () -> Unit,
    onRemoveSet: (String) -> Unit,
    onCycleSetType: (String) -> Unit,
    onUpdateWeight: (String, String) -> Unit,
    onUpdateReps: (String, String) -> Unit,
    onUpdateLeftReps: (String, String) -> Unit,
    onUpdateRightReps: (String, String) -> Unit,
    onUpdateRpe: (String, String) -> Unit,
    onToggleCompleted: (String) -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    var showRestDialog by remember { mutableStateOf(false) }
    var showClusterProgramDialog by remember { mutableStateOf(false) }
    var editingClusterSet by remember { mutableStateOf<ActiveSetUi?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    val isUnilateral = item.exercise.isUnilateral

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Swipeable Exercise Header (swipe left or right to swap to backup exercise!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (abs(dragOffsetX) > 20f) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    )
                    .pointerInput(item.localId, primaryBackup?.id) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (abs(dragOffsetX) > 95f) {
                                    onSwipeSwap()
                                }
                                dragOffsetX = 0f
                            },
                            onDragCancel = { dragOffsetX = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                dragOffsetX = (dragOffsetX + dragAmount).coerceIn(-160f, 160f)
                            }
                        )
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(dragOffsetX.roundToInt(), 0) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExerciseMovementIcon(
                            exercise = item.exercise,
                            size = 38.dp,
                            modifier = Modifier.clickable(onClick = onOpenPreview)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenHistory)
                        ) {
                            Text(
                                text = item.exercise.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${item.exercise.equipment.displayName} • Rest ${Formatters.formatRestSeconds(item.restSeconds)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.clickable { showRestDialog = true }
                                )
                                if (isUnilateral) {
                                    TagChip(text = "L+R", color = DropSetPurple)
                                }
                                if (item.exercise.usesBodyweight) {
                                    val effBw = userBodyweightKg * item.exercise.bodyweightFactor
                                    TagChip(
                                        text = "+${Formatters.formatWeight(effBw, unit)} BW",
                                        color = EmeraldGreen
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenSwapDialog,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.SwapHoriz,
                                contentDescription = "Swap / Backup exercises",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showMenu = true },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Exercise options")
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Exercise History") },
                                    leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        onOpenHistory()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Generate Warmup Sets") },
                                    leadingIcon = { Icon(Icons.Default.FitnessCenter, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        onGenerateWarmups()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Setup Cluster Sets") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Repeat,
                                            contentDescription = null,
                                            tint = ClusterCyan
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        showClusterProgramDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (pinnedNote.isNotBlank()) "Edit Pinned Gym Note" else "Pin Machine / Gym Note") },
                                    leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        onEditPinnedNote()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Swap / Edit Backups") },
                                    leadingIcon = { Icon(Icons.Default.SwapHoriz, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        onOpenSwapDialog()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Rest Timer (${Formatters.formatRestSeconds(item.restSeconds)})") },
                                    leadingIcon = { Icon(Icons.Default.Timer, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        showRestDialog = true
                                    }
                                )
                                if (canMoveUp) {
                                    DropdownMenuItem(
                                        text = { Text("Move Up") },
                                        leadingIcon = { Icon(Icons.Default.ArrowUpward, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            onMoveUp()
                                        }
                                    )
                                }
                                if (canMoveDown) {
                                    DropdownMenuItem(
                                        text = { Text("Move Down") },
                                        leadingIcon = { Icon(Icons.Default.ArrowDownward, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            onMoveDown()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Remove Exercise", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        onRemove()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Quick Backup Swap Strip when a backup is configured
            if (primaryBackup != null) {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .clickable(onClick = onSwipeSwap)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "⇄ Swipe header or tap to swap → ${primaryBackup.name}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Pinned Gym/Machine Note Banner
            if (pinnedNote.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(WarmupAmber.copy(alpha = 0.14f))
                        .clickable(onClick = onEditPinnedNote)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = null,
                        tint = WarmupAmber,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${gymName.trim().ifEmpty { "Pinned" }}: $pinnedNote",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Optional Exercise Note Input
            BasicTextField(
                value = item.notes,
                onValueChange = onUpdateNotes,
                textStyle = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                decorationBox = { inner ->
                    if (item.notes.isEmpty()) {
                        Text(
                            text = "Add exercise notes...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                        )
                    }
                    inner()
                }
            )

            // Live PR Targets & Live Earned Set Badges
            val bwAddKg = if (item.exercise.usesBodyweight) userBodyweightKg * item.exercise.bodyweightFactor else 0.0
            val liveBadgesBySetId = LinkedHashMap<String, List<PrAchievementType>>()
            var runningLoad = prTargets.bestLoadKg
            var runningE1Rm = prTargets.bestE1RmKg
            var runningSetVol = prTargets.bestSetVolumeKg
            var liveSessionVol = 0.0
            var beatenMaxLoad = false
            var beatenE1Rm = false
            var beatenSetVol = false

            if (prTargets.hasHistory) {
                for (s in item.sets) {
                    if (!s.isCompleted || s.setType == SetType.WARMUP) continue
                    val addedKg = Formatters.displayToKg(s.weightText.toDoubleOrNull() ?: 0.0, unit).coerceAtLeast(0.0)
                    val loadKg = addedKg + bwAddKg
                    val totalReps = if (isUnilateral) {
                        (s.leftRepsText.toIntOrNull() ?: 0) + (s.rightRepsText.toIntOrNull() ?: 0)
                    } else {
                        s.repsText.toIntOrNull() ?: 0
                    }
                    val perSideReps = if (isUnilateral) {
                        maxOf(s.leftRepsText.toIntOrNull() ?: 0, s.rightRepsText.toIntOrNull() ?: 0)
                    } else {
                        s.repsText.toIntOrNull() ?: 0
                    }
                    if (loadKg <= 0.0 || perSideReps <= 0 || totalReps <= 0) continue

                    val e1rm = Formatters.estimateOneRepMax(loadKg, perSideReps)
                    val setVol = loadKg * totalReps
                    liveSessionVol += setVol

                    val earned = mutableListOf<PrAchievementType>()
                    if (loadKg > runningLoad + 1e-4) {
                        runningLoad = loadKg
                        beatenMaxLoad = true
                        earned.add(PrAchievementType.MAX_LOAD)
                    }
                    if (e1rm > runningE1Rm + 1e-4) {
                        runningE1Rm = e1rm
                        beatenE1Rm = true
                        earned.add(PrAchievementType.EST_1RM)
                    }
                    if (setVol > runningSetVol + 1e-4) {
                        runningSetVol = setVol
                        beatenSetVol = true
                        earned.add(PrAchievementType.BEST_SET_VOLUME)
                    }
                    if (earned.isNotEmpty()) {
                        liveBadgesBySetId[s.localId] = earned
                    }
                }
            }
            val beatenSessionVol = prTargets.hasHistory &&
                prTargets.bestSessionVolumeKg > 0.0 &&
                liveSessionVol > prTargets.bestSessionVolumeKg + 1e-4

            if (prTargets.hasHistory) {
                val refSet = item.sets.firstOrNull { !it.isCompleted && it.setType != SetType.WARMUP }
                    ?: item.sets.firstOrNull { it.setType != SetType.WARMUP }
                val refAddedKg = refSet?.weightText?.toDoubleOrNull()?.let { Formatters.displayToKg(it, unit) } ?: 0.0
                val refLoadKg = (refAddedKg + bwAddKg).takeIf { it > 0.0 } ?: prTargets.bestLoadKg
                val e1rmReps = AnalyticsEngine.repsNeededForE1RmPr(refLoadKg, prTargets.bestE1RmKg)
                val setVolReps = AnalyticsEngine.repsNeededForSetVolPr(refLoadKg, prTargets.bestSetVolumeKg)

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (beatenMaxLoad) {
                        PrBadge(text = "Max Load PR!", color = GoldPr)
                    } else if (prTargets.bestLoadKg > 0.0) {
                        TagChip(text = "Max > ${Formatters.formatWeight(prTargets.bestLoadKg, unit)}", color = GoldPr)
                    }
                    if (beatenE1Rm) {
                        PrBadge(text = "1RM PR!", color = BrandBlue)
                    } else if (e1rmReps != null) {
                        TagChip(text = "1RM: $e1rmReps reps", color = BrandBlue)
                    }
                    if (beatenSetVol) {
                        PrBadge(text = "Set Vol PR!", color = DropSetPurple)
                    } else if (setVolReps != null) {
                        TagChip(text = "Set Vol: $setVolReps reps", color = DropSetPurple)
                    }
                    if (beatenSessionVol) {
                        PrBadge(text = "Sess Vol PR!", color = EmeraldGreen)
                    } else if (prTargets.bestSessionVolumeKg > 0.0) {
                        val remainingKg = (prTargets.bestSessionVolumeKg - liveSessionVol).coerceAtLeast(0.0)
                        TagChip(text = "Sess: ${Formatters.formatWeight(remainingKg, unit)} left", color = EmeraldGreen)
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Column Headers
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "SET",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(32.dp),
                    textAlign = TextAlign.Center
                )
                Text(
                    if (item.exercise.usesBodyweight) "+${unit.label.uppercase()}" else unit.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1.1f),
                    textAlign = TextAlign.Center
                )
                if (isUnilateral) {
                    Text(
                        "L",
                        style = MaterialTheme.typography.labelSmall,
                        color = DropSetPurple,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(0.85f),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        "R",
                        style = MaterialTheme.typography.labelSmall,
                        color = DropSetPurple,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(0.85f),
                        textAlign = TextAlign.Center
                    )
                } else {
                    Text(
                        "REPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1.1f),
                        textAlign = TextAlign.Center
                    )
                }
                Text(
                    "RPE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(0.75f),
                    textAlign = TextAlign.Center
                )
                Box(modifier = Modifier.width(34.dp))
                Box(modifier = Modifier.width(20.dp))
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(6.dp))

            var workingCounter = 0
            item.sets.forEach { set ->
                if (set.setType != SetType.WARMUP) workingCounter++

                ActiveSetRow(
                    set = set,
                    displayNumber = workingCounter.coerceAtLeast(1),
                    isUnilateral = isUnilateral,
                    canDelete = item.sets.size > 1,
                    onCycleType = { onCycleSetType(set.localId) },
                    onWeightChange = { onUpdateWeight(set.localId, it) },
                    onRepsChange = { onUpdateReps(set.localId, it) },
                    onLeftRepsChange = { onUpdateLeftReps(set.localId, it) },
                    onRightRepsChange = { onUpdateRightReps(set.localId, it) },
                    onRpeChange = { onUpdateRpe(set.localId, it) },
                    onToggleComplete = { onToggleCompleted(set.localId) },
                    onDelete = { onRemoveSet(set.localId) }
                )
                if (set.setType == SetType.CLUSTER) {
                    ClusterSetStrip(
                        set = set,
                        interSetRestSeconds = item.restSeconds,
                        onCompleteNextMini = { onCompleteClusterMiniSet(set.localId) },
                        onUndoLastMini = { onUndoClusterMiniSet(set.localId) },
                        onAddExtraSlot = { onAddClusterMiniSlot(set.localId) },
                        onRemoveSlot = { onRemoveClusterMiniSlot(set.localId) },
                        onOpenConfig = { editingClusterSet = set }
                    )
                }
                val liveBadges = liveBadgesBySetId[set.localId].orEmpty()
                if (liveBadges.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 38.dp, top = 2.dp),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        AchievementBadgesRow(liveBadges)
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            FilledTonalButton(
                onClick = onAddSet,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Set", style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    if (showRestDialog) {
        RestTimerWheelDialog(
            initialSeconds = item.restSeconds,
            title = "Auto Rest Timer",
            confirmLabel = "Set Rest",
            onDismiss = { showRestDialog = false },
            onConfirm = { sec ->
                onUpdateRestSeconds(sec)
                showRestDialog = false
            }
        )
    }

    if (showClusterProgramDialog) {
        ClusterProgramDialog(
            exerciseName = item.exercise.name,
            onDismiss = { showClusterProgramDialog = false },
            onConfirm = { sets, mini, reps, intra, inter ->
                onSetupClusterSets(sets, mini, reps, intra, inter)
                showClusterProgramDialog = false
            }
        )
    }

    editingClusterSet?.let { targetSet ->
        ClusterSetConfigDialog(
            set = targetSet,
            onDismiss = { editingClusterSet = null },
            onConfirm = { target, reps, intra, applyAll ->
                onUpdateClusterConfig(targetSet.localId, target, reps, intra, applyAll)
                editingClusterSet = null
            }
        )
    }
}

@Composable
private fun ClusterSetStrip(
    set: ActiveSetUi,
    interSetRestSeconds: Int,
    onCompleteNextMini: () -> Unit,
    onUndoLastMini: () -> Unit,
    onAddExtraSlot: () -> Unit,
    onRemoveSlot: () -> Unit,
    onOpenConfig: () -> Unit
) {
    val completed = set.clusterCompletedReps
    val totalSlots = maxOf(set.clusterTargetMiniSets, completed.size)
    val nextIdx = completed.size
    val canRemove = set.clusterTargetMiniSets > maxOf(2, completed.size)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        shape = RoundedCornerShape(10.dp),
        color = ClusterCyan.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, ClusterCyan.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Pinned left under SET column
                Box(
                    modifier = Modifier
                        .size(width = 30.dp, height = 28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(
                                alpha = if (canRemove) 0.7f else 0.35f
                            )
                        )
                        .then(if (canRemove) Modifier.clickable(onClick = onRemoveSlot) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "−",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (canRemove) ClusterCyan else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    )
                }

                // Scrollable middle rep pills + "+"
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (idx in 0 until totalSlots) {
                        val isDone = idx < completed.size
                        val isNext = idx == nextIdx && !set.isCompleted
                        val isLastDone = isDone && idx == completed.lastIndex

                        val bg = when {
                            isDone -> EmeraldGreen
                            isNext -> ClusterCyan
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        val fg = when {
                            isDone || isNext -> MaterialTheme.colorScheme.onPrimary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val label = when {
                            isDone -> "✓${completed[idx]}"
                            isNext -> "+${set.clusterRepsPerMini}"
                            else -> "${set.clusterRepsPerMini}"
                        }

                        Box(
                            modifier = Modifier
                                .height(28.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(bg)
                                .clickable {
                                    if (isLastDone) {
                                        onUndoLastMini()
                                    } else if (!isDone && !set.isCompleted) {
                                        onCompleteNextMini()
                                    }
                                }
                                .padding(horizontal = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = fg
                            )
                        }
                    }

                    if (set.clusterTargetMiniSets < 10) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                .clickable(onClick = onAddExtraSlot),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "+",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = ClusterCyan
                            )
                        }
                    }
                }

                // Pinned right: Cluster settings menu chip (always visible)
                Box(
                    modifier = Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(ClusterCyan.copy(alpha = 0.16f))
                        .clickable(onClick = onOpenConfig)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${set.clusterIntraRestSeconds}s • ${set.clusterTargetMiniSets}×${set.clusterRepsPerMini}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ClusterCyan,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (completed.isNotEmpty() && !set.isCompleted) {
                Text(
                    text = "${completed.size}/${set.clusterTargetMiniSets} done • Tap ✓ to finish early & start ${Formatters.formatRestSeconds(interSetRestSeconds)} rest",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun ClusterProgramDialog(
    exerciseName: String,
    onDismiss: () -> Unit,
    onConfirm: (setCount: Int, miniSets: Int, repsPerMini: Int, intraRestSec: Int, interRestSec: Int) -> Unit
) {
    var setCount by remember { mutableIntStateOf(4) }
    var miniSets by remember { mutableIntStateOf(4) }
    var repsPerMini by remember { mutableIntStateOf(1) }
    var intraRestSec by remember { mutableIntStateOf(30) }
    var interRestSec by remember { mutableIntStateOf(240) }

    val patternPreview = List(miniSets) { repsPerMini }.joinToString("+")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Setup Cluster Sets", fontWeight = FontWeight.Bold)
                Text(
                    text = exerciseName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ClusterStepperRow(
                    label = "Cluster Sets",
                    valueText = setCount.toString(),
                    onDecrement = { setCount = (setCount - 1).coerceAtLeast(1) },
                    onIncrement = { setCount = (setCount + 1).coerceAtMost(10) }
                )
                ClusterStepperRow(
                    label = "Mini-Sets per Set",
                    valueText = miniSets.toString(),
                    onDecrement = { miniSets = (miniSets - 1).coerceAtLeast(2) },
                    onIncrement = { miniSets = (miniSets + 1).coerceAtMost(10) }
                )
                ClusterStepperRow(
                    label = "Reps per Mini-Set",
                    valueText = repsPerMini.toString(),
                    onDecrement = { repsPerMini = (repsPerMini - 1).coerceAtLeast(1) },
                    onIncrement = { repsPerMini = (repsPerMini + 1).coerceAtMost(20) }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                ClusterStepperRow(
                    label = "Intra-Set Rest",
                    valueText = "${intraRestSec}s",
                    onDecrement = { intraRestSec = (intraRestSec - 5).coerceAtLeast(5) },
                    onIncrement = { intraRestSec = (intraRestSec + 5).coerceAtMost(180) }
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(15, 20, 30, 45, 60).forEach { sec ->
                        val selected = intraRestSec == sec
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) ClusterCyan.copy(alpha = 0.22f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { intraRestSec = sec }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "${sec}s",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) ClusterCyan else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                ClusterStepperRow(
                    label = "Rest Between Sets",
                    valueText = Formatters.formatRestSeconds(interRestSec),
                    onDecrement = { interRestSec = (interRestSec - 30).coerceAtLeast(30) },
                    onIncrement = { interRestSec = (interRestSec + 30).coerceAtMost(600) }
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(120, 180, 240, 300).forEach { sec ->
                        val selected = interRestSec == sec
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) ClusterCyan.copy(alpha = 0.22f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { interRestSec = sec }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = Formatters.formatRestSeconds(sec),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) ClusterCyan else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ClusterCyan.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "$setCount cluster sets • $patternPreview (${intraRestSec}s intra) • ${Formatters.formatRestSeconds(interRestSec)} between sets",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ClusterCyan,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(setCount, miniSets, repsPerMini, intraRestSec, interRestSec) },
                colors = ButtonDefaults.buttonColors(containerColor = ClusterCyan)
            ) {
                Text("Create Sets", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ClusterSetConfigDialog(
    set: ActiveSetUi,
    onDismiss: () -> Unit,
    onConfirm: (targetMiniSets: Int, repsPerMini: Int, intraRestSec: Int, applyAll: Boolean) -> Unit
) {
    var targetMiniSets by remember(set.localId) { mutableIntStateOf(set.clusterTargetMiniSets) }
    var repsPerMini by remember(set.localId) { mutableIntStateOf(set.clusterRepsPerMini) }
    var intraRestSec by remember(set.localId) { mutableIntStateOf(set.clusterIntraRestSeconds) }
    var applyAll by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cluster Set Settings", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ClusterStepperRow(
                    label = "Mini-Sets",
                    valueText = targetMiniSets.toString(),
                    onDecrement = { targetMiniSets = (targetMiniSets - 1).coerceAtLeast(2) },
                    onIncrement = { targetMiniSets = (targetMiniSets + 1).coerceAtMost(10) }
                )
                ClusterStepperRow(
                    label = "Reps per Mini-Set",
                    valueText = repsPerMini.toString(),
                    onDecrement = { repsPerMini = (repsPerMini - 1).coerceAtLeast(1) },
                    onIncrement = { repsPerMini = (repsPerMini + 1).coerceAtMost(20) }
                )
                ClusterStepperRow(
                    label = "Intra-Set Rest",
                    valueText = "${intraRestSec}s",
                    onDecrement = { intraRestSec = (intraRestSec - 5).coerceAtLeast(5) },
                    onIncrement = { intraRestSec = (intraRestSec + 5).coerceAtMost(180) }
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { applyAll = !applyAll }
                ) {
                    Checkbox(
                        checked = applyAll,
                        onCheckedChange = { applyAll = it }
                    )
                    Text(
                        text = "Apply to all uncompleted cluster sets",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(targetMiniSets, repsPerMini, intraRestSec, applyAll) },
                colors = ButtonDefaults.buttonColors(containerColor = ClusterCyan)
            ) {
                Text("Apply", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun ClusterStepperRow(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(onClick = onDecrement),
                contentAlignment = Alignment.Center
            ) {
                Text("−", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(46.dp),
                textAlign = TextAlign.Center
            )
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(onClick = onIncrement),
                contentAlignment = Alignment.Center
            ) {
                Text("+", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ActiveSetRow(
    set: ActiveSetUi,
    displayNumber: Int,
    isUnilateral: Boolean,
    canDelete: Boolean,
    onCycleType: () -> Unit,
    onWeightChange: (String) -> Unit,
    onRepsChange: (String) -> Unit,
    onLeftRepsChange: (String) -> Unit,
    onRightRepsChange: (String) -> Unit,
    onRpeChange: (String) -> Unit,
    onToggleComplete: () -> Unit,
    onDelete: () -> Unit
) {
    val rowBg = if (set.isCompleted) {
        EmeraldGreen.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(rowBg)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SetTypePill(
            setType = set.setType,
            displayIndex = displayNumber,
            onClick = onCycleType
        )

        CompactNumberField(
            value = set.weightText,
            onValueChange = onWeightChange,
            placeholder = "0",
            keyboardType = KeyboardType.Decimal,
            modifier = Modifier.weight(1.1f)
        )

        if (isUnilateral) {
            CompactNumberField(
                value = set.leftRepsText,
                onValueChange = onLeftRepsChange,
                placeholder = "L",
                keyboardType = KeyboardType.Number,
                modifier = Modifier.weight(0.85f)
            )
            CompactNumberField(
                value = set.rightRepsText,
                onValueChange = onRightRepsChange,
                placeholder = "R",
                keyboardType = KeyboardType.Number,
                modifier = Modifier.weight(0.85f)
            )
        } else {
            CompactNumberField(
                value = set.repsText,
                onValueChange = onRepsChange,
                placeholder = "0",
                keyboardType = KeyboardType.Number,
                modifier = Modifier.weight(1.1f)
            )
        }

        CompactNumberField(
            value = set.rpeText,
            onValueChange = onRpeChange,
            placeholder = "—",
            keyboardType = KeyboardType.Decimal,
            modifier = Modifier.weight(0.75f)
        )

        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (set.isCompleted) EmeraldGreen else MaterialTheme.colorScheme.surfaceVariant
                )
                .clickable(onClick = onToggleComplete),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Complete set",
                tint = if (set.isCompleted) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(18.dp)
            )
        }

        Box(
            modifier = Modifier.width(20.dp),
            contentAlignment = Alignment.Center
        ) {
            if (canDelete && !set.isCompleted) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Delete set",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier
                        .size(16.dp)
                        .clickable(onClick = onDelete)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CompactNumberField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType,
    modifier: Modifier = Modifier
) {
    var tfv by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    var wasFocused by remember { mutableStateOf(false) }
    var selectAllGuardUntilMs by remember { mutableLongStateOf(0L) }
    val interactionSource = remember { MutableInteractionSource() }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()

    fun selectAllNow() {
        if (tfv.text.isNotEmpty()) {
            selectAllGuardUntilMs = System.currentTimeMillis() + 350L
            tfv = tfv.copy(selection = TextRange(0, tfv.text.length), composition = null)
        }
    }

    // Re-tapping an already-focused cell also selects the full number
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release) {
                selectAllNow()
            }
        }
    }

    // Sync external value updates
    LaunchedEffect(value) {
        if (tfv.text != value) {
            tfv = TextFieldValue(
                text = value,
                selection = if (wasFocused) TextRange(0, value.length) else TextRange(value.length)
            )
        }
    }

    Box(
        modifier = modifier
            .height(38.dp)
            .bringIntoViewRequester(bringIntoViewRequester)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        BasicTextField(
            value = tfv,
            interactionSource = interactionSource,
            onValueChange = { updated ->
                if (updated.text != tfv.text) {
                    selectAllGuardUntilMs = 0L
                    tfv = updated
                    if (updated.text != value) {
                        onValueChange(updated.text)
                    }
                } else if (System.currentTimeMillis() <= selectAllGuardUntilMs && updated.text.isNotEmpty()) {
                    // Prevent pointer tap-up from collapsing the select-all right after focus
                    tfv = updated.copy(selection = TextRange(0, updated.text.length), composition = null)
                } else {
                    tfv = updated
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 3.dp)
                .onFocusChanged { focusState ->
                    if (focusState.isFocused && !wasFocused) {
                        selectAllNow()
                        scope.launch {
                            delay(45L)
                            if (System.currentTimeMillis() <= selectAllGuardUntilMs &&
                                tfv.text.isNotEmpty() &&
                                tfv.selection.collapsed
                            ) {
                                tfv = tfv.copy(selection = TextRange(0, tfv.text.length), composition = null)
                            }
                            delay(180L)
                            bringIntoViewRequester.bringIntoView()
                        }
                    } else if (!focusState.isFocused) {
                        selectAllGuardUntilMs = 0L
                    }
                    wasFocused = focusState.isFocused
                },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                    if (tfv.text.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            textAlign = TextAlign.Center
                        )
                    }
                    inner()
                }
            }
        )
    }
}

@Composable
fun MinimizedWorkoutBar(
    state: ActiveWorkoutUiState,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onExpand),
        color = MaterialTheme.colorScheme.primary,
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (state.restTimer.isRunning) {
                        "Rest: ${Formatters.formatRestSeconds(state.restTimer.remainingSeconds)} • ${state.completedSetCount()} sets"
                    } else {
                        "${Formatters.formatElapsedClock(state.elapsedMillis)} • ${state.completedSetCount()} sets done"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                )
            }
            Text(
                text = "RESUME",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onPrimary
            )
        }
    }
}

@Composable
fun WorkoutSavedSummaryDialog(
    summary: SavedWorkoutSummary,
    unit: WeightUnit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.EmojiEvents,
                contentDescription = null,
                tint = GoldPr,
                modifier = Modifier.size(40.dp)
            )
        },
        title = {
            Text(
                text = "Workout Complete!",
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = summary.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SummaryRow("Duration", Formatters.formatDurationMillis(summary.durationMillis))
                SummaryRow("Total Volume", Formatters.formatVolume(summary.totalVolumeKg, unit))
                SummaryRow("Completed Sets", summary.totalSets.toString())
                if (summary.prCount > 0) {
                    SummaryRow("New Achievements", "${summary.prCount} PR!", highlight = true)
                }
                if (summary.achievementCounts.isNotEmpty()) {
                    WorkoutAchievementSummaryRow(summary.achievementCounts)
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Awesome")
            }
        }
    )
}

@Composable
private fun SummaryRow(label: String, value: String, highlight: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = if (highlight) GoldPr else MaterialTheme.colorScheme.onSurface
        )
    }
}
