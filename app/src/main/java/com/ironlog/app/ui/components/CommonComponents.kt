package com.ironlog.app.ui.components

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutWithDetails
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.util.ChartAiExportSource
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.AnalyticsEngine
import com.ironlog.app.domain.ChartPoint
import com.ironlog.app.domain.ExerciseRecommender
import com.ironlog.app.domain.PrAchievementType
import com.ironlog.app.domain.RecentExerciseStat
import com.ironlog.app.util.Formatters
import com.ironlog.app.ui.theme.BrandBlue
import com.ironlog.app.ui.theme.DropSetPurple
import com.ironlog.app.ui.theme.EmeraldGreen
import com.ironlog.app.ui.theme.ClusterCyan
import com.ironlog.app.ui.theme.FailureRed
import com.ironlog.app.ui.theme.GoldPr
import com.ironlog.app.ui.theme.WarmupAmber
import com.ironlog.app.ui.theme.accentColor
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun MetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun PrBadge(
    text: String = "PR",
    color: Color = GoldPr,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.18f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = Icons.Default.EmojiEvents,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
fun AchievementBadgesRow(
    types: List<PrAchievementType>,
    modifier: Modifier = Modifier
) {
    if (types.isEmpty()) return
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        types.forEach { type ->
            PrBadge(
                text = type.shortLabel,
                color = type.accentColor()
            )
        }
    }
}

@Composable
fun WorkoutAchievementSummaryRow(
    counts: Map<PrAchievementType, Int>,
    modifier: Modifier = Modifier
) {
    val active = PrAchievementType.entries.mapNotNull { type ->
        val count = counts[type] ?: 0
        if (count > 0) type to count else null
    }
    if (active.isEmpty()) return
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        active.forEach { (type, count) ->
            PrBadge(
                text = if (count > 1) "$count ${type.shortLabel}" else type.shortLabel,
                color = type.accentColor()
            )
        }
    }
}

@Composable
fun MetricColorFilterChip(
    label: String,
    selected: Boolean,
    color: Color,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = color.copy(alpha = 0.20f),
            selectedLabelColor = color
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            selectedBorderColor = color.copy(alpha = 0.65f)
        )
    )
}

@Composable
fun SetTypePill(
    setType: SetType,
    displayIndex: Int,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val (bg, fg, label) = when (setType) {
        SetType.NORMAL -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurface,
            displayIndex.toString()
        )
        SetType.WARMUP -> Triple(
            WarmupAmber.copy(alpha = 0.2f),
            WarmupAmber,
            "W"
        )
        SetType.DROP_SET -> Triple(
            DropSetPurple.copy(alpha = 0.2f),
            DropSetPurple,
            "D"
        )
        SetType.FAILURE -> Triple(
            FailureRed.copy(alpha = 0.2f),
            FailureRed,
            "F"
        )
        SetType.CLUSTER -> Triple(
            ClusterCyan.copy(alpha = 0.2f),
            ClusterCyan,
            "C"
        )
    }

    Box(
        modifier = modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = fg
        )
    }
}

