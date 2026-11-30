package com.ironlog.app.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ironlog.app.data.local.entity.WorkoutWithDetails
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.AnalyticsEngine
import com.ironlog.app.ui.components.AchievementBadgesRow
import com.ironlog.app.ui.components.GymBadge
import com.ironlog.app.ui.components.MetricCard
import com.ironlog.app.ui.components.PrBadge
import com.ironlog.app.ui.components.SetTypePill
import com.ironlog.app.ui.components.TagChip
import com.ironlog.app.ui.components.WorkoutAchievementSummaryRow
import com.ironlog.app.ui.theme.ClusterCyan
import com.ironlog.app.ui.theme.EmeraldGreen
import com.ironlog.app.ui.theme.GoldPr
import com.ironlog.app.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutDetailScreen(
    detail: WorkoutWithDetails?,
    allWorkouts: List<WorkoutWithDetails> = emptyList(),
    availableGyms: List<String>,
    unit: WeightUnit,
    userBodyweightKg: Double,
    onBack: () -> Unit,
    onStartAgain: (Long) -> Unit,
    onSaveAsRoutine: (Long, String) -> Unit,
    onUpdateMeta: (Long, String, String, String, Double?) -> Unit,
    onDelete: (Long) -> Unit,
    onExerciseClick: (Long) -> Unit
) {
    if (detail == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Workout") },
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
                Text("Workout not found.")
            }
        }
        return
    }

    val workout = detail.workout
    val workoutBwKg = workout.bodyweightKg ?: userBodyweightKg
    val achievements = remember(allWorkouts, userBodyweightKg) {
        AnalyticsEngine.computeAchievements(allWorkouts, userBodyweightKg)
    }
    val workoutCounts = achievements.countsForWorkout(workout.id)
    val totalAchievements = workoutCounts.values.sum().takeIf { it > 0 } ?: workout.prCount
    val duration = (workout.endTimeMillis - workout.startTimeMillis).coerceAtLeast(0L)
    val sortedExercises = remember(detail) {
        detail.exercises.sortedBy { it.workoutExercise.orderIndex }
    }

    var menuExpanded by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showSaveRoutineDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = workout.title,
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
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More")
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Edit Title & Notes") },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    showEditDialog = true
                                }
                            )
                            if (!AnalyticsEngine.isActivityLog(detail)) {
                                DropdownMenuItem(
                                    text = { Text("Save as Routine") },
                                    leadingIcon = { Icon(Icons.Default.BookmarkAdd, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        showSaveRoutineDialog = true
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Delete Workout", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    showDeleteConfirm = true
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${Formatters.formatDate(workout.startTimeMillis)} • ${Formatters.formatTime(workout.startTimeMillis)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (AnalyticsEngine.isActivityLog(detail)) {
                            TagChip(text = "Activity", color = ClusterCyan)
                        }
                        if (workout.gymName.isNotBlank()) {
                            GymBadge(gymName = workout.gymName)
                        }
                        workout.bodyweightKg?.let { bw ->
                            TagChip(
                                text = "BW: ${Formatters.formatWeight(bw, unit)}",
                                color = EmeraldGreen
                            )
                        }
                    }
                }
                if (workout.notes.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    if (AnalyticsEngine.isActivityLog(detail)) {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Text(
                                text = workout.notes,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        Text(
                            text = workout.notes,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            if (!AnalyticsEngine.isActivityLog(detail)) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricCard(
                            label = "Duration",
                            value = Formatters.formatDurationMillis(duration),
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            label = "Volume",
                            value = Formatters.formatVolume(workout.totalVolumeKg, unit),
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
                            label = "Total Sets",
                            value = workout.totalSets.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            label = "Records",
                            value = "$totalAchievements PR",
                            accentColor = GoldPr,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (workoutCounts.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        WorkoutAchievementSummaryRow(workoutCounts)
                    }
                }

                item {
                    Button(
                        onClick = { onStartAgain(workout.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Repeat This Workout", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            items(sortedExercises, key = { it.workoutExercise.id }) { ex ->
                Card(
                    onClick = { onExerciseClick(ex.exercise.id) },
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
                                text = ex.exercise.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            val sessBadges = achievements.achievementsForSession(workout.id, ex.exercise.id)
                            if (sessBadges.isNotEmpty()) {
                                Spacer(Modifier.width(8.dp))
                                AchievementBadgesRow(sessBadges)
                            }
                        }
                        Text(
                            text = "${ex.exercise.muscleGroup.displayName} • ${ex.exercise.equipment.displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (ex.workoutExercise.notes.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = ex.workoutExercise.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(8.dp))

                        var workingIdx = 0
                        ex.sets.sortedBy { it.setIndex }.forEach { set ->
                            if (set.setType != SetType.WARMUP) workingIdx++
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SetTypePill(
                                        setType = set.setType,
                                        displayIndex = workingIdx.coerceAtLeast(1)
                                    )
                                    val repText = if (set.leftReps != null && set.rightReps != null) {
                                        "L:${set.leftReps} / R:${set.rightReps}"
                                    } else {
                                        "${set.reps} reps"
                                    }
                                    val setText = if (set.weightKg > 0.0) {
                                        if (ex.exercise.usesBodyweight) {
                                            "BW + ${Formatters.formatWeight(set.weightKg, unit)} × $repText"
                                        } else {
                                            "${Formatters.formatWeight(set.weightKg, unit)} × $repText"
                                        }
                                    } else if (ex.exercise.usesBodyweight) {
                                        "BW × $repText"
                                    } else {
                                        repText
                                    }
                                    Column {
                                        Text(
                                            text = setText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        val effectiveLoad = AnalyticsEngine.effectiveLoadKg(
                                            set.weightKg,
                                            ex.exercise,
                                            workoutBwKg
                                        )
                                        val perSideReps = AnalyticsEngine.effectivePerSideReps(set, ex.exercise)
                                        val details = buildList {
                                            if (set.setType == SetType.CLUSTER) {
                                                Formatters.formatClusterSummary(set.clusterReps, set.clusterRestSeconds)?.let {
                                                    add("Cluster $it")
                                                }
                                            }
                                            if (set.rpe != null) add("RPE ${Formatters.formatNumber(set.rpe.toDouble())}")
                                            val e1rm = Formatters.estimateOneRepMax(effectiveLoad, perSideReps)
                                            if (e1rm > 0.0 && set.setType != SetType.WARMUP) {
                                                add("e1RM ${Formatters.formatWeight(e1rm, unit)}")
                                            }
                                        }.joinToString(" • ")
                                        if (details.isNotBlank()) {
                                            Text(
                                                text = details,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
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

    if (showEditDialog) {
        var titleInput by remember { mutableStateOf(workout.title) }
        var gymInput by remember { mutableStateOf(workout.gymName) }
        var bwInput by remember {
            mutableStateOf(
                Formatters.formatNumber(Formatters.kgToDisplay(workoutBwKg, unit))
            )
        }
        var notesInput by remember { mutableStateOf(workout.notes) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit Workout") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = gymInput,
                        onValueChange = { gymInput = it },
                        label = { Text("Gym Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bwInput,
                        onValueChange = { v -> bwInput = v.filter { it.isDigit() || it == '.' }.take(6) },
                        label = { Text("Your Bodyweight (${unit.label}) on this workout") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notesInput,
                        onValueChange = { notesInput = it },
                        label = { Text("Notes") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateMeta(workout.id, titleInput, notesInput, gymInput, bwInput.toDoubleOrNull())
                    showEditDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSaveRoutineDialog) {
        var rName by remember { mutableStateOf(workout.title) }
        AlertDialog(
            onDismissRequest = { showSaveRoutineDialog = false },
            title = { Text("Save as Routine") },
            text = {
                OutlinedTextField(
                    value = rName,
                    onValueChange = { rName = it },
                    label = { Text("Routine Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSaveAsRoutine(workout.id, rName)
                    showSaveRoutineDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveRoutineDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Workout?") },
            text = { Text("This workout and all its logged sets will be permanently deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete(workout.id)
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
}
