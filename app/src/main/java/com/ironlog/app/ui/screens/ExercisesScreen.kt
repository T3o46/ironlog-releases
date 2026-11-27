package com.ironlog.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MovementAnimationType
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.domain.RecentExerciseStat
import com.ironlog.app.ui.components.AdminExerciseEditorDialog
import com.ironlog.app.ui.components.EmptyStateView
import com.ironlog.app.ui.components.EquipmentBadgeIcon
import com.ironlog.app.ui.components.EquipmentFilterDialog
import com.ironlog.app.ui.components.ExerciseFilterSorter
import com.ironlog.app.ui.components.ExerciseMovementIcon
import com.ironlog.app.ui.components.ExerciseSortMode
import com.ironlog.app.ui.components.FilterPickerButton
import com.ironlog.app.ui.components.MuscleFilterDialog
import com.ironlog.app.ui.components.MuscleGroupBadgeIcon
import com.ironlog.app.ui.components.TagChip
import com.ironlog.app.ui.theme.DropSetPurple
import com.ironlog.app.ui.theme.EmeraldGreen
import com.ironlog.app.ui.theme.WarmupAmber

@Composable
fun ExercisesScreen(
    exercises: List<ExerciseEntity>,
    recentExerciseUsage: Map<Long, RecentExerciseStat> = emptyMap(),
    isAdminMode: Boolean,
    onExerciseClick: (Long) -> Unit,
    onUpdateExerciseAsAdmin: (ExerciseEntity) -> Unit,
    onCreateCustomExercise: (
        name: String,
        muscle: MuscleGroup,
        secondary: MuscleGroup?,
        equipment: Equipment,
        instructions: String,
        restSeconds: Int,
        isUnilateral: Boolean,
        usesBodyweight: Boolean,
        movementType: MovementAnimationType
    ) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedMuscle by remember { mutableStateOf<MuscleGroup?>(null) }
    var selectedEquipment by remember { mutableStateOf<Equipment?>(null) }
    var sortMode by remember { mutableStateOf(ExerciseSortMode.FREQUENTLY_USED) }
    var showMuscleDialog by remember { mutableStateOf(false) }
    var showEquipmentDialog by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingExercise by remember { mutableStateOf<ExerciseEntity?>(null) }

    val filtered = remember(exercises, query, selectedMuscle, selectedEquipment, sortMode, recentExerciseUsage) {
        ExerciseFilterSorter.filterAndSort(
            exercises = exercises,
            query = query,
            selectedMuscle = selectedMuscle,
            selectedEquipment = selectedEquipment,
            sortMode = sortMode,
            usageStats = recentExerciseUsage
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Exercises",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (isAdminMode) {
                            TagChip(text = "ADMIN", color = WarmupAmber)
                        }
                    }
                    Text(
                        text = "${filtered.size} of ${exercises.size} exercises",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FilledTonalButton(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Custom")
                }
            }

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search exercises, muscles, equipment...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(10.dp))

            // Hevy-style Filter Bar: All Equipment + All Muscles (with icons!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterPickerButton(
                    label = selectedEquipment?.displayName ?: "All Equipment",
                    isActive = selectedEquipment != null,
                    leadingIcon = { EquipmentBadgeIcon(equipment = selectedEquipment, size = 26.dp) },
                    onClick = { showEquipmentDialog = true },
                    modifier = Modifier.weight(1f)
                )
                FilterPickerButton(
                    label = selectedMuscle?.displayName ?: "All Muscles",
                    isActive = selectedMuscle != null,
                    leadingIcon = { MuscleGroupBadgeIcon(muscleGroup = selectedMuscle, size = 26.dp) },
                    onClick = { showMuscleDialog = true },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(8.dp))

            // Sort Row + Clear Filters
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { showSortMenu = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = "Sort",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Sort: ${sortMode.displayName}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        ExerciseSortMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = mode.displayName,
                                        fontWeight = if (sortMode == mode) FontWeight.Bold else FontWeight.Normal,
                                        color = if (sortMode == mode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    sortMode = mode
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }

                if (selectedMuscle != null || selectedEquipment != null) {
                    TextButton(
                        onClick = {
                            selectedMuscle = null
                            selectedEquipment = null
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear Filters", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        if (filtered.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.FitnessCenter,
                title = "No matching exercises",
                subtitle = "Try clearing your filters or create a custom exercise."
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { exercise ->
                    val topRanks = remember(exercise) {
                        exercise.effectiveMuscleRanks().take(2)
                    }
                    val usageCount = recentExerciseUsage[exercise.id]?.sessionCount ?: 0
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onExerciseClick(exercise.id) },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExerciseMovementIcon(exercise = exercise, size = 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = exercise.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (usageCount > 0) {
                                        TagChip(
                                            text = "${usageCount}×",
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (exercise.isUnilateral) {
                                        TagChip(text = "L+R", color = DropSetPurple)
                                    }
                                    if (exercise.usesBodyweight) {
                                        TagChip(text = "BW", color = EmeraldGreen)
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                val rankText = topRanks.joinToString(" • ") {
                                    "#${it.rank} ${it.muscleGroup.displayName}"
                                }
                                Text(
                                    text = "$rankText • ${exercise.equipment.displayName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isAdminMode) {
                                IconButton(onClick = { editingExercise = exercise }) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit exercise (Admin)",
                                        tint = WarmupAmber
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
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

    editingExercise?.let { target ->
        AdminExerciseEditorDialog(
            exercise = target,
            onDismiss = { editingExercise = null },
            onSave = { updated ->
                onUpdateExerciseAsAdmin(updated)
                editingExercise = null
            }
        )
    }

    if (showCreateDialog) {
        CreateCustomExerciseDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, muscle, secondary, equip, notes, rest, uni, bw, move ->
                onCreateCustomExercise(name, muscle, secondary, equip, notes, rest, uni, bw, move)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun CreateCustomExerciseDialog(
    onDismiss: () -> Unit,
    onCreate: (String, MuscleGroup, MuscleGroup?, Equipment, String, Int, Boolean, Boolean, MovementAnimationType) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var muscle by remember { mutableStateOf(MuscleGroup.CHEST) }
    var equipment by remember { mutableStateOf(Equipment.DUMBBELL) }
    var movement by remember { mutableStateOf(MovementAnimationType.GENERAL) }
    var isUnilateral by remember { mutableStateOf(false) }
    var usesBodyweight by remember { mutableStateOf(false) }
    var restSeconds by remember { mutableStateOf("90") }
    var instructions by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Custom Exercise", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Exercise Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Primary Muscle (#1)", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(MuscleGroup.entries) { group ->
                        FilterChip(
                            selected = muscle == group,
                            onClick = { muscle = group },
                            label = { Text(group.displayName) }
                        )
                    }
                }

                Text("Equipment", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(Equipment.entries) { eq ->
                        FilterChip(
                            selected = equipment == eq,
                            onClick = {
                                equipment = eq
                                if (eq == Equipment.BODYWEIGHT) usesBodyweight = true
                            },
                            label = { Text(eq.displayName) }
                        )
                    }
                }

                Text("Animation Style", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(MovementAnimationType.entries) { mt ->
                        FilterChip(
                            selected = movement == mt,
                            onClick = { movement = mt },
                            label = { Text(mt.displayName) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Single-Arm / L+R Reps", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isUnilateral, onCheckedChange = { isUnilateral = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Uses Bodyweight Volume", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = usesBodyweight, onCheckedChange = { usesBodyweight = it })
                }

                OutlinedTextField(
                    value = restSeconds,
                    onValueChange = { restSeconds = it.filter { ch -> ch.isDigit() }.take(3) },
                    label = { Text("Default Rest (seconds)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text("Instructions / Cues (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    onCreate(
                        name,
                        muscle,
                        null,
                        equipment,
                        instructions,
                        restSeconds.toIntOrNull()?.coerceIn(15, 600) ?: 90,
                        isUnilateral,
                        usesBodyweight,
                        movement
                    )
                }
            ) {
                Text("Add Exercise")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
