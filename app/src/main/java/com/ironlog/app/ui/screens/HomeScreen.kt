package com.ironlog.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ironlog.app.data.local.entity.RoutineWithExercises
import com.ironlog.app.data.local.entity.WorkoutWithDetails
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.data.preferences.UserPreferences
import com.ironlog.app.domain.AnalyticsEngine
import com.ironlog.app.domain.PrAchievementType
import com.ironlog.app.ui.components.EmptyStateView
import com.ironlog.app.ui.components.GymBadge
import com.ironlog.app.ui.components.GymFilterBar
import com.ironlog.app.ui.components.LogActivityDialog
import com.ironlog.app.ui.components.PrBadge
import com.ironlog.app.ui.components.TagChip
import com.ironlog.app.ui.components.WorkoutAchievementSummaryRow
import com.ironlog.app.ui.theme.ClusterCyan
import com.ironlog.app.ui.theme.GoldPr
import com.ironlog.app.ui.theme.WarmupAmber
import com.ironlog.app.util.Formatters

@Composable
fun HomeScreen(
    workouts: List<WorkoutWithDetails>,
    routines: List<RoutineWithExercises>,
    availableGyms: List<String>,
    preferences: UserPreferences,
    hasActiveWorkout: Boolean,
    onStartEmptyWorkout: () -> Unit,
    onStartRoutine: (Long) -> Unit,
    onLogActivity: (title: String, description: String, dateMillis: Long) -> Unit = { _, _, _ -> },
    onWorkoutClick: (Long) -> Unit,
    onResumeActiveWorkout: () -> Unit
) {
    var selectedGyms by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showLogActivityDialog by remember { mutableStateOf(false) }
    val filteredWorkouts = remember(workouts, selectedGyms) {
        AnalyticsEngine.filterWorkoutsByGyms(workouts, selectedGyms)
    }
    val stats = remember(filteredWorkouts) { AnalyticsEngine.computeOverviewStats(filteredWorkouts) }
    val achievements = remember(workouts, preferences.userBodyweightKg) {
        AnalyticsEngine.computeAchievements(workouts, preferences.userBodyweightKg)
    }
    val unit = preferences.weightUnit

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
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
                            text = "IronLog",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (preferences.isAdminMode) {
                            TagChip(text = "ADMIN", color = WarmupAmber)
                        }
                    }
                    Text(
                        text = "Track every rep. Beat yesterday.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = { showLogActivityDialog = true },
                        modifier = Modifier.size(40.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.EventNote,
                            contentDescription = "Log Activity",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Button(
                        onClick = if (hasActiveWorkout) onResumeActiveWorkout else onStartEmptyWorkout,
                        modifier = Modifier.height(40.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                    ) {
                        Icon(
                            imageVector = if (hasActiveWorkout) Icons.Default.PlayArrow else Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (hasActiveWorkout) "Resume" else "Start",
                            maxLines = 1,
                            softWrap = false,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Lifetime Summary Strip (no weekly counter)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MiniStat("Workouts", stats.totalWorkouts.toString())
                    MiniStat("Total Volume", Formatters.formatVolume(stats.totalVolumeKg, unit))
                    MiniStat("Total PRs", stats.totalPrs.toString())
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(WarmupAmber.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalFireDepartment,
                            contentDescription = null,
                            tint = WarmupAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${stats.currentStreakWeeks}w",
                            style = MaterialTheme.typography.labelLarge,
                            color = WarmupAmber,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Quick-Start Routines
        if (routines.isNotEmpty()) {
            item {
                Text(
                    text = "Quick Start Routine",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(routines.take(5), key = { it.routine.id }) { item ->
                        Card(
                            modifier = Modifier
                                .width(205.dp)
                                .clickable { onStartRoutine(item.routine.id) },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = item.routine.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${item.exercises.size} exercises",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Start Routine",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Workouts Feed
        item {
            Text(
                text = "Recent Workouts",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (availableGyms.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                GymFilterBar(
                    gyms = availableGyms,
                    selectedGyms = selectedGyms,
                    onSelectedGymsChange = { selectedGyms = it }
                )
            }
        }

        if (filteredWorkouts.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    EmptyStateView(
                        icon = Icons.Default.FitnessCenter,
                        title = if (selectedGyms.isNotEmpty()) {
                            "No workouts at ${AnalyticsEngine.formatSelectedGymsLabel(selectedGyms, availableGyms)} yet"
                        } else {
                            "No workouts logged yet"
                        },
                        subtitle = "Tap Start or pick a routine above to log your first session."
                    )
                }
            }
        } else {
            items(filteredWorkouts, key = { it.workout.id }) { detail ->
                WorkoutFeedCard(
                    detail = detail,
                    unit = unit,
                    workoutAchievementCounts = achievements.countsForWorkout(detail.workout.id),
                    onClick = { onWorkoutClick(detail.workout.id) }
                )
            }
        }
    }

    if (showLogActivityDialog) {
        LogActivityDialog(
            onDismiss = { showLogActivityDialog = false },
            onSave = { title, desc, dateMillis ->
                showLogActivityDialog = false
                onLogActivity(title, desc, dateMillis)
            }
        )
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun WorkoutFeedCard(
    detail: WorkoutWithDetails,
    unit: WeightUnit,
    workoutAchievementCounts: Map<PrAchievementType, Int> = emptyMap(),
    onClick: () -> Unit
) {
    val w = detail.workout
    val isActivity = AnalyticsEngine.isActivityLog(detail)
    val duration = (w.endTimeMillis - w.startTimeMillis).coerceAtLeast(0L)
    val sortedExercises = remember(detail) {
        detail.exercises.sortedBy { it.workoutExercise.orderIndex }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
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
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = w.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isActivity) {
                            TagChip(text = "Activity", color = ClusterCyan)
                        } else if (w.gymName.isNotBlank()) {
                            GymBadge(gymName = w.gymName)
                        }
                    }
                    Text(
                        text = "${Formatters.formatDate(w.startTimeMillis)} • ${Formatters.formatTime(w.startTimeMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (workoutAchievementCounts.isEmpty() && w.prCount > 0) {
                    PrBadge(text = "${w.prCount} PR")
                }
            }
            if (workoutAchievementCounts.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                WorkoutAchievementSummaryRow(workoutAchievementCounts)
            }

            Spacer(Modifier.height(10.dp))

            if (isActivity) {
                if (w.notes.isNotBlank()) {
                    Text(
                        text = w.notes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    MiniStat("Time", Formatters.formatDurationMillis(duration))
                    MiniStat("Volume", Formatters.formatVolume(w.totalVolumeKg, unit))
                    MiniStat("Sets", w.totalSets.toString())
                }
            }

            if (sortedExercises.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(10.dp))

                sortedExercises.take(4).forEach { ex ->
                    val completed = ex.sets.filter { it.isCompleted }
                    val bestSet = completed.maxByOrNull { it.weightKg * (1 + it.reps / 30.0) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${completed.size} × ${ex.exercise.name}",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (bestSet != null && bestSet.reps > 0) {
                            Spacer(Modifier.width(8.dp))
                            val repDisplay = if (bestSet.leftReps != null && bestSet.rightReps != null) {
                                "L${bestSet.leftReps}/R${bestSet.rightReps}"
                            } else {
                                "${bestSet.reps}"
                            }
                            Text(
                                text = if (bestSet.weightKg > 0.0) {
                                    "${Formatters.formatWeight(bestSet.weightKg, unit)} × $repDisplay"
                                } else {
                                    "$repDisplay reps"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (bestSet.isPr) GoldPr else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (bestSet.isPr) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
                if (sortedExercises.size > 4) {
                    Text(
                        text = "+${sortedExercises.size - 4} more exercises",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}
