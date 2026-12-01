package com.ironlog.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.ironlog.app.data.local.entity.BodyMeasurementEntity
import com.ironlog.app.data.local.entity.RoutineWithExercises
import com.ironlog.app.data.local.entity.WorkoutWithDetails
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.AnalyticsEngine
import com.ironlog.app.domain.ChartPoint
import com.ironlog.app.domain.PrAchievementType
import com.ironlog.app.ui.components.EmptyStateView
import com.ironlog.app.ui.components.GymFilterBar
import com.ironlog.app.ui.components.LineTrendChart
import com.ironlog.app.ui.components.MetricCard
import com.ironlog.app.ui.components.MetricColorFilterChip
import com.ironlog.app.ui.components.MuscleDistributionList
import com.ironlog.app.ui.theme.EmeraldGreen
import com.ironlog.app.ui.theme.GoldPr
import com.ironlog.app.ui.theme.WarmupAmber
import com.ironlog.app.ui.theme.accentColor
import com.ironlog.app.util.ChartAiExportSource
import com.ironlog.app.util.Formatters

@Composable
fun ProgressScreen(
    workouts: List<WorkoutWithDetails>,
    routines: List<RoutineWithExercises> = emptyList(),
    bodyMeasurements: List<BodyMeasurementEntity>,
    availableGyms: List<String>,
    unit: WeightUnit,
    userBodyweightKg: Double,
    onExerciseClick: (Long) -> Unit,
    onAddMeasurement: (
        weight: Double?,
        bodyFat: Double?,
        chest: Double?,
        waist: Double?,
        arms: Double?,
        thighs: Double?,
        notes: String
    ) -> Unit,
    onDeleteMeasurement: (BodyMeasurementEntity) -> Unit,
    onImportMeasurementsCsv: suspend (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddMeasurementDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalStateException("Unable to read CSV")
                }
                onImportMeasurementsCsv(text)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
            Text(
                text = "Progress",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold
            )
        }

        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Analytics", fontWeight = FontWeight.SemiBold) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Body Log", fontWeight = FontWeight.SemiBold) }
            )
        }

        if (selectedTab == 0) {
            AnalyticsTabContent(
                workouts = workouts,
                routines = routines,
                availableGyms = availableGyms,
                unit = unit,
                userBodyweightKg = userBodyweightKg,
                onExerciseClick = onExerciseClick
            )
        } else {
            BodyMeasurementsTabContent(
                measurements = bodyMeasurements,
                unit = unit,
                onOpenAddDialog = { showAddMeasurementDialog = true },
                onImportCsv = { importLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/*", "*/*")) },
                onDelete = onDeleteMeasurement
            )
        }
    }

    if (showAddMeasurementDialog) {
        AddMeasurementDialog(
            unit = unit,
            onDismiss = { showAddMeasurementDialog = false },
            onSave = { w, bf, chest, waist, arms, thighs, notes ->
                onAddMeasurement(w, bf, chest, waist, arms, thighs, notes)
                showAddMeasurementDialog = false
            }
        )
    }
}

