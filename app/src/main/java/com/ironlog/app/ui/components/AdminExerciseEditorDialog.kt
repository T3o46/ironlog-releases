package com.ironlog.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MovementAnimationType
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.MuscleRank
import com.ironlog.app.ui.theme.GoldPr
import com.ironlog.app.ui.theme.WarmupAmber
import kotlin.math.roundToInt

@Composable
fun AdminExerciseEditorDialog(
    exercise: ExerciseEntity,
    onDismiss: () -> Unit,
    onSave: (ExerciseEntity) -> Unit
) {
    var name by remember(exercise) { mutableStateOf(exercise.name) }
    var equipment by remember(exercise) { mutableStateOf(exercise.equipment) }
    var movementType by remember(exercise) { mutableStateOf(exercise.movementType) }
    var isUnilateral by remember(exercise) { mutableStateOf(exercise.isUnilateral) }
    var usesBodyweight by remember(exercise) { mutableStateOf(exercise.usesBodyweight) }
    var bwFactor by remember(exercise) {
        mutableFloatStateOf(
            (if (exercise.bodyweightFactor > 0.0) exercise.bodyweightFactor else 1.0).toFloat()
        )
    }

    val ranks = remember(exercise) {
        mutableStateListOf<MuscleRank>().apply {
            addAll(exercise.effectiveMuscleRanks())
        }
    }

    val availableToAdd = MuscleGroup.entries.filter { mg ->
        ranks.none { it.muscleGroup == mg }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Admin Exercise Editor",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        TagChip(text = "ADMIN", color = WarmupAmber)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Exercise Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Muscle Activation Ranking Editor
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Ranked Target Muscles (#1 = Hit Hardest)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )

                            ranks.forEachIndexed { idx, item ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (idx == 0) GoldPr.copy(alpha = 0.22f)
                                                        else MaterialTheme.colorScheme.primaryContainer
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "#${idx + 1}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (idx == 0) GoldPr else MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = item.muscleGroup.displayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "${item.activationPercent}%",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = muscleAccentColor(item.muscleGroup)
                                            )
                                            if (idx > 0) {
                                                IconButton(
                                                    onClick = {
                                                        val moved = ranks.removeAt(idx)
                                                        ranks.add(idx - 1, moved)
                                                        for (k in ranks.indices) {
                                                            ranks[k] = ranks[k].copy(rank = k + 1)
                                                        }
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                                                }
                                            }
                                            if (idx < ranks.lastIndex) {
                                                IconButton(
                                                    onClick = {
                                                        val moved = ranks.removeAt(idx)
                                                        ranks.add(idx + 1, moved)
                                                        for (k in ranks.indices) {
                                                            ranks[k] = ranks[k].copy(rank = k + 1)
                                                        }
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                                                }
                                            }
                                            if (ranks.size > 1) {
                                                IconButton(
                                                    onClick = {
                                                        ranks.removeAt(idx)
                                                        for (k in ranks.indices) {
                                                            ranks[k] = ranks[k].copy(rank = k + 1)
                                                        }
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = "Remove",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Slider(
                                        value = item.activationPercent.toFloat(),
                                        onValueChange = { v ->
                                            val snapped = ((v / 5f).roundToInt() * 5).coerceIn(10, 100)
                                            ranks[idx] = item.copy(activationPercent = snapped)
                                        },
                                        valueRange = 10f..100f
                                    )
                                }
                            }

                            if (availableToAdd.isNotEmpty()) {
                                Text(
                                    text = "Add Muscle Target:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    contentPadding = PaddingValues(vertical = 2.dp)
                                ) {
                                    items(availableToAdd) { group ->
                                        FilterChip(
                                            selected = false,
                                            onClick = {
                                                val nextRank = ranks.size + 1
                                                val defaultPct = (100 - (nextRank - 1) * 20).coerceAtLeast(25)
                                                ranks.add(MuscleRank(group, nextRank, defaultPct))
                                            },
                                            label = { Text("+ ${group.displayName}") }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Mechanics & Volume Settings
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Single-Arm / Unilateral (L + R)", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Shows two rep inputs (Left & Right) during workouts",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(checked = isUnilateral, onCheckedChange = { isUnilateral = it })
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Bodyweight Volume", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Adds your bodyweight to volume & PR calculations",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(checked = usesBodyweight, onCheckedChange = { usesBodyweight = it })
                            }

                            if (usesBodyweight) {
                                Text(
                                    text = "Bodyweight Load Factor: ${(bwFactor * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Slider(
                                    value = bwFactor,
                                    onValueChange = { bwFactor = ((it * 20f).roundToInt() / 20f).coerceIn(0.25f, 1.0f) },
                                    valueRange = 0.25f..1.0f
                                )
                            }
                        }
                    }

                    // Equipment & Movement Animation
                    Text("Equipment", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(Equipment.entries) { eq ->
                            FilterChip(
                                selected = equipment == eq,
                                onClick = { equipment = eq },
                                label = { Text(eq.displayName) }
                            )
                        }
                    }

                    Text("Animation Style", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(MovementAnimationType.entries) { mt ->
                            FilterChip(
                                selected = movementType == mt,
                                onClick = { movementType = mt },
                                label = { Text(mt.displayName) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = name.isNotBlank() && ranks.isNotEmpty(),
                        onClick = {
                            val finalRanks = ranks.mapIndexed { idx, r -> r.copy(rank = idx + 1) }
                            onSave(
                                exercise.copy(
                                    name = name.trim(),
                                    muscleGroup = finalRanks.first().muscleGroup,
                                    secondaryMuscleGroup = finalRanks.getOrNull(1)?.muscleGroup,
                                    muscleRanks = finalRanks,
                                    equipment = equipment,
                                    movementType = movementType,
                                    isUnilateral = isUnilateral,
                                    usesBodyweight = usesBodyweight,
                                    bodyweightFactor = if (usesBodyweight) bwFactor.toDouble() else 0.0
                                )
                            )
                        }
                    ) {
                        Text("Save Changes", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
