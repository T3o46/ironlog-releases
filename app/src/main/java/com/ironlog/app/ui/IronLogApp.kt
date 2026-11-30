package com.ironlog.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ironlog.app.domain.AnalyticsEngine
import com.ironlog.app.domain.ExerciseRecommender
import com.ironlog.app.ui.components.SelectGymDialog
import com.ironlog.app.ui.screens.ActiveWorkoutScreen
import com.ironlog.app.ui.screens.ExerciseDetailScreen
import com.ironlog.app.ui.screens.ExercisesScreen
import com.ironlog.app.ui.screens.HomeScreen
import com.ironlog.app.ui.screens.MinimizedWorkoutBar
import com.ironlog.app.ui.screens.ProfileScreen
import com.ironlog.app.ui.screens.ProgressScreen
import com.ironlog.app.ui.screens.RoutineEditorScreen
import com.ironlog.app.ui.screens.WorkoutDetailScreen
import com.ironlog.app.ui.screens.WorkoutSavedSummaryDialog
import com.ironlog.app.ui.screens.WorkoutTabScreen
import com.ironlog.app.ui.theme.IronLogTheme
import com.ironlog.app.ui.viewmodel.IronLogViewModel
import kotlinx.coroutines.launch

private enum class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    HOME("home", "Home", Icons.Default.Home),
    WORKOUT("workout", "Workout", Icons.Default.AddCircle),
    EXERCISES("exercises", "Exercises", Icons.Default.FitnessCenter),
    PROGRESS("progress", "Progress", Icons.AutoMirrored.Filled.ShowChart),
    PROFILE("profile", "Profile", Icons.Default.Person)
}

