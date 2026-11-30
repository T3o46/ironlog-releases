package com.ironlog.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Repeat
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.local.entity.RoutineWithExercises
import com.ironlog.app.data.model.RoutinePlannedSet
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.data.repository.RoutineExerciseDraft
import com.ironlog.app.domain.RecentExerciseStat
import com.ironlog.app.ui.components.ExerciseMovementIcon
import com.ironlog.app.ui.components.ExercisePickerDialog
import com.ironlog.app.ui.components.ExercisePreviewDialog
import com.ironlog.app.ui.components.RestTimerWheelDialog
import com.ironlog.app.ui.components.SetTypePill
import com.ironlog.app.ui.components.TagChip
import com.ironlog.app.ui.theme.ClusterCyan
import com.ironlog.app.ui.theme.DropSetPurple
import com.ironlog.app.util.Formatters
import java.util.UUID

private data class EditableRoutineSet(
    val localId: String = UUID.randomUUID().toString(),
    val setType: SetType = SetType.NORMAL,
    val weightText: String = "",
    val repsText: String = "8-12",
    val rpeText: String = "",
    val clusterMiniSets: Int = 4,
    val clusterRepsPerMini: Int = 1,
    val clusterIntraRestSeconds: Int = 30
)

private data class EditableRoutineExercise(
    val localId: String = UUID.randomUUID().toString(),
    val exercise: ExerciseEntity,
    val restSeconds: Int = 90,
    val notes: String = "",
    val backupExerciseIds: List<Long> = emptyList(),
    val sets: List<EditableRoutineSet> = List(3) { EditableRoutineSet() }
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
    unit: WeightUnit = WeightUnit.KG,
    onBack: () -> Unit,
    onSave: (id: Long?, name: String, description: String, items: List<RoutineExerciseDraft>) -> Unit
) {
    var name by remember(existingRoutine) { mutableStateOf(existingRoutine?.routine?.name ?: "") }
    var description by remember(existingRoutine) {
        mutableStateOf(existingRoutine?.routine?.description ?: "")
    }

    val exercisesById = remember(allExercises) { allExercises.associateBy { it.id } }

    val items = remember(existingRoutine, unit) {
        mutableStateListOf<EditableRoutineExercise>().apply {
            existingRoutine?.exercises
                ?.sortedBy { it.routineExercise.orderIndex }
                ?.forEach { item ->
                    val mergedBackups = (item.routineExercise.backupExerciseIds + item.exercise.backupExerciseIds)
                        .filter { it != item.exercise.id }
                        .distinct()
                    val planned = item.routineExercise.plannedSets
                    val hydratedSets = if (planned.isNotEmpty()) {
                        planned.map { ps ->
                            EditableRoutineSet(
                                setType = ps.setType,
                                weightText = ps.targetWeightKg?.takeIf { it > 0.0 }?.let {
                                    Formatters.formatNumber(Formatters.kgToDisplay(it, unit))
                                } ?: "",
                                repsText = ps.targetReps.ifBlank { "8-12" },
                                rpeText = ps.targetRpe?.let { Formatters.formatNumber(it.toDouble()) } ?: "",
                                clusterMiniSets = (ps.clusterMiniSets ?: 4).coerceIn(2, 10),
                                clusterRepsPerMini = (ps.clusterRepsPerMini ?: 1).coerceIn(1, 20),
                                clusterIntraRestSeconds = (ps.clusterIntraRestSeconds ?: 30).coerceIn(5, 180)
                            )
                        }
                    } else {
                        val count = item.routineExercise.targetSets.coerceIn(1, 20)
                        val reps = item.routineExercise.targetReps.ifBlank { "8-12" }
                        List(count) { EditableRoutineSet(setType = SetType.NORMAL, repsText = reps) }
                    }
                    add(
                        EditableRoutineExercise(
                            exercise = item.exercise,
                            restSeconds = item.routineExercise.restSeconds.coerceIn(15, 600),
                            notes = item.routineExercise.notes,
                            backupExerciseIds = mergedBackups,
                            sets = hydratedSets
                        )
                    )
                }
        }
    }

    var pickerMode by remember { mutableStateOf<RoutinePickerMode?>(null) }
    var restWheelEditIndex by remember { mutableStateOf<Int?>(null) }
    var clusterSetupIndex by remember { mutableStateOf<Int?>(null) }
    var clusterConfigTarget by remember { mutableStateOf<Pair<Int, EditableRoutineSet>?>(null) }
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
                                items.map { item ->
                                    val planned = item.sets.map { s ->
                                        val weightKg = s.weightText.toDoubleOrNull()?.takeIf { it > 0.0 }?.let {
                                            Formatters.displayToKg(it, unit)
                                        }
                                        val rpe = s.rpeText.toFloatOrNull()?.coerceIn(1f, 10f)
                                        RoutinePlannedSet(
                                            setType = s.setType,
                                            targetWeightKg = weightKg,
                                            targetReps = s.repsText.ifBlank { "8-12" },
                                            targetRpe = rpe,
                                            clusterMiniSets = if (s.setType == SetType.CLUSTER) s.clusterMiniSets else null,
                                            clusterRepsPerMini = if (s.setType == SetType.CLUSTER) s.clusterRepsPerMini else null,
                                            clusterIntraRestSeconds = if (s.setType == SetType.CLUSTER) s.clusterIntraRestSeconds else null
                                        )
                                    }
                                    val working = item.sets.filter { it.setType != SetType.WARMUP }
                                    val eval = working.ifEmpty { item.sets }
                                    val summaryReps = eval.map { it.repsText.trim() }
                                        .filter { it.isNotEmpty() }
                                        .distinct()
                                    val targetRepsSummary = when {
                                        summaryReps.isEmpty() -> "8-12"
                                        summaryReps.size == 1 -> summaryReps.first()
                                        else -> {
                                            val nums = summaryReps.mapNotNull { it.toIntOrNull() }
                                            if (nums.size == summaryReps.size && nums.isNotEmpty()) {
                                                "${nums.min()}-${nums.max()}"
                                            } else {
                                                summaryReps.first()
                                            }
                                        }
                                    }
                                    RoutineExerciseDraft(
                                        exerciseId = item.exercise.id,
                                        targetSets = eval.size.coerceIn(1, 20),
                                        targetReps = targetRepsSummary,
                                        restSeconds = item.restSeconds.coerceIn(15, 600),
                                        notes = item.notes,
                                        backupExerciseIds = item.backupExerciseIds,
                                        plannedSets = planned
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
                    text = "Tap any set pill to switch type (1, W, D, F, C), or tap ⋮ for Cluster Sets & rest.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            itemsIndexed(items, key = { _, item -> item.localId }) { idx, item ->
                var showMenu by remember(item.localId) { mutableStateOf(false) }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        // Exercise Header (mirrors ActiveExerciseCard)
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
                                            modifier = Modifier.clickable { restWheelEditIndex = idx }
                                        )
                                        if (item.exercise.isUnilateral) {
                                            TagChip(text = "L+R", color = DropSetPurple)
                                        }
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { pickerMode = RoutinePickerMode.SwapAt(idx) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Default.SwapHoriz,
                                        contentDescription = "Switch exercise",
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
                                                clusterSetupIndex = idx
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Rest Timer (${Formatters.formatRestSeconds(item.restSeconds)})") },
                                            leadingIcon = { Icon(Icons.Default.Timer, contentDescription = null) },
                                            onClick = {
                                                showMenu = false
                                                restWheelEditIndex = idx
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Add Backup Exercise") },
                                            leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                                            onClick = {
                                                showMenu = false
                                                pickerMode = RoutinePickerMode.AddBackupAt(idx)
                                            }
                                        )
                                        if (idx > 0) {
                                            DropdownMenuItem(
                                                text = { Text("Move Up") },
                                                leadingIcon = { Icon(Icons.Default.ArrowUpward, contentDescription = null) },
                                                onClick = {
                                                    showMenu = false
                                                    val moved = items.removeAt(idx)
                                                    items.add(idx - 1, moved)
                                                }
                                            )
                                        }
                                        if (idx < items.lastIndex) {
                                            DropdownMenuItem(
                                                text = { Text("Move Down") },
                                                leadingIcon = { Icon(Icons.Default.ArrowDownward, contentDescription = null) },
                                                onClick = {
                                                    showMenu = false
                                                    val moved = items.removeAt(idx)
                                                    items.add(idx + 1, moved)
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
                                                items.removeAt(idx)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Inline Exercise Notes (mirrors ActiveExerciseCard)
                        BasicTextField(
                            value = item.notes,
                            onValueChange = { notesText ->
                                items[idx] = item.copy(notes = notesText)
                            },
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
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

                        // Column Headers (mirrors ActiveExerciseCard)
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
                            Text(
                                "REPS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1.1f),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                "RPE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(0.75f),
                                textAlign = TextAlign.Center
                            )
                            Box(modifier = Modifier.width(24.dp))
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(6.dp))

                        var workingCounter = 0
                        item.sets.forEach { set ->
                            if (set.setType != SetType.WARMUP) workingCounter++

                            fun updateThisSet(transform: (EditableRoutineSet) -> EditableRoutineSet) {
                                items[idx] = item.copy(
                                    sets = item.sets.map { s ->
                                        if (s.localId == set.localId) transform(s) else s
                                    }
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SetTypePill(
                                    setType = set.setType,
                                    displayIndex = workingCounter.coerceAtLeast(1),
                                    onClick = { updateThisSet { it.copy(setType = it.setType.next()) } }
                                )

                                CompactNumberField(
                                    value = set.weightText,
                                    onValueChange = { v ->
                                        val cleaned = v.filter { it.isDigit() || it == '.' }.take(8)
                                        updateThisSet { it.copy(weightText = cleaned) }
                                    },
                                    placeholder = "—",
                                    keyboardType = KeyboardType.Decimal,
                                    modifier = Modifier.weight(1.1f)
                                )

                                CompactNumberField(
                                    value = set.repsText,
                                    onValueChange = { v ->
                                        val cleaned = v.filter { it.isDigit() || it == '-' }.take(7)
                                        updateThisSet { it.copy(repsText = cleaned) }
                                    },
                                    placeholder = "8-12",
                                    keyboardType = KeyboardType.Phone,
                                    modifier = Modifier.weight(1.1f)
                                )

                                CompactNumberField(
                                    value = set.rpeText,
                                    onValueChange = { v ->
                                        val cleaned = v.filter { it.isDigit() || it == '.' }.take(5)
                                        updateThisSet { it.copy(rpeText = cleaned) }
                                    },
                                    placeholder = "—",
                                    keyboardType = KeyboardType.Decimal,
                                    modifier = Modifier.weight(0.75f)
                                )

                                Box(
                                    modifier = Modifier.width(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (item.sets.size > 1) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove set",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable {
                                                    val remaining = item.sets.filterNot { it.localId == set.localId }
                                                    items[idx] = item.copy(sets = remaining.ifEmpty { listOf(EditableRoutineSet()) })
                                                }
                                        )
                                    }
                                }
                            }

                            if (set.setType == SetType.CLUSTER) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 3.dp, bottom = 3.dp)
                                        .clickable { clusterConfigTarget = idx to set },
                                    shape = RoundedCornerShape(8.dp),
                                    color = ClusterCyan.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, ClusterCyan.copy(alpha = 0.3f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val canDec = set.clusterMiniSets > 2
                                        Box(
                                            modifier = Modifier
                                                .size(width = 30.dp, height = 26.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(
                                                    MaterialTheme.colorScheme.surfaceVariant.copy(
                                                        alpha = if (canDec) 0.75f else 0.35f
                                                    )
                                                )
                                                .then(
                                                    if (canDec) Modifier.clickable {
                                                        val newMini = (set.clusterMiniSets - 1).coerceAtLeast(2)
                                                        updateThisSet {
                                                            it.copy(
                                                                clusterMiniSets = newMini,
                                                                repsText = (newMini * it.clusterRepsPerMini).toString()
                                                            )
                                                        }
                                                    } else Modifier
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "−",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = if (canDec) ClusterCyan else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .horizontalScroll(rememberScrollState()),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            val pattern = List(set.clusterMiniSets) { set.clusterRepsPerMini }.joinToString("+")
                                            Text(
                                                text = "Cluster: $pattern • ${set.clusterIntraRestSeconds}s intra",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = ClusterCyan,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            val canInc = set.clusterMiniSets < 10
                                            Box(
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(
                                                        MaterialTheme.colorScheme.surfaceVariant.copy(
                                                            alpha = if (canInc) 0.75f else 0.35f
                                                        )
                                                    )
                                                    .then(
                                                        if (canInc) Modifier.clickable {
                                                            val newMini = (set.clusterMiniSets + 1).coerceAtMost(10)
                                                            updateThisSet {
                                                                it.copy(
                                                                    clusterMiniSets = newMini,
                                                                    repsText = (newMini * it.clusterRepsPerMini).toString()
                                                                )
                                                            }
                                                        } else Modifier
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "+",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (canInc) ClusterCyan else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .height(26.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(ClusterCyan.copy(alpha = 0.16f))
                                                .clickable { clusterConfigTarget = idx to set }
                                                .padding(horizontal = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "Edit",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = ClusterCyan,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                        }

                        FilledTonalButton(
                            onClick = {
                                val last = item.sets.lastOrNull()
                                val nextSet = if (last?.setType == SetType.CLUSTER) {
                                    EditableRoutineSet(
                                        setType = SetType.CLUSTER,
                                        weightText = last.weightText,
                                        repsText = last.repsText,
                                        rpeText = last.rpeText,
                                        clusterMiniSets = last.clusterMiniSets,
                                        clusterRepsPerMini = last.clusterRepsPerMini,
                                        clusterIntraRestSeconds = last.clusterIntraRestSeconds
                                    )
                                } else {
                                    EditableRoutineSet(
                                        setType = SetType.NORMAL,
                                        weightText = last?.weightText ?: "",
                                        repsText = last?.repsText ?: "8-12",
                                        rpeText = ""
                                    )
                                }
                                items[idx] = item.copy(sets = item.sets + nextSet)
                            },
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

                        // Backup Exercises (when configured)
                        val backupEntities = item.backupExerciseIds.mapNotNull { exercisesById[it] }
                        if (backupEntities.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Backup Exercises (${backupEntities.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(backupEntities, key = { it.id }) { backup ->
                                    InputChip(
                                        selected = false,
                                        onClick = {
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
            RestTimerWheelDialog(
                initialSeconds = items[editIdx].restSeconds,
                title = "Exercise Rest Timer",
                confirmLabel = "Set Rest",
                onDismiss = { restWheelEditIndex = null },
                onConfirm = { sec ->
                    items[editIdx] = items[editIdx].copy(restSeconds = sec)
                    restWheelEditIndex = null
                }
            )
        }
    }

    clusterSetupIndex?.let { editIdx ->
        if (editIdx in items.indices) {
            val targetItem = items[editIdx]
            ClusterProgramDialog(
                exerciseName = targetItem.exercise.name,
                onDismiss = { clusterSetupIndex = null },
                onConfirm = { setCount, miniSets, repsPerMini, intraRestSec, interRestSec ->
                    val existingWeight = targetItem.sets.firstOrNull { it.weightText.isNotBlank() }?.weightText ?: ""
                    val warmups = targetItem.sets.filter { it.setType == SetType.WARMUP }
                    val generated = List(setCount.coerceIn(1, 10)) {
                        EditableRoutineSet(
                            setType = SetType.CLUSTER,
                            weightText = existingWeight,
                            repsText = (miniSets * repsPerMini).toString(),
                            clusterMiniSets = miniSets,
                            clusterRepsPerMini = repsPerMini,
                            clusterIntraRestSeconds = intraRestSec
                        )
                    }
                    items[editIdx] = targetItem.copy(
                        restSeconds = interRestSec,
                        sets = warmups + generated
                    )
                    clusterSetupIndex = null
                }
            )
        }
    }

    clusterConfigTarget?.let { (editIdx, targetSet) ->
        if (editIdx in items.indices) {
            RoutineClusterSetConfigDialog(
                set = targetSet,
                onDismiss = { clusterConfigTarget = null },
                onConfirm = { miniSets, repsPerMini, intraRestSec, applyAll ->
                    val current = items[editIdx]
                    items[editIdx] = current.copy(
                        sets = current.sets.map { s ->
                            if (s.localId == targetSet.localId || (applyAll && s.setType == SetType.CLUSTER)) {
                                s.copy(
                                    clusterMiniSets = miniSets,
                                    clusterRepsPerMini = repsPerMini,
                                    clusterIntraRestSeconds = intraRestSec,
                                    repsText = (miniSets * repsPerMini).toString()
                                )
                            } else s
                        }
                    )
                    clusterConfigTarget = null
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
                                restSeconds = ex.defaultRestSeconds.coerceIn(15, 600),
                                backupExerciseIds = ex.backupExerciseIds.filter { it != ex.id },
                                sets = List(3) { EditableRoutineSet() }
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

@Composable
private fun RoutineClusterSetConfigDialog(
    set: EditableRoutineSet,
    onDismiss: () -> Unit,
    onConfirm: (miniSets: Int, repsPerMini: Int, intraRestSec: Int, applyAll: Boolean) -> Unit
) {
    var miniSets by remember(set.localId) { mutableIntStateOf(set.clusterMiniSets) }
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
                        text = "Apply to all cluster sets",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(miniSets, repsPerMini, intraRestSec, applyAll) },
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
