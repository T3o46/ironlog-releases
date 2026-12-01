package com.ironlog.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ironlog.app.BuildConfig
import com.ironlog.app.data.backup.ExerciseBackupFileInfo
import com.ironlog.app.data.local.entity.WorkoutWithDetails
import com.ironlog.app.data.model.AppThemeMode
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.data.preferences.UserPreferences
import com.ironlog.app.domain.AnalyticsEngine
import com.ironlog.app.ui.components.GymFilterBar
import com.ironlog.app.ui.components.RestTimerWheelDialog
import com.ironlog.app.ui.components.TagChip
import com.ironlog.app.ui.theme.EmeraldGreen
import com.ironlog.app.ui.theme.WarmupAmber
import com.ironlog.app.util.AppUpdater
import com.ironlog.app.util.Formatters
import com.ironlog.app.util.ReleaseInfo
import com.ironlog.app.util.UpdateCheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ProfileScreen(
    workouts: List<WorkoutWithDetails>,
    availableGyms: List<String>,
    preferences: UserPreferences,
    onWorkoutClick: (Long) -> Unit,
    onSetWeightUnit: (WeightUnit) -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetDefaultRest: (Int) -> Unit,
    onSetRestSound: (Boolean) -> Unit,
    onSetRestVibration: (Boolean) -> Unit,
    onSetAdminMode: (Boolean) -> Unit,
    onSetUpdateRepoSlug: (String) -> Unit,
    onRecalculateAllWorkouts: () -> Unit,
    onFixRoundedQuarterWeights: () -> Unit,
    exerciseBackups: List<ExerciseBackupFileInfo> = emptyList(),
    onBackupExercises: () -> Unit = {},
    onReadExerciseBackupJson: suspend (String) -> String = { "" },
    onRestoreExerciseBackup: (String) -> Unit = {},
    onImportExercisesJson: suspend (String) -> Unit = {},
    isCloudSyncing: Boolean = false,
    onSetGithubAdminToken: (String) -> Unit = {},
    onPublishExercisesToCloud: () -> Unit = {},
    onSyncExercisesFromCloud: () -> Unit = {},
    onAddSavedGym: (String) -> Unit,
    onRemoveSavedGym: (String) -> Unit,
    onRescanGymsFromTitles: () -> Unit,
    onBuildJsonBackup: suspend () -> String,
    onRestoreJsonBackup: suspend (String) -> Unit,
    onBuildCsvExport: suspend () -> String,
    onImportHevyCsv: suspend (String, Boolean, String) -> Unit,
    onImportHevyMeasurementsCsv: suspend (String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var displayedMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(LocalDate.now()) }
    var selectedGyms by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDefaultRestWheel by remember { mutableStateOf(false) }
    var pendingHevyCsv by remember { mutableStateOf<String?>(null) }
    var pendingExportExerciseFile by remember { mutableStateOf<String?>(null) }
    var pendingRestoreExerciseFile by remember { mutableStateOf<ExerciseBackupFileInfo?>(null) }
    var showTokenDialog by remember { mutableStateOf(false) }

    val exportExerciseBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val fileName = pendingExportExerciseFile
        pendingExportExerciseFile = null
        if (uri == null || fileName == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = onReadExerciseBackupJson(fileName)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                }
            }.onSuccess {
                onNotify("Exported $fileName!")
            }.onFailure {
                onNotify("Export failed: ${it.message}")
            }
        }
    }

    val importExerciseBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalStateException("Unable to read exercise backup")
                }
                onImportExercisesJson(text)
            }.onFailure {
                onNotify("Import failed: ${it.message}")
            }
        }
    }

    val filteredWorkouts = remember(workouts, selectedGyms) {
        AnalyticsEngine.filterWorkoutsByGyms(workouts, selectedGyms)
    }
    val workoutsByDate = remember(filteredWorkouts) {
        filteredWorkouts.groupBy { Formatters.millisToLocalDate(it.workout.startTimeMillis) }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = onBuildJsonBackup()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                }
            }.onSuccess {
                onNotify("Full JSON backup exported!")
            }.onFailure {
                onNotify("Export failed: ${it.message}")
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalStateException("Unable to read file")
                }
                onRestoreJsonBackup(text)
            }.onFailure {
                onNotify("Restore failed: ${it.message}")
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val csv = onBuildCsvExport()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    }
                }
            }.onSuccess {
                onNotify("Workout history exported as CSV!")
            }.onFailure {
                onNotify("CSV export failed: ${it.message}")
            }
        }
    }

    val importHevyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalStateException("Unable to read CSV file")
                }
                pendingHevyCsv = text
            }.onFailure {
                onNotify("Hevy import failed: ${it.message}")
            }
        }
    }

    val importMeasurementsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalStateException("Unable to read CSV file")
                }
                onImportHevyMeasurementsCsv(text)
            }.onFailure {
                onNotify("Measurements import failed: ${it.message}")
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Profile & Settings",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                if (preferences.isAdminMode) {
                    TagChip(text = "ADMIN", color = WarmupAmber)
                }
            }
        }

        // Interactive Workout Calendar
        if (availableGyms.isNotEmpty()) {
            item {
                GymFilterBar(
                    gyms = availableGyms,
                    selectedGyms = selectedGyms,
                    onSelectedGymsChange = { selectedGyms = it }
                )
            }
        }

        item {
            WorkoutCalendarCard(
                month = displayedMonth,
                selectedDate = selectedDate,
                workoutDates = workoutsByDate.keys,
                onPreviousMonth = { displayedMonth = displayedMonth.minusMonths(1) },
                onNextMonth = { displayedMonth = displayedMonth.plusMonths(1) },
                onSelectDate = { selectedDate = it }
            )
        }

        // Workouts on Selected Calendar Day
        val dayWorkouts = selectedDate?.let { workoutsByDate[it].orEmpty() }.orEmpty()
        if (selectedDate != null && dayWorkouts.isNotEmpty()) {
            item {
                Text(
                    text = "Workouts on ${selectedDate!!.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    dayWorkouts.forEach { detail ->
                        WorkoutFeedCard(
                            detail = detail,
                            unit = preferences.weightUnit,
                            onClick = { onWorkoutClick(detail.workout.id) }
                        )
                    }
                }
            }
        }

        // App Updates (Over-the-Air via GitHub Releases)
        item {
            AppUpdateCard(
                configuredRepo = preferences.updateRepoSlug.ifBlank { AppUpdater.DEFAULT_REPO_SLUG },
                isCloudSyncing = isCloudSyncing,
                onSaveRepo = onSetUpdateRepoSlug,
                onSyncExercises = onSyncExercisesFromCloud,
                onNotify = onNotify
            )
        }

        // My Gyms Card
        item {
            var newGymInput by remember { mutableStateOf("") }
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "My Gyms (${availableGyms.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Add multi-word gym names here if needed, then tap Auto-Tag to match them at the end of your workout titles.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (availableGyms.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            availableGyms.forEach { gym ->
                                val count = workouts.count { it.workout.gymName.equals(gym, ignoreCase = true) }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.LocationOn,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column {
                                            Text(gym, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "$count workouts",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onRemoveSavedGym(gym) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Remove gym",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newGymInput,
                            onValueChange = { newGymInput = it },
                            placeholder = { Text("Add gym name...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            enabled = newGymInput.isNotBlank(),
                            onClick = {
                                onAddSavedGym(newGymInput)
                                newGymInput = ""
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add")
                        }
                    }

                    OutlinedButton(
                        onClick = onRescanGymsFromTitles,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Auto-Tag Gyms from Workout Titles")
                    }
                }
            }
        }

        // Admin Mode Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Admin Mode",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (preferences.isAdminMode) {
                                    TagChip(text = "ACTIVE", color = WarmupAmber)
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Edit muscle rankings, single-arm (L+R) mode, and bodyweight volume factor on any exercise.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = preferences.isAdminMode,
                            onCheckedChange = onSetAdminMode
                        )
                    }

                    if (preferences.isAdminMode) {
                        Spacer(Modifier.height(12.dp))
                        FilledTonalButton(
                            onClick = onRecalculateAllWorkouts,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Recalculate All Workouts (L/R, BW Volume & PRs)")
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onFixRoundedQuarterWeights,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Fix Rounded History Weights (.3 → .25, .8 → .75)")
                        }
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Exercise Database Backups",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Keeps original.json and saves dated updates (exercise update DD.MM.YYYY).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = onBackupExercises,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Backup Exercises")
                            }
                            OutlinedButton(
                                onClick = { importExerciseBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Import JSON")
                            }
                        }
                        if (exerciseBackups.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                exerciseBackups.forEach { snap ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = snap.displayName,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                if (snap.isOriginal) {
                                                    TagChip(text = "ORIGINAL", color = WarmupAmber)
                                                }
                                            }
                                            Text(
                                                text = "${snap.exerciseCount} exercises",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            TextButton(
                                                onClick = {
                                                    pendingExportExerciseFile = snap.fileName
                                                    exportExerciseBackupLauncher.launch(snap.fileName)
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text("Export", style = MaterialTheme.typography.labelMedium)
                                            }
                                            TextButton(
                                                onClick = { pendingRestoreExerciseFile = snap },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text("Restore", style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Publish to GitHub (All Users)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (preferences.githubAdminToken.isNotBlank()) {
                                        "GitHub Token: Saved ✓"
                                    } else {
                                        "GitHub Token: Not set (needed to publish)"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (preferences.githubAdminToken.isNotBlank()) {
                                        EmeraldGreen
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            TextButton(onClick = { showTokenDialog = true }) {
                                Text(if (preferences.githubAdminToken.isNotBlank()) "Change Token" else "Set Token")
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = onPublishExercisesToCloud,
                            enabled = preferences.githubAdminToken.isNotBlank() && !isCloudSyncing,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(if (isCloudSyncing) "Publishing to GitHub..." else "Publish Exercises to GitHub")
                        }
                    }
                }
            }
        }

        // Preferences Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Preferences",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    // Units
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Weight & Measurement Units", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WeightUnit.entries.forEach { u ->
                                FilterChip(
                                    selected = preferences.weightUnit == u,
                                    onClick = { onSetWeightUnit(u) },
                                    label = { Text("${u.label.uppercase()} / ${u.lengthLabel}") }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Theme
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Appearance", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = preferences.themeMode == mode,
                                    onClick = { onSetThemeMode(mode) },
                                    label = { Text(mode.displayName) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Default Rest Timer
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Default Rest Timer",
                            style = MaterialTheme.typography.labelLarge
                        )
                        FilledTonalButton(
                            onClick = { showDefaultRestWheel = true },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = Formatters.formatRestSeconds(preferences.defaultRestSeconds),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Rest Timer Sound", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = preferences.restTimerSound,
                            onCheckedChange = onSetRestSound
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Rest Timer Vibration", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = preferences.restTimerVibration,
                            onCheckedChange = onSetRestVibration
                        )
                    }
                }
            }
        }

        // Data & Backup Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Offline Backup & Export",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Your data stays 100% on your phone. Import your Hevy CSV, export a full JSON backup, or export workouts to CSV.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val dateStamp = LocalDate.now().toString()

                    Button(
                        onClick = { importHevyLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/*", "*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Import Hevy Workouts (CSV)")
                    }

                    FilledTonalButton(
                        onClick = { importMeasurementsLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/*", "*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Import Hevy Measurements (CSV)")
                    }
                    Text(
                        text = "In Hevy: Profile → Settings → Export & Import Data → Export Workouts / Export Measurements. Importing measurements automatically matches your historical bodyweight to every past workout!",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    OutlinedButton(
                        onClick = { exportJsonLauncher.launch("ironlog_backup_$dateStamp.json") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Export Full Backup (JSON)")
                    }

                    OutlinedButton(
                        onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Restore Backup (JSON)")
                    }

                    OutlinedButton(
                        onClick = { exportCsvLauncher.launch("ironlog_workouts_$dateStamp.csv") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Export Workout History (CSV)")
                    }
                }
            }
        }

        item {
            Text(
                text = "Exercise illustrations: Workout Guide by Bryl Lim / Everkinetic (CC BY-SA 4.0)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showDefaultRestWheel) {
        RestTimerWheelDialog(
            initialSeconds = preferences.defaultRestSeconds,
            title = "Default Rest Timer",
            confirmLabel = "Save",
            onDismiss = { showDefaultRestWheel = false },
            onConfirm = { sec ->
                onSetDefaultRest(sec)
                showDefaultRestWheel = false
            }
        )
    }

    if (showTokenDialog) {
        var tokenInput by remember(preferences.githubAdminToken) { mutableStateOf(preferences.githubAdminToken) }
        AlertDialog(
            onDismissRequest = { showTokenDialog = false },
            title = { Text("GitHub Admin Token", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste a GitHub Fine-grained Personal Access Token with Contents: Read & Write permission on ${preferences.updateRepoSlug.ifBlank { AppUpdater.DEFAULT_REPO_SLUG }}. Stored only on your phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text("GitHub Token") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSetGithubAdminToken(tokenInput)
                    showTokenDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (preferences.githubAdminToken.isNotBlank()) {
                        TextButton(onClick = {
                            onSetGithubAdminToken("")
                            showTokenDialog = false
                        }) {
                            Text("Clear", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { showTokenDialog = false }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    pendingRestoreExerciseFile?.let { snap ->
        AlertDialog(
            onDismissRequest = { pendingRestoreExerciseFile = null },
            title = { Text("Restore Exercise Settings?") },
            text = {
                Text("Apply exercise settings from \"${snap.displayName}\" (${snap.exerciseCount} exercises)? Your workouts and routines stay intact.")
            },
            confirmButton = {
                Button(onClick = {
                    onRestoreExerciseBackup(snap.fileName)
                    pendingRestoreExerciseFile = null
                }) {
                    Text("Restore")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreExerciseFile = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingHevyCsv?.let { csvText ->
        var gymNameInput by remember(csvText) { mutableStateOf("") }
        var extractFromTitles by remember(csvText) { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { pendingHevyCsv = null },
            title = { Text("Import Hevy Workouts", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = gymNameInput,
                        onValueChange = { gymNameInput = it },
                        label = {
                            Text(
                                if (extractFromTitles) "Fallback Gym Name (optional)"
                                else "Gym Name for All Workouts (optional)"
                            )
                        },
                        placeholder = { Text("e.g. Gold's Gym, Home Gym") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = if (extractFromTitles) {
                            "Used for workouts that don't have a gym name at the end of their title."
                        } else {
                            "All imported workouts will be tagged under this gym (leave blank for untagged)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (availableGyms.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(availableGyms) { gym ->
                                FilterChip(
                                    selected = gymNameInput.equals(gym, ignoreCase = true),
                                    onClick = {
                                        gymNameInput = if (gymNameInput.equals(gym, ignoreCase = true)) "" else gym
                                    },
                                    label = { Text(gym) }
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { extractFromTitles = !extractFromTitles }
                            .padding(vertical = 4.dp)
                    ) {
                        Checkbox(
                            checked = extractFromTitles,
                            onCheckedChange = { extractFromTitles = it }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Extract gym names from end of workout titles",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Enable if your Hevy titles end with a gym name, e.g. \"Push Day Pulse\".",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val chosenGym = gymNameInput.trim()
                        val shouldExtract = extractFromTitles
                        pendingHevyCsv = null
                        scope.launch {
                            runCatching {
                                onImportHevyCsv(csvText, shouldExtract, chosenGym)
                            }.onFailure { err ->
                                onNotify("Hevy import failed: ${err.message}")
                            }
                        }
                    }
                ) {
                    Text("Import Workouts")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingHevyCsv = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AppUpdateCard(
    configuredRepo: String,
    isCloudSyncing: Boolean,
    onSaveRepo: (String) -> Unit,
    onSyncExercises: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isChecking by remember { mutableStateOf(false) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    var showRepoDialog by remember { mutableStateOf(false) }

    val currentCode = BuildConfig.VERSION_CODE
    val currentName = BuildConfig.VERSION_NAME

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "App Updates",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        TagChip(
                            text = "v$currentName (Build $currentCode)",
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (configuredRepo.isNotBlank()) {
                            "Source: github.com/$configuredRepo"
                        } else {
                            "Connect your GitHub Releases repo to update over 5G or any Wi-Fi."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { showRepoDialog = true }) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Configure update repo",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (statusText != null) {
                Text(
                    text = statusText!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (availableRelease != null) EmeraldGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (availableRelease != null) FontWeight.SemiBold else FontWeight.Normal
                )
            }

            availableRelease?.let { rel ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(EmeraldGreen.copy(alpha = 0.12f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = rel.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldGreen
                        )
                        val sizeLabel = AppUpdater.formatSizeMb(rel.apkSizeBytes)
                        if (sizeLabel.isNotBlank()) {
                            Text(
                                text = sizeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (rel.releaseNotes.isNotBlank()) {
                        Text(
                            text = rel.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (isDownloading) {
                        LinearProgressIndicator(
                            progress = { downloadProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = EmeraldGreen
                        )
                        Text(
                            text = "Downloading... ${(downloadProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Button(
                            onClick = {
                                val cached = downloadedApk?.takeIf { it.exists() }
                                if (cached != null) {
                                    val started = AppUpdater.launchApkInstaller(context, cached)
                                    if (!started) {
                                        onNotify("Allow IronLog to install updates once, then tap Install again.")
                                    }
                                } else {
                                    isDownloading = true
                                    downloadProgress = 0f
                                    scope.launch {
                                        val res = AppUpdater.downloadApk(context, rel.apkDownloadUrl) { p ->
                                            downloadProgress = p
                                        }
                                        isDownloading = false
                                        res.onSuccess { file ->
                                            downloadedApk = file
                                            val started = AppUpdater.launchApkInstaller(context, file)
                                            if (!started) {
                                                onNotify("Allow IronLog to install updates once, then tap Install Update.")
                                            }
                                        }.onFailure { err ->
                                            onNotify("Download failed: ${err.message}")
                                        }
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (downloadedApk?.exists() == true) "Install Update" else "Download & Install",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            FilledTonalButton(
                enabled = !isChecking && !isDownloading,
                onClick = {
                    if (configuredRepo.isBlank()) {
                        showRepoDialog = true
                        return@FilledTonalButton
                    }
                    isChecking = true
                    statusText = "Checking GitHub Releases..."
                    downloadedApk = null
                    scope.launch {
                        val result = AppUpdater.checkLatestRelease(
                            repoSlug = configuredRepo,
                            currentVersionCode = currentCode,
                            currentVersionName = currentName
                        )
                        isChecking = false
                        when (result) {
                            is UpdateCheckResult.UpToDate -> {
                                availableRelease = null
                                statusText = "You're up to date (v${result.currentVersionName}, Build ${result.currentVersionCode})."
                            }
                            is UpdateCheckResult.UpdateAvailable -> {
                                availableRelease = result.release
                                statusText = "New update available: ${result.release.tagName} (Build ${result.release.versionCode})!"
                            }
                            is UpdateCheckResult.Error -> {
                                availableRelease = null
                                statusText = result.message
                            }
                        }
                    }
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isChecking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Checking...")
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (configuredRepo.isBlank()) "Set Up GitHub Repo" else "Check for Updates")
                }
            }

            OutlinedButton(
                enabled = !isCloudSyncing && configuredRepo.isNotBlank(),
                onClick = onSyncExercises,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isCloudSyncing) "Syncing exercises..." else "Sync Latest Exercise Database")
            }
        }
    }

    if (showRepoDialog) {
        var repoInput by remember(configuredRepo) { mutableStateOf(configuredRepo) }
        AlertDialog(
            onDismissRequest = { showRepoDialog = false },
            title = { Text("GitHub Releases Repo", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter your public GitHub releases repo as owner/repo (e.g. yourname/ironlog-releases). Updates work over 5G or any Wi-Fi and keep all your data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = { repoInput = it },
                        label = { Text("owner/repo") },
                        placeholder = { Text("username/ironlog-releases") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = repoInput.isBlank() || AppUpdater.isValidRepoSlug(repoInput),
                    onClick = {
                        onSaveRepo(repoInput)
                        showRepoDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRepoDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun WorkoutCalendarCard(
    month: YearMonth,
    selectedDate: LocalDate?,
    workoutDates: Set<LocalDate>,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit
) {
    val monthFormatter = remember { DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()) }
    val firstDay = month.atDay(1)
    val startOffset = firstDay.dayOfWeek.value - 1
    val daysInMonth = month.lengthOfMonth()
    val today = LocalDate.now()

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPreviousMonth) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                }
                Text(
                    text = month.format(monthFormatter),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onNextMonth) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                    Text(
                        text = d,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            val totalCells = startOffset + daysInMonth
            val rows = (totalCells + 6) / 7

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (r in 0 until rows) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (c in 0 until 7) {
                            val cellIdx = r * 7 + c
                            val dayNum = cellIdx - startOffset + 1
                            if (dayNum in 1..daysInMonth) {
                                val date = month.atDay(dayNum)
                                val hasWorkout = workoutDates.contains(date)
                                val isSelected = selectedDate == date
                                val isToday = date == today

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .padding(2.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                hasWorkout -> MaterialTheme.colorScheme.primary
                                                isSelected -> MaterialTheme.colorScheme.surfaceVariant
                                                else -> MaterialTheme.colorScheme.surface
                                            }
                                        )
                                        .then(
                                            if (isSelected || isToday) {
                                                Modifier.border(
                                                    width = 1.5.dp,
                                                    color = if (isSelected) EmeraldGreen else MaterialTheme.colorScheme.primary,
                                                    shape = CircleShape
                                                )
                                            } else Modifier
                                        )
                                        .clickable { onSelectDate(date) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (hasWorkout || isToday) FontWeight.Bold else FontWeight.Normal,
                                        color = if (hasWorkout) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            } else {
                                Spacer(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
