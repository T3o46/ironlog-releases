package com.ironlog.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutWithDetails
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.data.preferences.UserPreferences
import com.ironlog.app.domain.AnalyticsEngine
import com.ironlog.app.domain.ChartPoint
import com.ironlog.app.domain.PrAchievementType
import com.ironlog.app.ui.components.AchievementBadgesRow
import com.ironlog.app.ui.components.AdminExerciseEditorDialog
import com.ironlog.app.ui.components.EmptyStateView
import com.ironlog.app.ui.components.ExerciseFormAnimationCard
import com.ironlog.app.ui.components.GymBadge
import com.ironlog.app.ui.components.GymFilterBar
import com.ironlog.app.ui.components.LineTrendChart
import com.ironlog.app.ui.components.MetricCard
import com.ironlog.app.ui.components.MetricColorFilterChip
import com.ironlog.app.ui.components.MuscleRankBreakdownCard
import com.ironlog.app.ui.components.PrBadge
import com.ironlog.app.ui.components.SetTypePill
import com.ironlog.app.ui.components.TagChip
import com.ironlog.app.ui.theme.BrandBlue
import com.ironlog.app.ui.theme.ClusterCyan
import com.ironlog.app.ui.theme.DropSetPurple
import com.ironlog.app.ui.theme.EmeraldGreen
import com.ironlog.app.ui.theme.GoldPr
import com.ironlog.app.ui.theme.WarmupAmber
import com.ironlog.app.ui.theme.accentColor
import com.ironlog.app.util.ChartAiExportSource
import com.ironlog.app.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseDetailScreen(
    exercise: ExerciseEntity?,
    workouts: List<WorkoutWithDetails>,
    availableGyms: List<String>,
    unit: WeightUnit,
    userBodyweightKg: Double,
    isAdminMode: Boolean,
    pinnedExerciseNotes: Map<String, String> = emptyMap(),
    onSavePinnedExerciseNote: (Long, String, String) -> Unit = { _, _, _ -> },
    initialTab: Int = 0,
    initialGym: String? = null,
    allowDelete: Boolean = true,
    onBack: () -> Unit,
    onUpdateExerciseAsAdmin: (ExerciseEntity) -> Unit,
    onDeleteCustom: (ExerciseEntity) -> Unit
) {
    if (exercise == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Exercise") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { pad ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad),
                contentAlignment = Alignment.Center
            ) {
                Text("Exercise not found.")
            }
        }
        return
    }

    val allExerciseHistory = remember(exercise.id, workouts, userBodyweightKg) {
        AnalyticsEngine.computeExerciseHistory(exercise.id, workouts, userBodyweightKg)
    }

    val defaultGym = remember(exercise.id, initialGym, allExerciseHistory) {
        val clean = initialGym?.trim().orEmpty()
        if (clean.isNotEmpty() && allExerciseHistory.any { it.gymName.equals(clean, ignoreCase = true) }) {
            clean
        } else {
            null
        }
    }

    var selectedTab by remember(exercise.id, initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var selectedGym by remember(exercise.id, defaultGym) { mutableStateOf<String?>(defaultGym) }
    var historyGraphMetric by remember { mutableIntStateOf(0) } // 0=e1RM, 1=Max Load, 2=Volume
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAdminEditor by remember { mutableStateOf(false) }
    var showPinNoteDialog by remember { mutableStateOf(false) }
    val prefsSnapshot = remember(pinnedExerciseNotes) {
        UserPreferences(pinnedExerciseNotes = pinnedExerciseNotes)
    }

    // Gyms where this specific exercise has been performed (plus any saved gyms)
    val exerciseGyms = remember(allExerciseHistory, availableGyms) {
        val fromHistory = allExerciseHistory.mapNotNull { it.gymName.trim().takeIf { g -> g.isNotEmpty() } }
        val combined = linkedSetOf<String>()
        fromHistory.forEach { g ->
            if (combined.none { it.equals(g, ignoreCase = true) }) combined.add(g)
        }
        availableGyms.forEach { g ->
            if (combined.none { it.equals(g, ignoreCase = true) }) combined.add(g)
        }
        combined.toList()
    }

    val history = remember(allExerciseHistory, selectedGym) {
        if (selectedGym == null) {
            allExerciseHistory
        } else {
            allExerciseHistory.filter { it.gymName.equals(selectedGym, ignoreCase = true) }
        }
    }
    val achievements = remember(workouts, selectedGym, userBodyweightKg) {
        AnalyticsEngine.computeAchievements(
            AnalyticsEngine.filterWorkoutsByGym(workouts, selectedGym),
            userBodyweightKg
        )
    }

    val bestWeightSession = history.maxByOrNull { it.maxWeightKg }
    val bestWeightKg = bestWeightSession?.maxWeightKg ?: 0.0
    val bestE1RmKg = history.maxOfOrNull { it.bestE1RmKg } ?: 0.0
    val bestSetVolSession = history.maxByOrNull { it.bestSetVolumeKg }
    val bestSetVolKg = bestSetVolSession?.bestSetVolumeKg ?: 0.0
    val bestSessionVolKg = history.maxOfOrNull { it.totalVolumeKg } ?: 0.0

    val chronological = remember(history) { history.reversed() }
    val e1rmPoints = remember(chronological, unit, exercise.usesBodyweight) {
        chronological.map {
            ChartPoint(
                label = if (it.workoutId == AnalyticsEngine.LIVE_WORKOUT_ID) "Live" else Formatters.formatShortDate(it.dateMillis),
                value = Formatters.kgToDisplay(it.bestE1RmKg, unit).toFloat(),
                detail = if (exercise.usesBodyweight && it.effectiveBwLoadKg > 0.0 && it.bestE1RmKg > 0.0) {
                    "${Formatters.formatWeight(it.bestE1RmKg, unit)} (${Formatters.formatBodyweightLoadParts(it.effectiveBwLoadKg, it.bestE1RmAddedWeightKg, unit)})"
                } else null,
                timestampMillis = it.dateMillis
            )
        }
    }
    val maxWeightPoints = remember(chronological, unit, exercise.usesBodyweight) {
        chronological.map {
            ChartPoint(
                label = if (it.workoutId == AnalyticsEngine.LIVE_WORKOUT_ID) "Live" else Formatters.formatShortDate(it.dateMillis),
                value = Formatters.kgToDisplay(it.maxWeightKg, unit).toFloat(),
                detail = if (exercise.usesBodyweight && it.effectiveBwLoadKg > 0.0 && it.maxWeightKg > 0.0) {
                    Formatters.formatBodyweightLoadBreakdown(it.effectiveBwLoadKg, it.maxAddedWeightKg, it.maxWeightKg, unit)
                } else null,
                timestampMillis = it.dateMillis
            )
        }
    }
    val bestSetVolumePoints = remember(chronological, unit, exercise.usesBodyweight) {
        chronological.map {
            ChartPoint(
                label = if (it.workoutId == AnalyticsEngine.LIVE_WORKOUT_ID) "Live" else Formatters.formatShortDate(it.dateMillis),
                value = Formatters.kgToDisplay(it.bestSetVolumeKg, unit).toFloat(),
                detail = if (it.bestSetVolumeReps > 0 && it.bestSetVolumeLoadKg > 0.0) {
                    Formatters.formatBestSetVolumeBreakdown(
                        reps = it.bestSetVolumeReps,
                        loadKg = it.bestSetVolumeLoadKg,
                        volumeKg = it.bestSetVolumeKg,
                        unit = unit,
                        bwLoadKg = if (exercise.usesBodyweight) it.effectiveBwLoadKg else 0.0,
                        addedKg = it.bestSetVolumeAddedWeightKg
                    )
                } else null,
                timestampMillis = it.dateMillis
            )
        }
    }
    val volumePoints = remember(chronological, unit, exercise.usesBodyweight) {
        chronological.map {
            ChartPoint(
                label = if (it.workoutId == AnalyticsEngine.LIVE_WORKOUT_ID) "Live" else Formatters.formatShortDate(it.dateMillis),
                value = Formatters.kgToDisplay(it.totalVolumeKg, unit).toFloat(),
                detail = if (exercise.usesBodyweight && it.effectiveBwLoadKg > 0.0 && it.totalVolumeKg > 0.0) {
                    "${Formatters.formatWeight(it.totalVolumeKg, unit)} (${Formatters.formatBodyweightLoadParts(it.effectiveBwLoadKg, it.maxAddedWeightKg, unit)})"
                } else null,
                timestampMillis = it.dateMillis
            )
        }
    }
    val bwOverlayColor = androidx.compose.ui.graphics.Color(0xFF39C5CF)
    val bodyweightPoints = remember(chronological, unit, exercise.usesBodyweight) {
        if (exercise.usesBodyweight && chronological.any { it.bodyweightKg > 0.0 }) {
            chronological.map {
                ChartPoint(
                    label = if (it.workoutId == AnalyticsEngine.LIVE_WORKOUT_ID) "Live" else Formatters.formatShortDate(it.dateMillis),
                    value = Formatters.kgToDisplay(it.bodyweightKg, unit).toFloat(),
                    timestampMillis = it.dateMillis
                )
            }
        } else null
    }
    val bwValueFormatter: (Float) -> String = remember(unit) {
        { v -> "${Formatters.formatNumber(v)} ${unit.label}" }
    }

    val gymScopeSuffix = selectedGym?.let { " • $it" } ?: " • All Gyms"
    val pinnedNoteSummary = remember(prefsSnapshot, exercise.id, exerciseGyms, selectedGym) {
        val allPinned = prefsSnapshot.allPinnedNotesForExercise(exercise.id, exerciseGyms)
        val filtered = if (selectedGym != null) {
            allPinned.filter { (gymLabel, _) ->
                gymLabel.equals(selectedGym, ignoreCase = true) ||
                    gymLabel.equals("All Gyms", ignoreCase = true) ||
                    gymLabel.equals("General", ignoreCase = true)
            }
        } else {
            allPinned
        }
        filtered.joinToString(" | ") { (gymLabel, noteText) -> "$gymLabel: $noteText" }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = exercise.name,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (isAdminMode) {
                        IconButton(onClick = { showAdminEditor = true }) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "Edit exercise (Admin)",
                                tint = WarmupAmber
                            )
                        }
                    }
                    if (allowDelete && (exercise.isCustom || isAdminMode)) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete exercise",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                listOf("About", "History", "Charts").forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, fontWeight = FontWeight.SemiBold) }
                    )
                }
            }

            if (exerciseGyms.isNotEmpty()) {
                GymFilterBar(
                    gyms = exerciseGyms,
                    selectedGym = selectedGym,
                    onSelectGym = { selectedGym = it },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            when (selectedTab) {
                0 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            ExerciseFormAnimationCard(exercise = exercise)
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TagChip(
                                    text = exercise.equipment.displayName,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (exercise.isUnilateral) {
                                    TagChip(text = "Single-Arm (L+R)", color = DropSetPurple)
                                }
                                if (exercise.usesBodyweight) {
                                    val effBw = userBodyweightKg * exercise.bodyweightFactor
                                    TagChip(
                                        text = "+${Formatters.formatWeight(effBw, unit)} BW",
                                        color = EmeraldGreen
                                    )
                                }
                            }
                            if (isAdminMode) {
                                Spacer(Modifier.height(10.dp))
                                FilledTonalButton(
                                    onClick = { showAdminEditor = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = WarmupAmber)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Edit Muscle Ranks & Settings (Admin Mode)", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        item {
                            MuscleRankBreakdownCard(ranks = exercise.effectiveMuscleRanks())
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Personal Records$gymScopeSuffix",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${history.size} sessions",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MetricCard(
                                    label = if (exercise.usesBodyweight) "Heaviest Total Load" else "Max Load",
                                    value = if (bestWeightKg > 0) Formatters.formatWeight(bestWeightKg, unit) else "—",
                                    subtitle = if (exercise.usesBodyweight && bestWeightSession != null && bestWeightSession.effectiveBwLoadKg > 0.0) {
                                        Formatters.formatBodyweightLoadParts(
                                            bestWeightSession.effectiveBwLoadKg,
                                            bestWeightSession.maxAddedWeightKg,
                                            unit
                                        )
                                    } else null,
                                    accentColor = PrAchievementType.MAX_LOAD.accentColor(),
                                    modifier = Modifier.weight(1f)
                                )
                                MetricCard(
                                    label = "Best Est. 1RM",
                                    value = if (bestE1RmKg > 0) Formatters.formatWeight(bestE1RmKg, unit) else "—",
                                    accentColor = PrAchievementType.EST_1RM.accentColor(),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MetricCard(
                                    label = "Best Set Vol.",
                                    value = if (bestSetVolKg > 0) Formatters.formatVolume(bestSetVolKg, unit) else "—",
                                    subtitle = bestSetVolSession
                                        ?.takeIf { it.bestSetVolumeReps > 0 && it.bestSetVolumeLoadKg > 0.0 }
                                        ?.let { "${it.bestSetVolumeReps} × ${Formatters.formatWeight(it.bestSetVolumeLoadKg, unit)}" },
                                    accentColor = PrAchievementType.BEST_SET_VOLUME.accentColor(),
                                    modifier = Modifier.weight(1f)
                                )
                                MetricCard(
                                    label = "Best Session Vol.",
                                    value = if (bestSessionVolKg > 0) Formatters.formatVolume(bestSessionVolKg, unit) else "—",
                                    accentColor = PrAchievementType.SESSION_VOLUME.accentColor(),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        item {
                            val pinnedEntries = prefsSnapshot.allPinnedNotesForExercise(exercise.id, exerciseGyms)
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PushPin,
                                                contentDescription = null,
                                                tint = WarmupAmber,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Pinned Machine / Gym Notes",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        TextButton(onClick = { showPinNoteDialog = true }) {
                                            Text(if (pinnedEntries.isEmpty()) "Pin Note" else "Edit")
                                        }
                                    }
                                    if (pinnedEntries.isEmpty()) {
                                        Text(
                                            text = "No pinned gym notes yet. Save seat heights, pin settings, or cues per gym.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        pinnedEntries.forEach { (gymLabel, noteText) ->
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = gymLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = WarmupAmber,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = noteText,
                                                    style = MaterialTheme.typography.bodyMedium
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = "Form & Coaching Cues",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = exercise.instructions.ifBlank { "No instructions added for this exercise." },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = "Default Rest Timer: ${Formatters.formatRestSeconds(exercise.defaultRestSeconds)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (history.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Default.History,
                            title = if (selectedGym != null) "No history at $selectedGym" else "No history yet",
                            subtitle = "Complete a workout with ${exercise.name} to track every set and see gym-specific graphs."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Gym-Specific Interactive Progress Graph right inside Exercise History!
                            item {
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(
                                            text = "Progress Graph$gymScopeSuffix",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            listOf(
                                                "Est. 1RM" to PrAchievementType.EST_1RM.accentColor(),
                                                "Max Load" to PrAchievementType.MAX_LOAD.accentColor(),
                                                "Best Set Vol" to PrAchievementType.BEST_SET_VOLUME.accentColor(),
                                                "Session Vol" to PrAchievementType.SESSION_VOLUME.accentColor()
                                            ).forEachIndexed { idx, (label, chipColor) ->
                                                MetricColorFilterChip(
                                                    label = label,
                                                    selected = historyGraphMetric == idx,
                                                    color = chipColor,
                                                    onClick = { historyGraphMetric = idx }
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        when (historyGraphMetric) {
                                            0 -> LineTrendChart(
                                                points = e1rmPoints,
                                                height = 155.dp,
                                                lineColor = PrAchievementType.EST_1RM.accentColor(),
                                                valueFormatter = { "${Formatters.formatNumber(it)} ${unit.label}" },
                                                backgroundPoints = bodyweightPoints,
                                                backgroundLineColor = bwOverlayColor,
                                                backgroundLabel = "BW",
                                                backgroundValueFormatter = bwValueFormatter,
                                                chartTitle = "${exercise.name} • Est. 1RM",
                                                chartSubtitle = selectedGym ?: "All Gyms",
                                                aiExportSource = ChartAiExportSource.ExerciseSessions(
                                                    exercise = exercise,
                                                    metricName = "Est. 1RM",
                                                    unit = unit,
                                                    gymScope = selectedGym ?: "All Gyms",
                                                    chronologicalSessions = chronological,
                                                    pinnedNote = pinnedNoteSummary
                                                )
                                            )
                                            1 -> LineTrendChart(
                                                points = maxWeightPoints,
                                                height = 155.dp,
                                                lineColor = PrAchievementType.MAX_LOAD.accentColor(),
                                                valueFormatter = { "${Formatters.formatNumber(it)} ${unit.label}" },
                                                backgroundPoints = bodyweightPoints,
                                                backgroundLineColor = bwOverlayColor,
                                                backgroundLabel = "BW",
                                                backgroundValueFormatter = bwValueFormatter,
                                                chartTitle = "${exercise.name} • Max Load",
                                                chartSubtitle = selectedGym ?: "All Gyms",
                                                aiExportSource = ChartAiExportSource.ExerciseSessions(
                                                    exercise = exercise,
                                                    metricName = "Max Load",
                                                    unit = unit,
                                                    gymScope = selectedGym ?: "All Gyms",
                                                    chronologicalSessions = chronological,
                                                    pinnedNote = pinnedNoteSummary
                                                )
                                            )
                                            2 -> LineTrendChart(
                                                points = bestSetVolumePoints,
                                                height = 155.dp,
                                                lineColor = PrAchievementType.BEST_SET_VOLUME.accentColor(),
                                                valueFormatter = { "${Formatters.formatNumber(it)} ${unit.label}" },
                                                backgroundPoints = bodyweightPoints,
                                                backgroundLineColor = bwOverlayColor,
                                                backgroundLabel = "BW",
                                                backgroundValueFormatter = bwValueFormatter,
                                                chartTitle = "${exercise.name} • Best Set Volume",
                                                chartSubtitle = selectedGym ?: "All Gyms",
                                                aiExportSource = ChartAiExportSource.ExerciseSessions(
                                                    exercise = exercise,
                                                    metricName = "Best Set Volume",
                                                    unit = unit,
                                                    gymScope = selectedGym ?: "All Gyms",
                                                    chronologicalSessions = chronological,
                                                    pinnedNote = pinnedNoteSummary
                                                )
                                            )
                                            else -> LineTrendChart(
                                                points = volumePoints,
                                                height = 155.dp,
                                                lineColor = PrAchievementType.SESSION_VOLUME.accentColor(),
                                                valueFormatter = { "${Formatters.formatNumber(it)} ${unit.label}" },
                                                backgroundPoints = bodyweightPoints,
                                                backgroundLineColor = bwOverlayColor,
                                                backgroundLabel = "BW",
                                                backgroundValueFormatter = bwValueFormatter,
                                                chartTitle = "${exercise.name} • Session Volume",
                                                chartSubtitle = selectedGym ?: "All Gyms",
                                                aiExportSource = ChartAiExportSource.ExerciseSessions(
                                                    exercise = exercise,
                                                    metricName = "Session Volume",
                                                    unit = unit,
                                                    gymScope = selectedGym ?: "All Gyms",
                                                    chronologicalSessions = chronological,
                                                    pinnedNote = pinnedNoteSummary
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            items(history, key = { "${it.workoutId}_${it.dateMillis}" }) { session ->
                                val isLive = session.workoutId == AnalyticsEngine.LIVE_WORKOUT_ID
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
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = session.workoutTitle,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    if (isLive) {
                                                        TagChip(text = "LIVE", color = EmeraldGreen)
                                                    }
                                                    if (session.gymName.isNotBlank()) {
                                                        GymBadge(gymName = session.gymName)
                                                    }
                                                    if (exercise.usesBodyweight && session.bodyweightKg > 0.0) {
                                                        TagChip(
                                                            text = "BW ${Formatters.formatWeight(session.bodyweightKg, unit)}",
                                                            color = bwOverlayColor
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = if (isLive) "In Progress" else Formatters.formatDate(session.dateMillis),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (isLive) EmeraldGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (session.bestE1RmKg > 0.0) {
                                                Text(
                                                    text = "e1RM ${Formatters.formatWeight(session.bestE1RmKg, unit)}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = PrAchievementType.EST_1RM.accentColor(),
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                        val sessBadges = achievements.achievementsForSession(session.workoutId, exercise.id)
                                        if (sessBadges.isNotEmpty()) {
                                            Spacer(Modifier.height(4.dp))
                                            AchievementBadgesRow(sessBadges)
                                        }

                                        Spacer(Modifier.height(8.dp))
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        Spacer(Modifier.height(6.dp))

                                        var workIdx = 0
                                        session.sets.forEach { set ->
                                            if (set.setType != SetType.WARMUP) workIdx++
                                            val repLabel = if (set.leftReps != null && set.rightReps != null) {
                                                "L:${set.leftReps} / R:${set.rightReps}"
                                            } else {
                                                "${set.reps} reps"
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 3.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    SetTypePill(
                                                        setType = set.setType,
                                                        displayIndex = workIdx.coerceAtLeast(1)
                                                    )
                                                    Column {
                                                        Text(
                                                            text = if (set.weightKg > 0.0) {
                                                                if (exercise.usesBodyweight) {
                                                                    "BW + ${Formatters.formatWeight(set.weightKg, unit)} × $repLabel"
                                                                } else {
                                                                    "${Formatters.formatWeight(set.weightKg, unit)} × $repLabel"
                                                                }
                                                            } else if (exercise.usesBodyweight) {
                                                                "BW × $repLabel"
                                                            } else {
                                                                repLabel
                                                            },
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                        if (set.setType == SetType.CLUSTER) {
                                                            Formatters.formatClusterSummary(set.clusterReps, set.clusterRestSeconds)?.let { summary ->
                                                                Text(
                                                                    text = summary,
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = ClusterCyan,
                                                                    fontWeight = FontWeight.SemiBold
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                val setBadges = achievements.achievementsForSet(set.id)
                                                if (setBadges.isNotEmpty()) {
                                                    AchievementBadgesRow(setBadges)
                                                } else if (set.isPr) {
                                                    PrBadge()
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            ChartSectionCard(
                                title = "Estimated 1RM (${unit.label})$gymScopeSuffix",
                                points = e1rmPoints,
                                valueFormatter = { "${Formatters.formatNumber(it)} ${unit.label}" },
                                lineColor = PrAchievementType.EST_1RM.accentColor(),
                                backgroundPoints = bodyweightPoints,
                                backgroundLineColor = bwOverlayColor,
                                backgroundLabel = "BW",
                                backgroundValueFormatter = bwValueFormatter,
                                chartTitle = "${exercise.name} • Est. 1RM",
                                chartSubtitle = selectedGym ?: "All Gyms",
                                aiExportSource = ChartAiExportSource.ExerciseSessions(
                                    exercise = exercise,
                                    metricName = "Est. 1RM",
                                    unit = unit,
                                    gymScope = selectedGym ?: "All Gyms",
                                    chronologicalSessions = chronological,
                                    pinnedNote = pinnedNoteSummary
                                )
                            )
                        }
                        item {
                            ChartSectionCard(
                                title = "Heaviest Load (${unit.label})$gymScopeSuffix",
                                points = maxWeightPoints,
                                valueFormatter = { "${Formatters.formatNumber(it)} ${unit.label}" },
                                lineColor = PrAchievementType.MAX_LOAD.accentColor(),
                                backgroundPoints = bodyweightPoints,
                                backgroundLineColor = bwOverlayColor,
                                backgroundLabel = "BW",
                                backgroundValueFormatter = bwValueFormatter,
                                chartTitle = "${exercise.name} • Max Load",
                                chartSubtitle = selectedGym ?: "All Gyms",
                                aiExportSource = ChartAiExportSource.ExerciseSessions(
                                    exercise = exercise,
                                    metricName = "Max Load",
                                    unit = unit,
                                    gymScope = selectedGym ?: "All Gyms",
                                    chronologicalSessions = chronological,
                                    pinnedNote = pinnedNoteSummary
                                )
                            )
                        }
                        item {
                            ChartSectionCard(
                                title = "Best Set Volume (${unit.label})$gymScopeSuffix",
                                points = bestSetVolumePoints,
                                valueFormatter = { "${Formatters.formatNumber(it)} ${unit.label}" },
                                lineColor = PrAchievementType.BEST_SET_VOLUME.accentColor(),
                                backgroundPoints = bodyweightPoints,
                                backgroundLineColor = bwOverlayColor,
                                backgroundLabel = "BW",
                                backgroundValueFormatter = bwValueFormatter,
                                chartTitle = "${exercise.name} • Best Set Volume",
                                chartSubtitle = selectedGym ?: "All Gyms",
                                aiExportSource = ChartAiExportSource.ExerciseSessions(
                                    exercise = exercise,
                                    metricName = "Best Set Volume",
                                    unit = unit,
                                    gymScope = selectedGym ?: "All Gyms",
                                    chronologicalSessions = chronological,
                                    pinnedNote = pinnedNoteSummary
                                )
                            )
                        }
                        item {
                            ChartSectionCard(
                                title = "Session Volume (${unit.label})$gymScopeSuffix",
                                points = volumePoints,
                                valueFormatter = { "${Formatters.formatNumber(it)} ${unit.label}" },
                                lineColor = PrAchievementType.SESSION_VOLUME.accentColor(),
                                backgroundPoints = bodyweightPoints,
                                backgroundLineColor = bwOverlayColor,
                                backgroundLabel = "BW",
                                backgroundValueFormatter = bwValueFormatter,
                                chartTitle = "${exercise.name} • Session Volume",
                                chartSubtitle = selectedGym ?: "All Gyms",
                                aiExportSource = ChartAiExportSource.ExerciseSessions(
                                    exercise = exercise,
                                    metricName = "Session Volume",
                                    unit = unit,
                                    gymScope = selectedGym ?: "All Gyms",
                                    chronologicalSessions = chronological,
                                    pinnedNote = pinnedNoteSummary
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAdminEditor) {
        AdminExerciseEditorDialog(
            exercise = exercise,
            onDismiss = { showAdminEditor = false },
            onSave = { updated ->
                onUpdateExerciseAsAdmin(updated)
                showAdminEditor = false
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Exercise?") },
            text = { Text("Deleting \"${exercise.name}\" will also remove it from routines.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDeleteCustom(exercise)
                    onBack()
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showPinNoteDialog) {
        val targetGym = selectedGym.orEmpty()
        val gymLabel = targetGym.ifBlank { "All Gyms" }
        var noteInput by remember(exercise.id, targetGym) {
            mutableStateOf(prefsSnapshot.exactPinnedNoteFor(exercise.id, targetGym))
        }
        AlertDialog(
            onDismissRequest = { showPinNoteDialog = false },
            title = { Text("Pin Note • $gymLabel", fontWeight = FontWeight.Bold) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    placeholder = { Text("Seat 4, pin 2, neutral grip...") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSavePinnedExerciseNote(exercise.id, targetGym, noteInput)
                    showPinNoteDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (noteInput.isNotBlank()) {
                        TextButton(onClick = {
                            onSavePinnedExerciseNote(exercise.id, targetGym, "")
                            showPinNoteDialog = false
                        }) {
                            Text("Clear", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { showPinNoteDialog = false }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }
}

@Composable
private fun ChartSectionCard(
    title: String,
    points: List<ChartPoint>,
    valueFormatter: (Float) -> String,
    lineColor: androidx.compose.ui.graphics.Color,
    backgroundPoints: List<ChartPoint>? = null,
    backgroundLineColor: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color(0xFF39C5CF),
    backgroundLabel: String = "BW",
    backgroundValueFormatter: ((Float) -> String)? = null,
    chartTitle: String = title,
    chartSubtitle: String = "",
    aiExportSource: ChartAiExportSource? = null
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            LineTrendChart(
                points = points,
                lineColor = lineColor,
                valueFormatter = valueFormatter,
                backgroundPoints = backgroundPoints,
                backgroundLineColor = backgroundLineColor,
                backgroundLabel = backgroundLabel,
                backgroundValueFormatter = backgroundValueFormatter,
                chartTitle = chartTitle,
                chartSubtitle = chartSubtitle,
                aiExportSource = aiExportSource
            )
        }
    }
}
