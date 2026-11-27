package com.ironlog.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.domain.RecentExerciseStat
import com.ironlog.app.ui.theme.EmeraldGreen

enum class ExerciseSortMode(val displayName: String) {
    FREQUENTLY_USED("Most Used"),
    RECENTLY_USED("Recent"),
    ALPHABETICAL("A–Z")
}

object ExerciseFilterSorter {
    fun filterAndSort(
        exercises: List<ExerciseEntity>,
        query: String,
        selectedMuscle: MuscleGroup?,
        selectedEquipment: Equipment?,
        sortMode: ExerciseSortMode,
        usageStats: Map<Long, RecentExerciseStat>
    ): List<ExerciseEntity> {
        val filtered = exercises.filter { ex ->
            val matchQ = query.isBlank() ||
                ex.name.contains(query, ignoreCase = true) ||
                ex.muscleGroup.displayName.contains(query, ignoreCase = true) ||
                ex.equipment.displayName.contains(query, ignoreCase = true)
            val matchM = selectedMuscle == null ||
                ex.effectiveMuscleRanks().any { it.muscleGroup == selectedMuscle }
            val matchE = selectedEquipment == null || ex.equipment == selectedEquipment
            matchQ && matchM && matchE
        }

        return when (sortMode) {
            ExerciseSortMode.FREQUENTLY_USED -> filtered.sortedWith(
                compareByDescending<ExerciseEntity> { usageStats[it.id]?.sessionCount ?: 0 }
                    .thenByDescending { usageStats[it.id]?.lastUsedMillis ?: 0L }
                    .thenBy { it.name.lowercase() }
            )
            ExerciseSortMode.RECENTLY_USED -> filtered.sortedWith(
                compareByDescending<ExerciseEntity> { usageStats[it.id]?.lastUsedMillis ?: 0L }
                    .thenByDescending { usageStats[it.id]?.sessionCount ?: 0 }
                    .thenBy { it.name.lowercase() }
            )
            ExerciseSortMode.ALPHABETICAL -> filtered.sortedBy { it.name.lowercase() }
        }
    }
}

@Composable
fun FilterPickerButton(
    label: String,
    isActive: Boolean,
    leadingIcon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isActive) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surface
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        leadingIcon()
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
            color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.Default.KeyboardArrowDown,
            contentDescription = null,
            tint = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Hevy-style anatomical body-part silhouette icon highlighting the specific target muscle group.
 */
@Composable
fun MuscleGroupBadgeIcon(
    muscleGroup: MuscleGroup?,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp
) {
    val accent = muscleGroup?.let { muscleAccentColor(it) } ?: MaterialTheme.colorScheme.primary
    val baseBody = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)
    val bg = accent.copy(alpha = 0.14f)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(size * 0.14f)) {
            drawAnatomicalMuscleIcon(
                group = muscleGroup,
                bodyColor = baseBody,
                highlightColor = accent
            )
        }
    }
}

/**
 * Hevy-style crisp gym equipment icon drawn cleanly for every equipment category.
 */
@Composable
fun EquipmentBadgeIcon(
    equipment: Equipment?,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp
) {
    val accent = MaterialTheme.colorScheme.primary
    val fg = if (equipment == null) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
    val bg = if (equipment == null) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(size * 0.20f)) {
            drawEquipmentGlyph(
                equipment = equipment,
                color = fg,
                accentColor = accent
            )
        }
    }
}