@Composable
fun TagChip(
    text: String,
    color: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun ExercisePickerDialog(
    exercises: List<ExerciseEntity>,
    title: String = "Add Exercise",
    subtitle: String? = null,
    recentUsage: Map<Long, RecentExerciseStat> = emptyMap(),
    referenceExercise: ExerciseEntity? = null,
    contextExercises: List<ExerciseEntity> = emptyList(),
    excludeIds: Set<Long> = emptySet(),
    onDismiss: () -> Unit,
    onSelect: (ExerciseEntity) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedMuscle by remember { mutableStateOf<MuscleGroup?>(null) }
    var selectedEquipment by remember { mutableStateOf<Equipment?>(null) }
    var showMuscleDialog by remember { mutableStateOf(false) }
    var showEquipmentDialog by remember { mutableStateOf(false) }
    var previewExercise by remember { mutableStateOf<ExerciseEntity?>(null) }

    val muscleFiltered = remember(exercises, selectedMuscle, selectedEquipment, excludeIds, referenceExercise) {
        exercises.filter { ex ->
            val matchesMuscle = selectedMuscle == null ||
                ex.effectiveMuscleRanks().any { it.muscleGroup == selectedMuscle }
            val matchesEquipment = selectedEquipment == null || ex.equipment == selectedEquipment
            val notExcludedForTarget = referenceExercise == null || ex.id !in excludeIds
            matchesMuscle && matchesEquipment && notExcludedForTarget
        }
    }

    val recommended = remember(muscleFiltered, recentUsage, referenceExercise, contextExercises, excludeIds) {
        ExerciseRecommender.recommend(
            candidates = muscleFiltered,
            recentUsage = recentUsage,
            referenceExercise = referenceExercise,
            contextExercises = contextExercises,
            excludeIds = excludeIds,
            maxResults = 8
        )
    }

    val recommendedById = remember(recommended) {
        recommended.associateBy { it.exercise.id }
    }

    val remaining = remember(muscleFiltered, recommendedById) {
        muscleFiltered.filter { it.id !in recommendedById }
    }

    val searchScores = remember(muscleFiltered, recentUsage, referenceExercise, contextExercises) {
        ExerciseRecommender.searchPriorityScores(
            candidates = muscleFiltered,
            recentUsage = recentUsage,
            referenceExercise = referenceExercise,
            contextExercises = contextExercises
        )
    }

    val searchMatches = remember(muscleFiltered, query, searchScores) {
        if (query.isBlank()) {
            emptyList()
        } else {
            muscleFiltered
                .filter { ex ->
                    ex.name.contains(query, ignoreCase = true) ||
                        ex.equipment.displayName.contains(query, ignoreCase = true) ||
                        ex.muscleGroup.displayName.contains(query, ignoreCase = true)
                }
                .sortedWith(
                    compareByDescending<ExerciseEntity> { searchScores[it.id] ?: 0.0 }
                        .thenBy { it.name.lowercase(Locale.getDefault()) }
                )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.86f)
                .imePadding(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Spacer(Modifier.height(6.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search exercises or equipment...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterPickerButton(
                        label = selectedEquipment?.displayName ?: "All Equipment",
                        isActive = selectedEquipment != null,
                        leadingIcon = { EquipmentBadgeIcon(equipment = selectedEquipment, size = 24.dp) },
                        onClick = { showEquipmentDialog = true },
                        modifier = Modifier.weight(1f)
                    )
                    FilterPickerButton(
                        label = selectedMuscle?.displayName ?: "All Muscles",
                        isActive = selectedMuscle != null,
                        leadingIcon = { MuscleGroupBadgeIcon(muscleGroup = selectedMuscle, size = 24.dp) },
                        onClick = { showMuscleDialog = true },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(8.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (query.isBlank()) {
                        if (recommended.isNotEmpty()) {
                            item(key = "recommended_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Recommended",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    val hint = when {
                                        recommended.any { it.isRecent && it.isSimilarMuscle } -> "Recent & similar muscles"
                                        recommended.any { it.isSimilarMuscle } -> "Similar muscles"
                                        else -> "Recently used"
                                    }
                                    Text(
                                        text = "• $hint",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            items(recommended, key = { "rec_${it.exercise.id}" }) { rec ->
                                ExercisePickerRow(
                                    exercise = rec.exercise,
                                    badgeText = rec.reasonTag,
                                    badgeColor = when {
                                        rec.isRecent && rec.isSimilarMuscle -> MaterialTheme.colorScheme.primary
                                        rec.isRecent -> EmeraldGreen
                                        else -> WarmupAmber
                                    },
                                    highlight = true,
                                    onPreview = { previewExercise = rec.exercise },
                                    onSelect = { onSelect(rec.exercise) }
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }

                            if (remaining.isNotEmpty()) {
                                item(key = "all_exercises_header") {
                                    Text(
                                        text = "All Exercises",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 6.dp)
                                    )
                                }
                            }
                        }

                        items(remaining, key = { "all_${it.id}" }) { exercise ->
                            ExercisePickerRow(
                                exercise = exercise,
                                badgeText = if (recentUsage.containsKey(exercise.id)) "Recent" else null,
                                badgeColor = EmeraldGreen,
                                highlight = false,
                                onPreview = { previewExercise = exercise },
                                onSelect = { onSelect(exercise) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    } else {
                        items(searchMatches, key = { "search_${it.id}" }) { exercise ->
                            val rec = recommendedById[exercise.id]
                            val badge = rec?.reasonTag ?: if (recentUsage.containsKey(exercise.id)) "Recent" else null
                            val badgeCol = when {
                                rec != null && rec.isRecent && rec.isSimilarMuscle -> MaterialTheme.colorScheme.primary
                                badge == "Recent" -> EmeraldGreen
                                else -> WarmupAmber
                            }
                            ExercisePickerRow(
                                exercise = exercise,
                                badgeText = badge,
                                badgeColor = badgeCol,
                                highlight = rec != null,
                                onPreview = { previewExercise = exercise },
                                onSelect = { onSelect(exercise) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }

    if (showMuscleDialog) {
        MuscleFilterDialog(
            selectedMuscle = selectedMuscle,
            exercises = exercises,
            onDismiss = { showMuscleDialog = false },
            onSelect = { group ->
                selectedMuscle = group
                showMuscleDialog = false
            }
        )
    }

    if (showEquipmentDialog) {
        EquipmentFilterDialog(
            selectedEquipment = selectedEquipment,
            exercises = exercises,
            onDismiss = { showEquipmentDialog = false },
            onSelect = { eq ->
                selectedEquipment = eq
                showEquipmentDialog = false
            }
        )
    }

    previewExercise?.let { ex ->
        ExercisePreviewDialog(
            exercise = ex,
            onDismiss = { previewExercise = null },
            onSelect = {
                previewExercise = null
                onSelect(ex)
            }
        )
    }
}

@Composable
private fun ExercisePickerRow(
    exercise: ExerciseEntity,
    badgeText: String?,
    badgeColor: Color,
    highlight: Boolean,
    onPreview: () -> Unit,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (highlight) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
                } else {
                    Color.Transparent
                }
            )
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onPreview)
                .padding(end = 8.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExerciseMovementIcon(exercise = exercise, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = exercise.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${exercise.muscleGroup.displayName} • ${exercise.equipment.displayName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (badgeText != null) {
                        TagChip(text = badgeText, color = badgeColor)
                    }
                    if (exercise.isUnilateral) {
                        TagChip(text = "L+R", color = DropSetPurple)
                    }
                    if (exercise.usesBodyweight) {
                        TagChip(text = "BW", color = EmeraldGreen)
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(EmeraldGreen)
                .clickable(onClick = onSelect),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Select exercise",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun ExercisePreviewDialog(
    exercise: ExerciseEntity,
    workouts: List<WorkoutWithDetails> = emptyList(),
    availableGyms: List<String> = emptyList(),
    unit: WeightUnit = WeightUnit.KG,
    userBodyweightKg: Double = 75.0,
    initialGym: String? = null,
    showHistorySection: Boolean = false,
    onDismiss: () -> Unit,
    onSelect: (() -> Unit)? = null
) {
    val allHistory = remember(showHistorySection, exercise.id, workouts, userBodyweightKg) {
        if (showHistorySection) {
            AnalyticsEngine.computeExerciseHistory(exercise.id, workouts, userBodyweightKg)
        } else {
            emptyList()
        }
    }
    val exerciseGyms = remember(allHistory, availableGyms) {
        if (!showHistorySection) {
            emptyList()
        } else {
            val fromHistory = allHistory.mapNotNull { it.gymName.trim().takeIf { g -> g.isNotEmpty() } }
            val combined = linkedSetOf<String>()
            fromHistory.forEach { g ->
                if (combined.none { it.equals(g, ignoreCase = true) }) combined.add(g)
            }
            availableGyms.forEach { g ->
                if (combined.none { it.equals(g, ignoreCase = true) }) combined.add(g)
            }
            combined.toList()
        }
    }
    val defaultGym = remember(exercise.id, initialGym, allHistory) {
        val clean = initialGym?.trim().orEmpty()
        if (clean.isNotEmpty() && allHistory.any { it.gymName.equals(clean, ignoreCase = true) }) {
            clean
        } else {
            null
        }
    }
    var selectedGyms by remember(exercise.id, defaultGym) {
        mutableStateOf(defaultGym?.let { setOf(it) } ?: emptySet())
    }
    var graphMetric by remember { mutableIntStateOf(0) }

    val gymScopeLabel = remember(selectedGyms, exerciseGyms) {
        AnalyticsEngine.formatSelectedGymsLabel(selectedGyms, exerciseGyms)
    }
    val filteredHistory = remember(allHistory, selectedGyms) {
        AnalyticsEngine.filterHistoryByGyms(allHistory, selectedGyms)
    }
    val achievements = remember(workouts, selectedGyms, userBodyweightKg) {
        AnalyticsEngine.computeAchievements(
            AnalyticsEngine.filterWorkoutsByGyms(workouts, selectedGyms),
            userBodyweightKg
        )
    }
    val chronological = remember(filteredHistory) { filteredHistory.reversed() }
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
    val bwOverlayColor = Color(0xFF39C5CF)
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(if (showHistorySection) 0.88f else 0.80f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExerciseMovementIcon(exercise = exercise, size = 42.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = exercise.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${exercise.muscleGroup.displayName} • ${exercise.equipment.displayName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Spacer(Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ExerciseFormAnimationCard(exercise = exercise)
                    MuscleRankBreakdownCard(ranks = exercise.effectiveMuscleRanks())

                    if (exercise.instructions.isNotBlank()) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "How to Perform",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = exercise.instructions,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (showHistorySection) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "History & Progress",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        if (exerciseGyms.isNotEmpty()) {
                            GymFilterBar(
                                gyms = exerciseGyms,
                                selectedGyms = selectedGyms,
                                onSelectedGymsChange = { selectedGyms = it }
                            )
                        }

                        if (filteredHistory.isEmpty()) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Text(
                                    text = "No sessions logged yet${if (selectedGyms.isNotEmpty()) " at $gymScopeLabel" else ""}. Check off sets during your workout to plot them live.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        } else {
                            val gymSuffix = " • $gymScopeLabel"
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                        text = "Progress Graph$gymSuffix",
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
                                                selected = graphMetric == idx,
                                                color = chipColor,
                                                onClick = { graphMetric = idx }
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    when (graphMetric) {
                                        0 -> LineTrendChart(
                                            points = e1rmPoints,
                                            height = 150.dp,
                                            lineColor = PrAchievementType.EST_1RM.accentColor(),
                                            valueFormatter = { "${Formatters.formatNumber(it)} ${unit.label}" },
                                            backgroundPoints = bodyweightPoints,
                                            backgroundLineColor = bwOverlayColor,
                                            backgroundLabel = "BW",
                                            backgroundValueFormatter = bwValueFormatter,
                                            chartTitle = "${exercise.name} • Est. 1RM",
                                            chartSubtitle = gymScopeLabel,
                                            aiExportSource = ChartAiExportSource.ExerciseSessions(
                                                exercise = exercise,
                                                metricName = "Est. 1RM",
                                                unit = unit,
                                                gymScope = gymScopeLabel,
                                                chronologicalSessions = chronological
                                            )
                                        )
                                        1 -> LineTrendChart(
                                            points = maxWeightPoints,
                                            height = 150.dp,
                                            lineColor = PrAchievementType.MAX_LOAD.accentColor(),
                                            valueFormatter = { "${Formatters.formatNumber(it)} ${unit.label}" },
                                            backgroundPoints = bodyweightPoints,
                                            backgroundLineColor = bwOverlayColor,
                                            backgroundLabel = "BW",
                                            backgroundValueFormatter = bwValueFormatter,
                                            chartTitle = "${exercise.name} • Max Load",
                                            chartSubtitle = gymScopeLabel,
                                            aiExportSource = ChartAiExportSource.ExerciseSessions(
                                                exercise = exercise,
                                                metricName = "Max Load",
                                                unit = unit,
                                                gymScope = gymScopeLabel,
                                                chronologicalSessions = chronological
                                            )
                                        )
                                        2 -> LineTrendChart(
                                            points = bestSetVolumePoints,
                                            height = 150.dp,
                                            lineColor = PrAchievementType.BEST_SET_VOLUME.accentColor(),
                                            valueFormatter = { "${Formatters.formatNumber(it)} ${unit.label}" },
                                            backgroundPoints = bodyweightPoints,
                                            backgroundLineColor = bwOverlayColor,
                                            backgroundLabel = "BW",
                                            backgroundValueFormatter = bwValueFormatter,
                                            chartTitle = "${exercise.name} • Best Set Volume",
                                            chartSubtitle = gymScopeLabel,
                                            aiExportSource = ChartAiExportSource.ExerciseSessions(
                                                exercise = exercise,
                                                metricName = "Best Set Volume",
                                                unit = unit,
                                                gymScope = gymScopeLabel,
                                                chronologicalSessions = chronological
                                            )
                                        )
                                        else -> LineTrendChart(
                                            points = volumePoints,
                                            height = 150.dp,
                                            lineColor = PrAchievementType.SESSION_VOLUME.accentColor(),
                                            valueFormatter = { "${Formatters.formatNumber(it)} ${unit.label}" },
                                            backgroundPoints = bodyweightPoints,
                                            backgroundLineColor = bwOverlayColor,
                                            backgroundLabel = "BW",
                                            backgroundValueFormatter = bwValueFormatter,
                                            chartTitle = "${exercise.name} • Session Volume",
                                            chartSubtitle = gymScopeLabel,
                                            aiExportSource = ChartAiExportSource.ExerciseSessions(
                                                exercise = exercise,
                                                metricName = "Session Volume",
                                                unit = unit,
                                                gymScope = gymScopeLabel,
                                                chronologicalSessions = chronological
                                            )
                                        )
                                    }
                                }
                            }

                            filteredHistory.forEach { session ->
                                val isLive = session.workoutId == AnalyticsEngine.LIVE_WORKOUT_ID
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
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

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Close")
                    }
                    if (onSelect != null) {
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onSelect,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Select", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RestTimerWheelDialog(
    initialSeconds: Int,
    title: String = "Set Rest Timer",
    confirmLabel: String = "Set Timer",
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val minutesOptions = remember { (0..10).toList() }
    val secondsOptions = remember { (0..55 step 5).toList() }

    val safeInit = initialSeconds.coerceIn(5, 600)
    val initMinIdx = (safeInit / 60).coerceIn(0, minutesOptions.lastIndex)
    val initSecIdx = ((safeInit % 60 + 2) / 5).coerceIn(0, secondsOptions.lastIndex)

    var selectedMin by remember { mutableIntStateOf(minutesOptions[initMinIdx]) }
    var selectedSec by remember { mutableIntStateOf(secondsOptions[initSecIdx]) }

    val minState = rememberLazyListState(initialFirstVisibleItemIndex = initMinIdx)
    val secState = rememberLazyListState(initialFirstVisibleItemIndex = initSecIdx)
    val scope = rememberCoroutineScope()

    val currentMinIdx by remember {
        derivedStateOf {
            minState.firstVisibleItemIndex.coerceIn(0, minutesOptions.lastIndex)
        }
    }
    val currentSecIdx by remember {
        derivedStateOf {
            secState.firstVisibleItemIndex.coerceIn(0, secondsOptions.lastIndex)
        }
    }

    LaunchedEffect(currentMinIdx) {
        selectedMin = minutesOptions[currentMinIdx]
    }
    LaunchedEffect(currentSecIdx) {
        selectedSec = secondsOptions[currentSecIdx]
    }

    val totalSelected = (selectedMin * 60 + selectedSec).coerceAtLeast(5)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Timer,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(text = title, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Text(
                        text = "MIN",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "SEC",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(Modifier.height(6.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(156.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Center highlight band
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        WheelColumn(
                            items = minutesOptions,
                            state = minState,
                            selectedIndex = currentMinIdx,
                            labelFormatter = { String.format(Locale.US, "%d", it) },
                            onItemClick = { idx ->
                                scope.launch { minState.animateScrollToItem(idx) }
                            },
                            modifier = Modifier.weight(1f)
                        )

                        Text(
                            text = ":",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        WheelColumn(
                            items = secondsOptions,
                            state = secState,
                            selectedIndex = currentSecIdx,
                            labelFormatter = { String.format(Locale.US, "%02d", it) },
                            onItemClick = { idx ->
                                scope.launch { secState.animateScrollToItem(idx) }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Quick-scroll presets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(60, 90, 120, 180).forEach { preset ->
                        FilterChip(
                            selected = totalSelected == preset,
                            onClick = {
                                val mIdx = (preset / 60).coerceIn(0, minutesOptions.lastIndex)
                                val sIdx = ((preset % 60) / 5).coerceIn(0, secondsOptions.lastIndex)
                                scope.launch {
                                    minState.animateScrollToItem(mIdx)
                                    secState.animateScrollToItem(sIdx)
                                }
                            },
                            label = {
                                Text(
                                    text = "${preset / 60}:${String.format(Locale.US, "%02d", preset % 60)}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(totalSelected) }) {
                Text(
                    text = "$confirmLabel (${selectedMin}:${String.format(Locale.US, "%02d", selectedSec)})",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun WheelColumn(
    items: List<Int>,
    state: androidx.compose.foundation.lazy.LazyListState,
    selectedIndex: Int,
    labelFormatter: (Int) -> String,
    onItemClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = state)

    LazyColumn(
        state = state,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = 52.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.height(156.dp)
    ) {
        itemsIndexed(items) { idx, value ->
            val isSelected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clickable { onItemClick(idx) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = labelFormatter(value),
                    style = if (isSelected) {
                        MaterialTheme.typography.headlineMedium
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Normal,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier.alpha(if (isSelected) 1f else 0.45f)
                )
            }
        }
    }
}

@Composable
fun LogActivityDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, description: String, dateMillis: Long) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf(java.time.LocalDate.now()) }
    val dateFmt = remember { java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d, yyyy") }
    val suggestions = remember { listOf("Climbing", "Running", "Cycling", "Swimming", "Hiking", "Sports") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Other Activity", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Activity Title") },
                    placeholder = { Text("e.g., Climbing") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    suggestions.forEach { suggestion ->
                        FilterChip(
                            selected = title.equals(suggestion, ignoreCase = true),
                            onClick = { title = suggestion },
                            label = { Text(suggestion) }
                        )
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Short Description") },
                    placeholder = { Text("e.g., 2hrs at the climbing center") },
                    maxLines = 3,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        DatePickerDialog(
                            context,
                            { _, y, m, d -> selectedDate = java.time.LocalDate.of(y, m + 1, d) },
                            selectedDate.year,
                            selectedDate.monthValue - 1,
                            selectedDate.dayOfMonth
                        ).show()
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    val dateLabel = if (selectedDate == java.time.LocalDate.now()) {
                        "Today (${selectedDate.format(dateFmt)})"
                    } else {
                        selectedDate.format(dateFmt)
                    }
                    Text(dateLabel)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    val millis = if (selectedDate == java.time.LocalDate.now()) {
                        System.currentTimeMillis()
                    } else {
                        selectedDate.atTime(12, 0)
                            .atZone(java.time.ZoneId.systemDefault())
                            .toInstant()
                            .toEpochMilli()
                    }
                    onSave(title, description, millis)
                }
            ) {
                Text("Save Activity", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