@Composable
private fun AnalyticsTabContent(
    workouts: List<WorkoutWithDetails>,
    routines: List<RoutineWithExercises>,
    availableGyms: List<String>,
    unit: WeightUnit,
    userBodyweightKg: Double,
    onExerciseClick: (Long) -> Unit
) {
    var selectedGyms by remember { mutableStateOf<Set<String>>(emptySet()) }
    val filteredWorkouts = remember(workouts, selectedGyms) {
        AnalyticsEngine.filterWorkoutsByGyms(workouts, selectedGyms)
    }

    val stats = remember(filteredWorkouts) { AnalyticsEngine.computeOverviewStats(filteredWorkouts) }
    val availableRoutines = remember(filteredWorkouts, routines) {
        AnalyticsEngine.availableRoutineNames(filteredWorkouts, routines)
    }
    var selectedRoutine by remember(availableRoutines) {
        mutableStateOf(availableRoutines.firstOrNull())
    }
    val sessionVolPoints = remember(filteredWorkouts, selectedRoutine, routines, unit) {
        AnalyticsEngine.computeRoutineSessionVolumeSeries(filteredWorkouts, selectedRoutine, routines).map { pt ->
            pt.copy(value = Formatters.kgToDisplay(pt.value.toDouble(), unit).toFloat())
        }
    }
    val muscleDist = remember(filteredWorkouts) {
        AnalyticsEngine.computeWeeklyMuscleDistribution(filteredWorkouts)
    }
    val prs = remember(filteredWorkouts, userBodyweightKg) {
        AnalyticsEngine.computeExercisePrRecords(filteredWorkouts, userBodyweightKg)
    }

    val achievements = remember(filteredWorkouts, userBodyweightKg) {
        AnalyticsEngine.computeAchievements(filteredWorkouts, userBodyweightKg)
    }
    val totalAchievements = remember(achievements, filteredWorkouts) {
        filteredWorkouts.sumOf { achievements.totalCountForWorkout(it.workout.id) }
            .takeIf { it > 0 } ?: stats.totalPrs
    }
    var prMetric by remember { mutableStateOf(PrAchievementType.EST_1RM) }
    val sortedPrs = remember(prs, prMetric) {
        prs.filter { pr ->
            when (prMetric) {
                PrAchievementType.MAX_LOAD -> pr.bestWeightKg > 0.0
                PrAchievementType.EST_1RM -> pr.bestE1RmKg > 0.0
                PrAchievementType.BEST_SET_VOLUME -> pr.bestSetVolumeKg > 0.0
                PrAchievementType.SESSION_VOLUME -> pr.bestSessionVolumeKg > 0.0
            }
        }.sortedByDescending { pr ->
            when (prMetric) {
                PrAchievementType.MAX_LOAD -> pr.bestWeightKg
                PrAchievementType.EST_1RM -> pr.bestE1RmKg
                PrAchievementType.BEST_SET_VOLUME -> pr.bestSetVolumeKg
                PrAchievementType.SESSION_VOLUME -> pr.bestSessionVolumeKg
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (availableGyms.isNotEmpty()) {
            item {
                GymFilterBar(
                    gyms = availableGyms,
                    selectedGyms = selectedGyms,
                    onSelectedGymsChange = { selectedGyms = it }
                )
            }
        }
        // Summary Grid
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(
                    label = "Total Volume",
                    value = Formatters.formatVolume(stats.totalVolumeKg, unit),
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    label = "Total Workouts",
                    value = stats.totalWorkouts.toString(),
                    subtitle = "${stats.totalSets} sets logged",
                    accentColor = EmeraldGreen,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(
                    label = "Current Streak",
                    value = "${stats.currentStreakWeeks} weeks",
                    subtitle = "Best: ${stats.bestStreakWeeks}w",
                    accentColor = WarmupAmber,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    label = "Achievements",
                    value = totalAchievements.toString(),
                    subtitle = "${prs.size} lifts tracked",
                    accentColor = GoldPr,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Session Volume by Routine Chart
        item {
            val sessionVolColor = PrAchievementType.SESSION_VOLUME.accentColor()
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
                        Text(
                            text = "Session Volume by Routine",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${sessionVolPoints.size} ${if (sessionVolPoints.size == 1) "session" else "sessions"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (availableRoutines.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableRoutines.forEach { routineName ->
                                MetricColorFilterChip(
                                    label = routineName,
                                    selected = selectedRoutine.equals(routineName, ignoreCase = true),
                                    color = sessionVolColor,
                                    onClick = { selectedRoutine = routineName }
                                )
                            }
                            if (availableRoutines.size > 1) {
                                MetricColorFilterChip(
                                    label = "All",
                                    selected = selectedRoutine == null,
                                    color = sessionVolColor,
                                    onClick = { selectedRoutine = null }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    LineTrendChart(
                        points = sessionVolPoints,
                        lineColor = sessionVolColor,
                        valueFormatter = { "${Formatters.formatNumber(it)} ${unit.label}" },
                        emptyMessage = "Log workouts to chart per-session volume",
                        chartTitle = "Session Volume • ${selectedRoutine ?: "All Routines"}",
                        chartSubtitle = AnalyticsEngine.formatSelectedGymsLabel(selectedGyms, availableGyms)
                    )
                }
            }
        }

        // Muscle Group Distribution (This Week)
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
                        Text(
                            text = "Muscle Sets (This Week)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Mon–Today",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    MuscleDistributionList(
                        items = muscleDist,
                        emptyMessage = "Log workouts this week to see sets per muscle."
                    )
                }
            }
        }

        // Personal Records Leaderboard
        item {
            Text(
                text = "Personal Records (${prMetric.displayName})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PrAchievementType.entries.forEach { metric ->
                    MetricColorFilterChip(
                        label = metric.displayName,
                        selected = prMetric == metric,
                        color = metric.accentColor(),
                        onClick = { prMetric = metric }
                    )
                }
            }
        }

        if (sortedPrs.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    EmptyStateView(
                        icon = Icons.Default.EmojiEvents,
                        title = "No strength records yet",
                        subtitle = "Log weighted sets to see your top lifts and estimated 1RMs."
                    )
                }
            }
        } else {
            items(sortedPrs.take(15), key = { it.exercise.id }) { pr ->
                val metricValueKg = when (prMetric) {
                    PrAchievementType.MAX_LOAD -> pr.bestWeightKg
                    PrAchievementType.EST_1RM -> pr.bestE1RmKg
                    PrAchievementType.BEST_SET_VOLUME -> pr.bestSetVolumeKg
                    PrAchievementType.SESSION_VOLUME -> pr.bestSessionVolumeKg
                }
                val metricColor = prMetric.accentColor()
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onExerciseClick(pr.exercise.id) },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pr.exercise.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (prMetric == PrAchievementType.BEST_SET_VOLUME && pr.bestSetVolumeReps > 0 && pr.bestSetVolumeLoadKg > 0.0) {
                                    "${Formatters.formatBestSetVolumeBreakdown(pr.bestSetVolumeReps, pr.bestSetVolumeLoadKg, pr.bestSetVolumeKg, unit)} • ${Formatters.formatShortDate(pr.achievedAtMillis)}"
                                } else {
                                    "Best: ${Formatters.formatWeight(pr.bestWeightKg, unit)} × ${pr.bestWeightReps} • ${Formatters.formatShortDate(pr.achievedAtMillis)}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (prMetric == PrAchievementType.BEST_SET_VOLUME || prMetric == PrAchievementType.SESSION_VOLUME) {
                                    Formatters.formatVolume(metricValueKg, unit)
                                } else {
                                    Formatters.formatWeight(metricValueKg, unit)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = metricColor
                            )
                            Text(
                                text = prMetric.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = metricColor.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BodyMeasurementsTabContent(
    measurements: List<BodyMeasurementEntity>,
    unit: WeightUnit,
    onOpenAddDialog: () -> Unit,
    onImportCsv: () -> Unit,
    onDelete: (BodyMeasurementEntity) -> Unit
) {
    val chronologicalWeightLogs = remember(measurements) {
        measurements
            .filter { it.weightKg != null }
            .reversed()
    }
    val weightPoints = remember(chronologicalWeightLogs, unit) {
        chronologicalWeightLogs.map {
            ChartPoint(
                label = Formatters.formatShortDate(it.dateMillis),
                value = Formatters.kgToDisplay(it.weightKg!!, unit).toFloat(),
                timestampMillis = it.dateMillis
            )
        }
    }

    val latest = measurements.firstOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenAddDialog,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Log Entry", fontWeight = FontWeight.SemiBold)
                }
                FilledTonalButton(
                    onClick = onImportCsv,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Import CSV", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (latest != null) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricCard(
                        label = "Latest Weight",
                        value = latest.weightKg?.let { Formatters.formatWeight(it, unit) } ?: "—",
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        label = "Body Fat",
                        value = latest.bodyFatPercent?.let { "${Formatters.formatNumber(it)}%" } ?: "—",
                        accentColor = EmeraldGreen,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Body Weight Trend (${unit.label})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(10.dp))
                    LineTrendChart(
                        points = weightPoints,
                        lineColor = EmeraldGreen,
                        valueFormatter = { "${Formatters.formatNumber(it)} ${unit.label}" },
                        emptyMessage = "Log body weight entries to visualize your trend",
                        chartTitle = "Body Weight Trend (${unit.label})",
                        aiExportSource = ChartAiExportSource.BodyWeightLogs(
                            unit = unit,
                            chronologicalMeasurements = chronologicalWeightLogs
                        )
                    )
                }
            }
        }

        if (measurements.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    EmptyStateView(
                        icon = Icons.Default.MonitorWeight,
                        title = "No body logs yet",
                        subtitle = "Track bodyweight, body fat %, chest, waist, arms, and thighs over time."
                    )
                }
            }
        } else {
            item {
                Text(
                    text = "History (${measurements.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            items(measurements, key = { it.id }) { m ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = Formatters.formatDate(m.dateMillis),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = { onDelete(m) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Delete entry",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(8.dp))

                        val chips = buildList {
                            m.weightKg?.let { add("Weight: ${Formatters.formatWeight(it, unit)}") }
                            m.bodyFatPercent?.let { add("BF: ${Formatters.formatNumber(it)}%") }
                            m.chestCm?.let { add("Chest: ${Formatters.formatLength(it, unit)}") }
                            m.waistCm?.let { add("Waist: ${Formatters.formatLength(it, unit)}") }
                            m.armsCm?.let { add("Arms: ${Formatters.formatLength(it, unit)}") }
                            m.thighsCm?.let { add("Thighs: ${Formatters.formatLength(it, unit)}") }
                        }
                        Text(
                            text = chips.joinToString("  •  "),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (m.notes.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = m.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddMeasurementDialog(
    unit: WeightUnit,
    onDismiss: () -> Unit,
    onSave: (Double?, Double?, Double?, Double?, Double?, Double?, String) -> Unit
) {
    var weight by remember { mutableStateOf("") }
    var bodyFat by remember { mutableStateOf("") }
    var chest by remember { mutableStateOf("") }
    var waist by remember { mutableStateOf("") }
    var arms by remember { mutableStateOf("") }
    var thighs by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    val hasAnyValue = listOf(weight, bodyFat, chest, waist, arms, thighs).any {
        it.toDoubleOrNull() != null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Body Measurements", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalOutlinedField(
                        value = weight,
                        onValueChange = { weight = it },
                        label = "Weight (${unit.label})",
                        modifier = Modifier.weight(1f)
                    )
                    DecimalOutlinedField(
                        value = bodyFat,
                        onValueChange = { bodyFat = it },
                        label = "Body Fat (%)",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalOutlinedField(
                        value = chest,
                        onValueChange = { chest = it },
                        label = "Chest (${unit.lengthLabel})",
                        modifier = Modifier.weight(1f)
                    )
                    DecimalOutlinedField(
                        value = waist,
                        onValueChange = { waist = it },
                        label = "Waist (${unit.lengthLabel})",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalOutlinedField(
                        value = arms,
                        onValueChange = { arms = it },
                        label = "Arms (${unit.lengthLabel})",
                        modifier = Modifier.weight(1f)
                    )
                    DecimalOutlinedField(
                        value = thighs,
                        onValueChange = { thighs = it },
                        label = "Thighs (${unit.lengthLabel})",
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = hasAnyValue,
                onClick = {
                    onSave(
                        weight.toDoubleOrNull(),
                        bodyFat.toDoubleOrNull(),
                        chest.toDoubleOrNull(),
                        waist.toDoubleOrNull(),
                        arms.toDoubleOrNull(),
                        thighs.toDoubleOrNull(),
                        notes
                    )
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun DecimalOutlinedField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onValueChange(v.filter { it.isDigit() || it == '.' }.take(6)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
    )
}