@Composable
fun MuscleFilterDialog(
    selectedMuscle: MuscleGroup?,
    exercises: List<ExerciseEntity>,
    onDismiss: () -> Unit,
    onSelect: (MuscleGroup?) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.80f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Filter by Muscle",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Spacer(Modifier.height(6.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    item(key = "all_muscles") {
                        FilterIconOptionRow(
                            title = "All Muscles",
                            subtitle = "${exercises.size} exercises",
                            selected = selectedMuscle == null,
                            leadingIcon = { MuscleGroupBadgeIcon(muscleGroup = null, size = 44.dp) },
                            onClick = { onSelect(null) }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }

                    items(MuscleGroup.entries, key = { it.name }) { group ->
                        val count = exercises.count { ex ->
                            ex.effectiveMuscleRanks().any { it.muscleGroup == group }
                        }
                        FilterIconOptionRow(
                            title = group.displayName,
                            subtitle = "$count exercises",
                            selected = selectedMuscle == group,
                            leadingIcon = { MuscleGroupBadgeIcon(muscleGroup = group, size = 44.dp) },
                            onClick = { onSelect(group) }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun EquipmentFilterDialog(
    selectedEquipment: Equipment?,
    exercises: List<ExerciseEntity>,
    onDismiss: () -> Unit,
    onSelect: (Equipment?) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.76f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Filter by Equipment",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Spacer(Modifier.height(6.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    item(key = "all_equipment") {
                        FilterIconOptionRow(
                            title = "All Equipment",
                            subtitle = "${exercises.size} exercises",
                            selected = selectedEquipment == null,
                            leadingIcon = { EquipmentBadgeIcon(equipment = null, size = 44.dp) },
                            onClick = { onSelect(null) }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }

                    items(Equipment.entries, key = { it.name }) { eq ->
                        val count = exercises.count { it.equipment == eq }
                        FilterIconOptionRow(
                            title = eq.displayName,
                            subtitle = "$count exercises",
                            selected = selectedEquipment == eq,
                            leadingIcon = { EquipmentBadgeIcon(equipment = eq, size = 44.dp) },
                            onClick = { onSelect(eq) }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterIconOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    leadingIcon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leadingIcon()
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(EmeraldGreen),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

private fun DrawScope.drawAnatomicalMuscleIcon(
    group: MuscleGroup?,
    bodyColor: Color,
    highlightColor: Color
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f

    val isAll = group == null || group == MuscleGroup.FULL_BODY

    // Head
    drawCircle(
        color = if (isAll) highlightColor.copy(alpha = 0.7f) else bodyColor,
        radius = w * 0.115f,
        center = Offset(cx, h * 0.13f)
    )

    // Torso base
    val torsoColor = if (isAll) highlightColor.copy(alpha = 0.85f) else bodyColor
    drawRoundRect(
        color = torsoColor,
        topLeft = Offset(cx - w * 0.17f, h * 0.25f),
        size = Size(w * 0.34f, h * 0.31f),
        cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
    )

    // Upper arms
    val armW = w * 0.095f
    drawRoundRect(
        color = torsoColor,
        topLeft = Offset(cx - w * 0.30f, h * 0.27f),
        size = Size(armW, h * 0.18f),
        cornerRadius = CornerRadius(armW * 0.5f, armW * 0.5f)
    )
    drawRoundRect(
        color = torsoColor,
        topLeft = Offset(cx + w * 0.205f, h * 0.27f),
        size = Size(armW, h * 0.18f),
        cornerRadius = CornerRadius(armW * 0.5f, armW * 0.5f)
    )

    // Forearms
    val forearmW = w * 0.08f
    drawRoundRect(
        color = torsoColor,
        topLeft = Offset(cx - w * 0.31f, h * 0.44f),
        size = Size(forearmW, h * 0.16f),
        cornerRadius = CornerRadius(forearmW * 0.5f, forearmW * 0.5f)
    )
    drawRoundRect(
        color = torsoColor,
        topLeft = Offset(cx + w * 0.23f, h * 0.44f),
        size = Size(forearmW, h * 0.16f),
        cornerRadius = CornerRadius(forearmW * 0.5f, forearmW * 0.5f)
    )

    // Upper legs (thighs)
    val thighW = w * 0.13f
    drawRoundRect(
        color = torsoColor,
        topLeft = Offset(cx - w * 0.16f, h * 0.55f),
        size = Size(thighW, h * 0.22f),
        cornerRadius = CornerRadius(thighW * 0.45f, thighW * 0.45f)
    )
    drawRoundRect(
        color = torsoColor,
        topLeft = Offset(cx + w * 0.03f, h * 0.55f),
        size = Size(thighW, h * 0.22f),
        cornerRadius = CornerRadius(thighW * 0.45f, thighW * 0.45f)
    )

    // Lower legs (calves)
    val calfW = w * 0.10f
    drawRoundRect(
        color = torsoColor,
        topLeft = Offset(cx - w * 0.145f, h * 0.76f),
        size = Size(calfW, h * 0.19f),
        cornerRadius = CornerRadius(calfW * 0.45f, calfW * 0.45f)
    )
    drawRoundRect(
        color = torsoColor,
        topLeft = Offset(cx + w * 0.045f, h * 0.76f),
        size = Size(calfW, h * 0.19f),
        cornerRadius = CornerRadius(calfW * 0.45f, calfW * 0.45f)
    )

    // Highlighted target muscle overlay
    when (group) {
        MuscleGroup.CHEST -> {
            drawRoundRect(
                color = highlightColor,
                topLeft = Offset(cx - w * 0.16f, h * 0.27f),
                size = Size(w * 0.145f, h * 0.11f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
            )
            drawRoundRect(
                color = highlightColor,
                topLeft = Offset(cx + w * 0.015f, h * 0.27f),
                size = Size(w * 0.145f, h * 0.11f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
            )
        }
        MuscleGroup.BACK -> {
            val path = Path().apply {
                moveTo(cx - w * 0.19f, h * 0.27f)
                lineTo(cx + w * 0.19f, h * 0.27f)
                lineTo(cx + w * 0.12f, h * 0.48f)
                lineTo(cx - w * 0.12f, h * 0.48f)
                close()
            }
            drawPath(path, color = highlightColor)
        }
        MuscleGroup.SHOULDERS -> {
            drawCircle(color = highlightColor, radius = w * 0.095f, center = Offset(cx - w * 0.22f, h * 0.30f))
            drawCircle(color = highlightColor, radius = w * 0.095f, center = Offset(cx + w * 0.22f, h * 0.30f))
        }
        MuscleGroup.BICEPS -> {
            drawOval(
                color = highlightColor,
                topLeft = Offset(cx - w * 0.31f, h * 0.31f),
                size = Size(w * 0.11f, h * 0.14f)
            )
            drawOval(
                color = highlightColor,
                topLeft = Offset(cx + w * 0.20f, h * 0.31f),
                size = Size(w * 0.11f, h * 0.14f)
            )
        }
        MuscleGroup.TRICEPS -> {
            drawRoundRect(
                color = highlightColor,
                topLeft = Offset(cx - w * 0.32f, h * 0.30f),
                size = Size(w * 0.085f, h * 0.15f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
            )
            drawRoundRect(
                color = highlightColor,
                topLeft = Offset(cx + w * 0.235f, h * 0.30f),
                size = Size(w * 0.085f, h * 0.15f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
            )
        }
        MuscleGroup.FOREARMS -> {
            drawRoundRect(
                color = highlightColor,
                topLeft = Offset(cx - w * 0.32f, h * 0.44f),
                size = Size(w * 0.095f, h * 0.17f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
            )
            drawRoundRect(
                color = highlightColor,
                topLeft = Offset(cx + w * 0.225f, h * 0.44f),
                size = Size(w * 0.095f, h * 0.17f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
            )
        }
        MuscleGroup.CORE -> {
            for (r in 0..2) {
                val y = h * (0.37f + r * 0.055f)
                drawRoundRect(
                    color = highlightColor,
                    topLeft = Offset(cx - w * 0.095f, y),
                    size = Size(w * 0.08f, h * 0.042f),
                    cornerRadius = CornerRadius(w * 0.02f, w * 0.02f)
                )
                drawRoundRect(
                    color = highlightColor,
                    topLeft = Offset(cx + w * 0.015f, y),
                    size = Size(w * 0.08f, h * 0.042f),
                    cornerRadius = CornerRadius(w * 0.02f, w * 0.02f)
                )
            }
        }
        MuscleGroup.GLUTES -> {
            drawCircle(color = highlightColor, radius = w * 0.10f, center = Offset(cx - w * 0.08f, h * 0.56f))
            drawCircle(color = highlightColor, radius = w * 0.10f, center = Offset(cx + w * 0.08f, h * 0.56f))
        }
        MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS -> {
            drawRoundRect(
                color = highlightColor,
                topLeft = Offset(cx - w * 0.165f, h * 0.56f),
                size = Size(w * 0.135f, h * 0.21f),
                cornerRadius = CornerRadius(w * 0.055f, w * 0.055f)
            )
            drawRoundRect(
                color = highlightColor,
                topLeft = Offset(cx + w * 0.03f, h * 0.56f),
                size = Size(w * 0.135f, h * 0.21f),
                cornerRadius = CornerRadius(w * 0.055f, w * 0.055f)
            )
        }
        MuscleGroup.LEGS -> {
            drawRoundRect(
                color = highlightColor,
                topLeft = Offset(cx - w * 0.165f, h * 0.55f),
                size = Size(w * 0.135f, h * 0.39f),
                cornerRadius = CornerRadius(w * 0.055f, w * 0.055f)
            )
            drawRoundRect(
                color = highlightColor,
                topLeft = Offset(cx + w * 0.03f, h * 0.55f),
                size = Size(w * 0.135f, h * 0.39f),
                cornerRadius = CornerRadius(w * 0.055f, w * 0.055f)
            )
        }
        MuscleGroup.CALVES -> {
            drawOval(
                color = highlightColor,
                topLeft = Offset(cx - w * 0.155f, h * 0.76f),
                size = Size(w * 0.115f, h * 0.18f)
            )
            drawOval(
                color = highlightColor,
                topLeft = Offset(cx + w * 0.04f, h * 0.76f),
                size = Size(w * 0.115f, h * 0.18f)
            )
        }
        MuscleGroup.CARDIO -> {
            val pulse = Path().apply {
                moveTo(cx - w * 0.24f, h * 0.40f)
                lineTo(cx - w * 0.10f, h * 0.40f)
                lineTo(cx - w * 0.03f, h * 0.28f)
                lineTo(cx + w * 0.05f, h * 0.50f)
                lineTo(cx + w * 0.12f, h * 0.40f)
                lineTo(cx + w * 0.24f, h * 0.40f)
            }
            drawPath(
                path = pulse,
                color = highlightColor,
                style = Stroke(width = w * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        MuscleGroup.FULL_BODY, null -> Unit
    }
}

private fun DrawScope.drawEquipmentGlyph(
    equipment: Equipment?,
    color: Color,
    accentColor: Color
) {
    val w = size.width
    val h = size.height
    val stroke = w * 0.10f

    when (equipment) {
        null -> {
            val gap = w * 0.14f
            val box = (w - gap) / 2f
            val r = CornerRadius(w * 0.10f, w * 0.10f)
            drawRoundRect(accentColor, Offset(0f, 0f), Size(box, box), r)
            drawRoundRect(accentColor.copy(alpha = 0.7f), Offset(box + gap, 0f), Size(box, box), r)
            drawRoundRect(accentColor.copy(alpha = 0.7f), Offset(0f, box + gap), Size(box, box), r)
            drawRoundRect(accentColor, Offset(box + gap, box + gap), Size(box, box), r)
        }
        Equipment.BARBELL -> {
            val cy = h * 0.5f
            drawLine(color, Offset(w * 0.06f, cy), Offset(w * 0.94f, cy), strokeWidth = stroke * 0.85f, cap = StrokeCap.Round)
            drawRoundRect(accentColor, Offset(w * 0.10f, h * 0.26f), Size(w * 0.10f, h * 0.48f), CornerRadius(w * 0.04f))
            drawRoundRect(color, Offset(w * 0.22f, h * 0.18f), Size(w * 0.11f, h * 0.64f), CornerRadius(w * 0.04f))
            drawRoundRect(color, Offset(w * 0.67f, h * 0.18f), Size(w * 0.11f, h * 0.64f), CornerRadius(w * 0.04f))
            drawRoundRect(accentColor, Offset(w * 0.80f, h * 0.26f), Size(w * 0.10f, h * 0.48f), CornerRadius(w * 0.04f))
        }
        Equipment.DUMBBELL -> {
            val cy = h * 0.5f
            drawLine(color, Offset(w * 0.26f, cy), Offset(w * 0.74f, cy), strokeWidth = stroke * 1.1f, cap = StrokeCap.Round)
            drawRoundRect(accentColor, Offset(w * 0.10f, h * 0.24f), Size(w * 0.18f, h * 0.52f), CornerRadius(w * 0.07f))
            drawRoundRect(accentColor, Offset(w * 0.72f, h * 0.24f), Size(w * 0.18f, h * 0.52f), CornerRadius(w * 0.07f))
        }
        Equipment.CABLE -> {
            drawLine(color, Offset(w * 0.20f, h * 0.10f), Offset(w * 0.20f, h * 0.90f), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(color, Offset(w * 0.20f, h * 0.14f), Offset(w * 0.68f, h * 0.14f), strokeWidth = stroke, cap = StrokeCap.Round)
            drawCircle(accentColor, radius = w * 0.10f, center = Offset(w * 0.68f, h * 0.22f))
            drawLine(accentColor, Offset(w * 0.68f, h * 0.30f), Offset(w * 0.68f, h * 0.68f), strokeWidth = stroke * 0.7f)
            val handle = Path().apply {
                moveTo(w * 0.50f, h * 0.80f)
                lineTo(w * 0.68f, h * 0.66f)
                lineTo(w * 0.86f, h * 0.80f)
            }
            drawPath(handle, color = color, style = Stroke(width = stroke * 0.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        Equipment.MACHINE -> {
            drawRoundRect(color, Offset(w * 0.12f, h * 0.12f), Size(w * 0.34f, h * 0.76f), CornerRadius(w * 0.06f), style = Stroke(width = stroke * 0.8f))
            for (i in 0..3) {
                val y = h * (0.28f + i * 0.14f)
                drawLine(accentColor, Offset(w * 0.18f, y), Offset(w * 0.40f, y), strokeWidth = stroke * 0.75f, cap = StrokeCap.Round)
            }
            drawLine(color, Offset(w * 0.52f, h * 0.70f), Offset(w * 0.88f, h * 0.70f), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(color, Offset(w * 0.70f, h * 0.70f), Offset(w * 0.70f, h * 0.88f), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(accentColor, Offset(w * 0.46f, h * 0.24f), Offset(w * 0.82f, h * 0.44f), strokeWidth = stroke * 0.9f, cap = StrokeCap.Round)
        }
        Equipment.SMITH_MACHINE -> {
            drawLine(color, Offset(w * 0.20f, h * 0.10f), Offset(w * 0.20f, h * 0.90f), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(color, Offset(w * 0.80f, h * 0.10f), Offset(w * 0.80f, h * 0.90f), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(color, Offset(w * 0.14f, h * 0.12f), Offset(w * 0.86f, h * 0.12f), strokeWidth = stroke * 0.8f, cap = StrokeCap.Round)
            drawLine(accentColor, Offset(w * 0.06f, h * 0.50f), Offset(w * 0.94f, h * 0.50f), strokeWidth = stroke * 1.1f, cap = StrokeCap.Round)
            drawRoundRect(accentColor, Offset(w * 0.06f, h * 0.34f), Size(w * 0.10f, h * 0.32f), CornerRadius(w * 0.03f))
            drawRoundRect(accentColor, Offset(w * 0.84f, h * 0.34f), Size(w * 0.10f, h * 0.32f), CornerRadius(w * 0.03f))
        }
        Equipment.BODYWEIGHT -> {
            val cx = w * 0.5f
            drawCircle(accentColor, radius = w * 0.14f, center = Offset(cx, h * 0.18f))
            drawLine(color, Offset(cx, h * 0.34f), Offset(cx, h * 0.64f), strokeWidth = stroke * 1.1f, cap = StrokeCap.Round)
            drawLine(color, Offset(w * 0.18f, h * 0.44f), Offset(w * 0.82f, h * 0.44f), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(color, Offset(cx, h * 0.64f), Offset(w * 0.28f, h * 0.90f), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(color, Offset(cx, h * 0.64f), Offset(w * 0.72f, h * 0.90f), strokeWidth = stroke, cap = StrokeCap.Round)
        }
        Equipment.KETTLEBELL -> {
            val cx = w * 0.5f
            drawArc(
                color = color,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(cx - w * 0.22f, h * 0.12f),
                size = Size(w * 0.44f, h * 0.36f),
                style = Stroke(width = stroke * 1.1f, cap = StrokeCap.Round)
            )
            drawCircle(accentColor, radius = w * 0.32f, center = Offset(cx, h * 0.62f))
        }
        Equipment.EZ_BAR -> {
            val zigzag = Path().apply {
                moveTo(w * 0.16f, h * 0.50f)
                lineTo(w * 0.32f, h * 0.50f)
                lineTo(w * 0.40f, h * 0.36f)
                lineTo(w * 0.50f, h * 0.58f)
                lineTo(w * 0.60f, h * 0.36f)
                lineTo(w * 0.68f, h * 0.50f)
                lineTo(w * 0.84f, h * 0.50f)
            }
            drawPath(zigzag, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawRoundRect(accentColor, Offset(w * 0.08f, h * 0.26f), Size(w * 0.12f, h * 0.48f), CornerRadius(w * 0.04f))
            drawRoundRect(accentColor, Offset(w * 0.80f, h * 0.26f), Size(w * 0.12f, h * 0.48f), CornerRadius(w * 0.04f))
        }
        Equipment.BANDS -> {
            drawOval(
                color = accentColor,
                topLeft = Offset(w * 0.12f, h * 0.24f),
                size = Size(w * 0.76f, h * 0.52f),
                style = Stroke(width = stroke * 1.1f)
            )
            drawLine(color, Offset(w * 0.32f, h * 0.28f), Offset(w * 0.68f, h * 0.72f), strokeWidth = stroke * 0.8f, cap = StrokeCap.Round)
        }
        Equipment.PLATE -> {
            val cx = w * 0.5f
            val cy = h * 0.5f
            drawCircle(accentColor, radius = w * 0.42f, center = Offset(cx, cy), style = Stroke(width = stroke * 1.7f))
            drawCircle(color, radius = w * 0.12f, center = Offset(cx, cy), style = Stroke(width = stroke * 0.9f))
        }
    }
}