@Composable
fun IronLogApp(viewModel: IronLogViewModel) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val exercises by viewModel.exercises.collectAsStateWithLifecycle()
    val routines by viewModel.routines.collectAsStateWithLifecycle()
    val workouts by viewModel.workouts.collectAsStateWithLifecycle()
    val bodyMeasurements by viewModel.bodyMeasurements.collectAsStateWithLifecycle()
    val activeWorkout by viewModel.activeWorkout.collectAsStateWithLifecycle()
    val savedSummary by viewModel.savedSummary.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val pendingStart by viewModel.pendingWorkoutStart.collectAsStateWithLifecycle()
    val exerciseBackups by viewModel.exerciseBackups.collectAsStateWithLifecycle()
    val isCloudSyncing by viewModel.isCloudSyncing.collectAsStateWithLifecycle()

    val effectiveBodyweightKg = remember(bodyMeasurements, preferences.userBodyweightKg) {
        bodyMeasurements.firstOrNull { it.weightKg != null }?.weightKg ?: preferences.userBodyweightKg
    }

    val availableGyms = remember(workouts, preferences.savedGyms) {
        AnalyticsEngine.availableGyms(workouts, preferences.savedGyms)
    }

    val recentExerciseUsage = remember(workouts) {
        ExerciseRecommender.computeRecentUsage(workouts)
    }

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    IronLogTheme(themeMode = preferences.themeMode) {
        Box(modifier = Modifier.fillMaxSize()) {
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = navBackStackEntry?.destination?.route
            val showBottomBar = BottomTab.entries.any { it.route == currentRoute }

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (showBottomBar) {
                        Column {
                            if (activeWorkout.isActive && activeWorkout.isMinimized) {
                                MinimizedWorkoutBar(
                                    state = activeWorkout,
                                    onExpand = viewModel::expandWorkout
                                )
                            }
                            NavigationBar {
                                BottomTab.entries.forEach { tab ->
                                    val selected = currentRoute == tab.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(tab.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = tab.icon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label) }
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = BottomTab.HOME.route,
                    modifier = Modifier
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .imePadding()
                ) {
                    composable(BottomTab.HOME.route) {
                        HomeScreen(
                            workouts = workouts,
                            routines = routines,
                            availableGyms = availableGyms,
                            preferences = preferences,
                            hasActiveWorkout = activeWorkout.isActive,
                            onStartEmptyWorkout = viewModel::requestStartEmptyWorkout,
                            onStartRoutine = viewModel::requestStartRoutine,
                            onLogActivity = viewModel::logActivityDay,
                            onWorkoutClick = { id -> navController.navigate("workout_detail/$id") },
                            onResumeActiveWorkout = viewModel::expandWorkout
                        )
                    }

                    composable(BottomTab.WORKOUT.route) {
                        WorkoutTabScreen(
                            routines = routines,
                            hasActiveWorkout = activeWorkout.isActive,
                            onStartEmptyWorkout = viewModel::requestStartEmptyWorkout,
                            onResumeActiveWorkout = viewModel::expandWorkout,
                            onLogActivity = viewModel::logActivityDay,
                            onCreateRoutine = { navController.navigate("routine_editor/0") },
                            onEditRoutine = { id -> navController.navigate("routine_editor/$id") },
                            onStartRoutine = viewModel::requestStartRoutine,
                            onDuplicateRoutine = viewModel::duplicateRoutine,
                            onDeleteRoutine = viewModel::deleteRoutine,
                            onSyncRoutinesFromHistory = viewModel::syncRoutinesFromHistory
                        )
                    }

                    composable(BottomTab.EXERCISES.route) {
                        ExercisesScreen(
                            exercises = exercises,
                            recentExerciseUsage = recentExerciseUsage,
                            isAdminMode = preferences.isAdminMode,
                            onExerciseClick = { id -> navController.navigate("exercise_detail/$id") },
                            onUpdateExerciseAsAdmin = viewModel::updateExerciseAsAdmin,
                            onCreateCustomExercise = { name, m, sec, eq, notes, rest, uni, bw, move ->
                                viewModel.addCustomExercise(
                                    name = name,
                                    muscleGroup = m,
                                    secondaryMuscleGroup = sec,
                                    equipment = eq,
                                    instructions = notes,
                                    defaultRestSeconds = rest,
                                    isUnilateral = uni,
                                    usesBodyweight = bw,
                                    movementType = move
                                )
                            }
                        )
                    }

                    composable(BottomTab.PROGRESS.route) {
                        ProgressScreen(
                            workouts = workouts,
                            routines = routines,
                            bodyMeasurements = bodyMeasurements,
                            availableGyms = availableGyms,
                            unit = preferences.weightUnit,
                            userBodyweightKg = effectiveBodyweightKg,
                            onExerciseClick = { id -> navController.navigate("exercise_detail/$id") },
                            onAddMeasurement = viewModel::addBodyMeasurement,
                            onDeleteMeasurement = viewModel::deleteBodyMeasurement,
                            onImportMeasurementsCsv = { csv -> viewModel.importHevyMeasurementsCsv(csv) }
                        )
                    }

                    composable(BottomTab.PROFILE.route) {
                        ProfileScreen(
                            workouts = workouts,
                            availableGyms = availableGyms,
                            preferences = preferences,
                            onWorkoutClick = { id -> navController.navigate("workout_detail/$id") },
                            onSetWeightUnit = viewModel::setWeightUnit,
                            onSetThemeMode = viewModel::setThemeMode,
                            onSetDefaultRest = viewModel::setDefaultRestSeconds,
                            onSetRestSound = viewModel::setRestTimerSound,
                            onSetRestVibration = viewModel::setRestTimerVibration,
                            onSetAdminMode = viewModel::setAdminMode,
                            onSetUpdateRepoSlug = viewModel::setUpdateRepoSlug,
                            onRecalculateAllWorkouts = viewModel::recalculateAllWorkouts,
                            onFixRoundedQuarterWeights = viewModel::fixRoundedQuarterWeights,
                            exerciseBackups = exerciseBackups,
                            onBackupExercises = viewModel::backupExercisesSnapshot,
                            onReadExerciseBackupJson = viewModel::readExerciseBackupJson,
                            onRestoreExerciseBackup = viewModel::restoreExerciseBackupSnapshot,
                            onImportExercisesJson = { json -> viewModel.importExercisesBackupJson(json) },
                            isCloudSyncing = isCloudSyncing,
                            onSetGithubAdminToken = viewModel::setGithubAdminToken,
                            onPublishExercisesToCloud = viewModel::publishExercisesToCloud,
                            onSyncExercisesFromCloud = { viewModel.syncExercisesFromCloud(silentIfNoNetwork = false) },
                            onAddSavedGym = viewModel::addSavedGym,
                            onRemoveSavedGym = viewModel::removeSavedGym,
                            onRescanGymsFromTitles = viewModel::rescanGymsFromTitles,
                            onBuildJsonBackup = viewModel::buildJsonBackup,
                            onRestoreJsonBackup = { json -> viewModel.restoreJsonBackup(json) },
                            onBuildCsvExport = viewModel::buildCsvExport,
                            onImportHevyCsv = { csv, extractFromTitles, defaultGym ->
                                viewModel.importHevyCsv(csv, extractFromTitles, defaultGym)
                            },
                            onImportHevyMeasurementsCsv = { csv -> viewModel.importHevyMeasurementsCsv(csv) },
                            onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                        )
                    }

                    composable(
                        route = "routine_editor/{routineId}",
                        arguments = listOf(navArgument("routineId") { type = NavType.LongType })
                    ) { backStack ->
                        val routineId = backStack.arguments?.getLong("routineId") ?: 0L
                        val existing = routines.firstOrNull { it.routine.id == routineId }
                        RoutineEditorScreen(
                            existingRoutine = existing,
                            allExercises = exercises,
                            recentExerciseUsage = recentExerciseUsage,
                            unit = preferences.weightUnit,
                            onBack = { navController.popBackStack() },
                            onSave = { id, name, desc, items ->
                                viewModel.saveRoutine(id, name, desc, items) {
                                    navController.popBackStack()
                                }
                            }
                        )
                    }

                    composable(
                        route = "workout_detail/{workoutId}",
                        arguments = listOf(navArgument("workoutId") { type = NavType.LongType })
                    ) { backStack ->
                        val workoutId = backStack.arguments?.getLong("workoutId") ?: 0L
                        val detail = workouts.firstOrNull { it.workout.id == workoutId }
                        WorkoutDetailScreen(
                            detail = detail,
                            allWorkouts = workouts,
                            availableGyms = availableGyms,
                            unit = preferences.weightUnit,
                            userBodyweightKg = effectiveBodyweightKg,
                            onBack = { navController.popBackStack() },
                            onStartAgain = { id ->
                                viewModel.requestStartFromHistory(id)
                                navController.popBackStack()
                            },
                            onSaveAsRoutine = viewModel::saveWorkoutAsRoutine,
                            onUpdateMeta = viewModel::updateWorkoutMeta,
                            onDelete = viewModel::deleteWorkout,
                            onExerciseClick = { exId -> navController.navigate("exercise_detail/$exId") }
                        )
                    }

                    composable(
                        route = "exercise_detail/{exerciseId}",
                        arguments = listOf(navArgument("exerciseId") { type = NavType.LongType })
                    ) { backStack ->
                        val exerciseId = backStack.arguments?.getLong("exerciseId") ?: 0L
                        val exercise = exercises.firstOrNull { it.id == exerciseId }
                        ExerciseDetailScreen(
                            exercise = exercise,
                            workouts = workouts,
                            availableGyms = availableGyms,
                            unit = preferences.weightUnit,
                            userBodyweightKg = effectiveBodyweightKg,
                            isAdminMode = preferences.isAdminMode,
                            pinnedExerciseNotes = preferences.pinnedExerciseNotes,
                            onSavePinnedExerciseNote = viewModel::setPinnedExerciseNote,
                            onBack = { navController.popBackStack() },
                            onUpdateExerciseAsAdmin = viewModel::updateExerciseAsAdmin,
                            onDeleteCustom = viewModel::deleteCustomExercise
                        )
                    }
                }
            }

            if (activeWorkout.isActive && !activeWorkout.isMinimized) {
                val activeRoutine = routines.firstOrNull { it.routine.id == activeWorkout.routineId }
                ActiveWorkoutScreen(
                    state = activeWorkout,
                    allExercises = exercises,
                    recentExerciseUsage = recentExerciseUsage,
                    workouts = workouts,
                    activeRoutine = activeRoutine,
                    pinnedExerciseNotes = preferences.pinnedExerciseNotes,
                    availableGyms = availableGyms,
                    unit = preferences.weightUnit,
                    userBodyweightKg = effectiveBodyweightKg,
                    defaultRestSeconds = preferences.defaultRestSeconds,
                    isAdminMode = preferences.isAdminMode,
                    onUpdateExerciseAsAdmin = viewModel::updateExerciseAsAdmin,
                    onSavePinnedExerciseNote = viewModel::setPinnedExerciseNote,
                    onGenerateWarmups = viewModel::addWarmupSets,
                    onSetupClusterSets = viewModel::addClusterSets,
                    onCompleteClusterMiniSet = viewModel::completeNextClusterMiniSet,
                    onUndoClusterMiniSet = viewModel::undoLastClusterMiniSet,
                    onAddClusterMiniSlot = viewModel::addExtraClusterMiniSlot,
                    onRemoveClusterMiniSlot = viewModel::removeClusterMiniSlot,
                    onUpdateClusterConfig = viewModel::updateClusterConfig,
                    onMinimize = viewModel::minimizeWorkout,
                    onUpdateTitle = viewModel::updateWorkoutTitle,
                    onUpdateNotes = viewModel::updateWorkoutNotes,
                    onUpdateGym = viewModel::updateActiveWorkoutGym,
                    onUpdateWorkoutBodyweight = viewModel::updateActiveWorkoutBodyweightDisplay,
                    onAddExercise = viewModel::addExerciseToActiveWorkout,
                    onSwapExercise = viewModel::swapActiveExercise,
                    onAddBackupExercise = viewModel::addBackupExerciseToActive,
                    onRemoveBackupExercise = viewModel::removeBackupExerciseFromActive,
                    onRemoveExercise = viewModel::removeExerciseFromActiveWorkout,
                    onMoveExercise = viewModel::moveExerciseInActiveWorkout,
                    onUpdateExerciseNotes = viewModel::updateExerciseNotes,
                    onUpdateExerciseRest = viewModel::updateExerciseRestSeconds,
                    onAddSet = viewModel::addSet,
                    onRemoveSet = viewModel::removeSet,
                    onCycleSetType = viewModel::cycleSetType,
                    onUpdateWeight = viewModel::updateSetWeight,
                    onUpdateReps = viewModel::updateSetReps,
                    onUpdateLeftReps = viewModel::updateSetLeftReps,
                    onUpdateRightReps = viewModel::updateSetRightReps,
                    onUpdateRpe = viewModel::updateSetRpe,
                    onToggleSetCompleted = viewModel::toggleSetCompleted,
                    onStartManualRest = viewModel::startRestTimer,
                    onAdjustRest = viewModel::adjustRestTimer,
                    onSkipRest = viewModel::skipRestTimer,
                    onDiscard = viewModel::discardActiveWorkout,
                    onFinish = viewModel::finishActiveWorkout
                )
            }

            if (pendingStart != null) {
                SelectGymDialog(
                    gyms = availableGyms,
                    lastUsedGym = preferences.lastUsedGym,
                    onDismiss = viewModel::cancelPendingWorkoutStart,
                    onSelectGym = viewModel::confirmStartWorkoutWithGym
                )
            }

            savedSummary?.let { summary ->
                WorkoutSavedSummaryDialog(
                    summary = summary,
                    unit = preferences.weightUnit,
                    onDismiss = viewModel::dismissSavedSummary
                )
            }
        }
    }
}
