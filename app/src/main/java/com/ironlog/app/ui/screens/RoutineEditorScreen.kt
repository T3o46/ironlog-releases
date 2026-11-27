package com.ironlog.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.local.entity.RoutineWithExercises
import com.ironlog.app.data.repository.RoutineExerciseDraft
import com.ironlog.app.domain.RecentExerciseStat
import com.ironlog.app.ui.components.ExerciseMovementIcon
import com.ironlog.app.ui.components.ExercisePickerDialog
import com.ironlog.app.ui.components.ExercisePreviewDialog
import com.ironlog.app.ui.components.RestTimerWheelDialog
import com.ironlog.app.util.Formatters
import java.util.UUID

private data class EditableRoutineExercise(
    val localId: String = UUID.randomUUID().toString(),
    val exercise: ExerciseEntity,
    val targetSets: String = "3",
    val targetReps: String = "8-12",
    val restSeconds: String = "90",
    val notes: String = "",
    val backupExerciseIds: List<Long> = emptyList()
)

private sealed class RoutinePickerMode {
    data object AddNew : RoutinePickerMode()
    data class SwapAt(val index: Int) : RoutinePickerMode()
    data class AddBackupAt(val index: Int) : RoutinePickerMode()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineEditorScreen(
    existingRoutine: RoutineWithExercises?,
    allExercises: List<ExerciseEntity>,
    recentExerciseUsage: Map<Long, RecentExerciseStat> = emptyMap(),
    onBack: () -> Unit,
    onSave: (id: Long?, name: String, description: String, items: List<RoutineExerciseDraft>) -> Unit
) {
    var name by remember(existingRoutine) { mutableStateOf(existingRoutine?.routine?.name ?: "") }
    var description by remember(existingRoutine) {
        mutableStateOf(existingRoutine?.routine?.description ?: "")
    }

    val exercisesById = remember(allExercises) { allExercises.associateBy { it.id } }

    val items = remember(existingRoutine) {
        mutableStateListOf<EditableRoutineExercise>().apply {
            existingRoutine?.exercises
                ?.sortedBy { it.routineExercise.orderIndex }
                ?.forEach { item ->
                    val mergedBackups = (item.routineExercise.backupExerciseIds + item.exercise.backupExerciseIds)
                        .filter { it != item.exercise.id }
                        .distinct()
                    add(
                        EditableRoutineExercise(
                            exercise = item.exercise,
                            targetSets = item.routineExercise.targetSets.toString(),
                            targetReps = item.routineExercise.targetReps,
                            restSeconds = item.routineExercise.restSeconds.toString(),
                            notes = item.routineExercise.notes,
                            backupExerciseIds = mergedBackups
                        )
                    )
                }
        }
    }

    var pickerMode by remember { mutableStateOf<RoutinePickerMode?>(null) }
    var restWheelEditIndex by remember { mutableStateOf<Int?>(null) }
    var previewExercise by remember { mutableStateOf<ExerciseEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (existingRoutine != null) "Edit Routine" else "New Routine",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(
                        enabled = name.isNotBlank() && items.isNotEmpty(),
                        onClick = {
                            onSave(
                                existingRoutine?.routine?.id,
                                name,
                                description,
                                items.map {
                                    RoutineExerciseDraft(
                                        exerciseId = it.exercise.id,
                                        targetSets = it.targetSets.toIntOrNull()?.coerceIn(1, 20) ?: 3,
                                        targetReps = it.targetReps.ifBlank { "8-12" },
                                        restSeconds = it.restSeconds.toIntOrNull()?.coerceIn(15, 600) ?: 90,
                                        notes = it.notes,
                                        backupExerciseIds = it.backupExerciseIds
                                    )
                                }
                            )
                        }
                    ) {
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Routine Name (e.g., Push Day)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Exercises (${items.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Tap ⇄ to swap an exercise in place, or add Backup exercises to swipe-swap during workouts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            itemsIndexed(items, key = { _, item -> item.localId }) { idx, item ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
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
                                    modifier = Modifier.clickable { previewExercise = item.exercise }
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${idx + 1}. ${item.exercise.name}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.exercise.muscleGroup.displayName} • ${item.exercise.equipment.displayName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { pickerMode = RoutinePickerMode.SwapAt(idx) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        Icons.Default.SwapHoriz,
                                        contentDescription = "Switch exercise",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                if (idx > 0) {
                                    IconButton(
                                        onClick = {
                                            val moved = items.removeAt(idx)
                                            items.add(idx - 1, moved)
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Default.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                                    }
                                }
                                if (idx < items.lastIndex) {
                                    IconButton(
                                        onClick = {
                                            val moved = items.removeAt(idx)
                                            items.add(idx + 1, moved)
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Default.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                                    }
                                }
                                IconButton(
                                    onClick = { items.removeAt(idx) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Remove",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = item.targetSets,
                                onValueChange = { v ->
                                    items[idx] = item.copy(targetSets = v.filter { it.isDigit() }.take(2))
                                },
                                label = { Text("Sets") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = item.targetReps,
                                onValueChange = { v ->
                                    items[idx] = item.copy(targetReps = v.take(8))
                                },
                                label = { Text("Reps") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f)
                            )
                            val restSecVal = item.restSeconds.toIntOrNull() ?: 90
                            FilledTonalButton(
                                onClick = { restWheelEditIndex = idx },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 14.dp),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .align(Alignment.CenterVertically)
                            ) {
                                Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(Formatters.formatRestSeconds(restSecVal), fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(8.dp))

                        // Backup Exercises Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Backup Exercises (${item.backupExerciseIds.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton(
                                onClick = { pickerMode = RoutinePickerMode.AddBackupAt(idx) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Backup", style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        val backupEntities = item.backupExerciseIds.mapNotNull { exercisesById[it] }
                        if (backupEntities.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(backupEntities, key = { it.id }) { backup ->
                                    InputChip(
                                        selected = false,
                                        onClick = {
                                            // Tapping backup swaps it directly into primary slot
                                            val updatedBackups = (item.backupExerciseIds.filterNot { it == backup.id } + item.exercise.id)
                                                .filter { it != backup.id }
                                                .distinct()
                                            items[idx] = item.copy(
                                                exercise = backup,
                                                backupExerciseIds = updatedBackups
                                            )
                                        },
                                        label = {
                                            Text(
                                                "${backup.name} • ${backup.equipment.displayName}",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        trailingIcon = {
                                            IconButton(
                                                onClick = {
                                                    items[idx] = item.copy(
                                                        backupExerciseIds = item.backupExerciseIds.filterNot { it == backup.id }
                                                    )
                                                },
                                                modifier = Modifier.size(18.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = "Remove backup",
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = { pickerMode = RoutinePickerMode.AddNew },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add Exercise", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    restWheelEditIndex?.let { editIdx ->
        if (editIdx in items.indices) {
            val currentSec = items[editIdx].restSeconds.toIntOrNull() ?: 90
            RestTimerWheelDialog(
                initialSeconds = currentSec,
                title = "Exercise Rest Timer",
                confirmLabel = "Set Rest",
                onDismiss = { restWheelEditIndex = null },
                onConfirm = { sec ->
                    items[editIdx] = items[editIdx].copy(restSeconds = sec.toString())
                    restWheelEditIndex = null
                }
            )
        }
    }

    previewExercise?.let { ex ->
        ExercisePreviewDialog(
            exercise = ex,
            onDismiss = { previewExercise = null }
        )
    }

    pickerMode?.let { mode ->
        val pickerTitle = when (mode) {
            RoutinePickerMode.AddNew -> "Add Exercise"
            is RoutinePickerMode.SwapAt -> "Change Exercise"
            is RoutinePickerMode.AddBackupAt -> "Add Backup Exercise"
        }
        val refExercise = when (mode) {
            RoutinePickerMode.AddNew -> null
            is RoutinePickerMode.SwapAt -> items.getOrNull(mode.index)?.exercise
            is RoutinePickerMode.AddBackupAt -> items.getOrNull(mode.index)?.exercise
        }
        val pickerSubtitle = when (mode) {
            RoutinePickerMode.AddNew -> null
            is RoutinePickerMode.SwapAt -> refExercise?.let { "Replacing: ${it.name}" }
            is RoutinePickerMode.AddBackupAt -> refExercise?.let { "Backup for: ${it.name}" }
        }
        val excludeIds = when (mode) {
            RoutinePickerMode.AddNew -> items.map { it.exercise.id }.toSet()
            is RoutinePickerMode.SwapAt -> refExercise?.let { setOf(it.id) } ?: emptySet()
            is RoutinePickerMode.AddBackupAt -> items.getOrNull(mode.index)?.let {
                (it.backupExerciseIds + it.exercise.id).toSet()
            } ?: emptySet()
        }

        ExercisePickerDialog(
            exercises = allExercises,
            title = pickerTitle,
            subtitle = pickerSubtitle,
            recentUsage = recentExerciseUsage,
            referenceExercise = refExercise,
            contextExercises = if (mode == RoutinePickerMode.AddNew) items.map { it.exercise } else emptyList(),
            excludeIds = excludeIds,
            onDismiss = { pickerMode = null },
            onSelect = { ex ->
                when (mode) {
                    RoutinePickerMode.AddNew -> {
                        items.add(
                            EditableRoutineExercise(
                                exercise = ex,
                                restSeconds = ex.defaultRestSeconds.toString(),
                                backupExerciseIds = ex.backupExerciseIds.filter { it != ex.id }
                            )
                        )
                    }
                    is RoutinePickerMode.SwapAt -> {
                        if (mode.index in items.indices) {
                            val current = items[mode.index]
                            items[mode.index] = current.copy(
                                exercise = ex,
                                backupExerciseIds = current.backupExerciseIds.filter { it != ex.id }
                            )
                        }
                    }
                    is RoutinePickerMode.AddBackupAt -> {
                        if (mode.index in items.indices) {
                            val current = items[mode.index]
                            if (ex.id != current.exercise.id) {
                                items[mode.index] = current.copy(
                                    backupExerciseIds = (current.backupExerciseIds + ex.id).distinct()
                                )
                            }
                        }
                    }
                }
                pickerMode = null
            }
        )
    }
}
