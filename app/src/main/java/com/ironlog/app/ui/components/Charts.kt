package com.ironlog.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ironlog.app.domain.ChartPoint
import com.ironlog.app.domain.MuscleDistributionItem
import kotlin.math.roundToInt

@Composable
fun LineTrendChart(
    points: List<ChartPoint>,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
    lineColor: Color = MaterialTheme.colorScheme.primary,
    valueFormatter: (Float) -> String = { it.roundToInt().toString() },
    emptyMessage: String = "Log workouts to see your trend",
    backgroundPoints: List<ChartPoint>? = null,
    backgroundLineColor: Color = Color(0xFF39C5CF),
    backgroundLabel: String = "BW",
    backgroundValueFormatter: ((Float) -> String)? = null
) {
    if (points.isEmpty() || points.all { it.value == 0f }) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = emptyMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val maxVal = points.maxOf { it.value }.coerceAtLeast(1f)
    val minVal = points.minOf { it.value }.coerceAtLeast(0f)
    val yMin = if (maxVal == minVal) (minVal * 0.8f).coerceAtLeast(0f) else (minVal * 0.9f).coerceAtLeast(0f)
    val yMax = if (maxVal == minVal) maxVal * 1.15f else maxVal * 1.08f
    val ySpan = (yMax - yMin).coerceAtLeast(1f)

    val bgPoints = remember(backgroundPoints, points) {
        backgroundPoints?.takeIf { it.size == points.size && it.any { p -> p.value > 0f } }
    }
    val bgFormatter = backgroundValueFormatter ?: valueFormatter
    val bgMinRaw = bgPoints?.minOf { it.value } ?: 0f
    val bgMaxRaw = bgPoints?.maxOf { it.value } ?: 0f
    val bgSpanRaw = bgMaxRaw - bgMinRaw
    val bgPad = maxOf(bgSpanRaw * 0.35f, bgMaxRaw * 0.04f, 1f)
    val bgYMin = (bgMinRaw - bgPad).coerceAtLeast(0f)
    val bgYMax = bgMaxRaw + bgPad
    val bgYSpan = (bgYMax - bgYMin).coerceAtLeast(1f)

    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val surfaceColor = MaterialTheme.colorScheme.surface

    fun nearestIndexForX(xPx: Float): Int {
        if (points.size <= 1 || canvasSize.width <= 0) return 0
        val padPx = canvasSize.width * 0.04f
        val chartW = (canvasSize.width - padPx * 2f).coerceAtLeast(1f)
        val fraction = ((xPx - padPx) / chartW).coerceIn(0f, 1f)
        return (fraction * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Header strip: shows selected point callout when tapped, or Peak/Latest by default
        val activePoint = selectedIndex?.let { points.getOrNull(it) }
        val activeBgPoint = selectedIndex?.let { bgPoints?.getOrNull(it) }
        val peakPoint = points.maxBy { it.value }
        val latestPoint = points.last()
        val peakText = "Peak: ${peakPoint.detail ?: valueFormatter(maxVal)}"
        val latestText = "Latest: ${latestPoint.detail ?: valueFormatter(latestPoint.value)}"
        val hasDetailedLabels = points.any { it.detail != null }

        if (activePoint != null) {
            val activeBadge: @Composable () -> Unit = {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(lineColor.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = activePoint.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.labelMedium,
                        color = lineColor
                    )
                    Text(
                        text = activePoint.detail ?: valueFormatter(activePoint.value),
                        style = MaterialTheme.typography.labelLarge,
                        color = lineColor,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (activeBgPoint != null) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.labelMedium,
                            color = backgroundLineColor
                        )
                        Text(
                            text = "$backgroundLabel ${bgFormatter(activeBgPoint.value)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = backgroundLineColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            if (hasDetailedLabels) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    activeBadge()
                    Text(
                        text = peakText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    activeBadge()
                    Text(
                        text = peakText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (hasDetailedLabels) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = peakText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = latestText,
                    style = MaterialTheme.typography.labelSmall,
                    color = lineColor,
                    fontWeight = FontWeight.SemiBold
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = peakText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = latestText,
                    style = MaterialTheme.typography.labelSmall,
                    color = lineColor,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (bgPoints != null) {
            Spacer(Modifier.height(4.dp))
            val rangeLabel = if (kotlin.math.abs(bgMaxRaw - bgMinRaw) < 0.05f) {
                bgFormatter(bgMaxRaw)
            } else {
                "${bgFormatter(bgMinRaw)}–${bgFormatter(bgMaxRaw)}"
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Canvas(modifier = Modifier.width(18.dp).height(4.dp)) {
                    drawLine(
                        color = backgroundLineColor.copy(alpha = 0.85f),
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f),
                        cap = StrokeCap.Round
                    )
                }
                Text(
                    text = "$backgroundLabel behind ($rangeLabel)",
                    style = MaterialTheme.typography.labelSmall,
                    color = backgroundLineColor
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .onSizeChanged { canvasSize = it }
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        val idx = nearestIndexForX(offset.x)
                        selectedIndex = if (selectedIndex == idx) null else idx
                    }
                }
                .pointerInput(points) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            selectedIndex = nearestIndexForX(offset.x)
                        },
                        onHorizontalDrag = { change, _ ->
                            selectedIndex = nearestIndexForX(change.position.x)
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val padTop = 14.dp.toPx()
                val padBottom = 10.dp.toPx()
                val padHorizontal = size.width * 0.04f
                val chartW = (size.width - padHorizontal * 2).coerceAtLeast(1f)
                val chartH = (size.height - padTop - padBottom).coerceAtLeast(1f)

                // Horizontal grid lines
                for (i in 0..3) {
                    val y = padTop + chartH * (i / 3f)
                    drawLine(
                        color = gridColor,
                        start = Offset(padHorizontal, y),
                        end = Offset(size.width - padHorizontal, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Background bodyweight curve (drawn behind the primary lift curve)
                val selIdx = selectedIndex
                if (bgPoints != null) {
                    val bgBandTop = padTop + chartH * 0.15f
                    val bgBandH = (chartH * 0.85f).coerceAtLeast(1f)
                    val bgCoords = bgPoints.mapIndexed { index, pt ->
                        val x = if (bgPoints.size == 1) {
                            padHorizontal + chartW / 2f
                        } else {
                            padHorizontal + chartW * (index.toFloat() / (bgPoints.size - 1).toFloat())
                        }
                        val norm = ((pt.value - bgYMin) / bgYSpan).coerceIn(0f, 1f)
                        val y = bgBandTop + bgBandH * (1f - norm)
                        Offset(x, y)
                    }

                    if (bgCoords.size >= 2) {
                        val bgLinePath = Path().apply {
                            moveTo(bgCoords.first().x, bgCoords.first().y)
                            for (i in 1 until bgCoords.size) {
                                val prev = bgCoords[i - 1]
                                val curr = bgCoords[i]
                                val midX = (prev.x + curr.x) / 2f
                                cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                            }
                        }
                        val bgFillPath = Path().apply {
                            addPath(bgLinePath)
                            lineTo(bgCoords.last().x, padTop + chartH)
                            lineTo(bgCoords.first().x, padTop + chartH)
                            close()
                        }
                        drawPath(
                            path = bgFillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(backgroundLineColor.copy(alpha = 0.14f), Color.Transparent),
                                startY = bgBandTop,
                                endY = padTop + chartH
                            )
                        )
                        drawPath(
                            path = bgLinePath,
                            color = backgroundLineColor.copy(alpha = 0.72f),
                            style = Stroke(
                                width = 1.8.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                            )
                        )
                    }

                    bgCoords.forEachIndexed { idx, pt ->
                        if (idx == selIdx) {
                            drawCircle(
                                color = backgroundLineColor,
                                radius = 5.dp.toPx(),
                                center = pt
                            )
                            drawCircle(
                                color = surfaceColor,
                                radius = 2.2.dp.toPx(),
                                center = pt
                            )
                        } else {
                            drawCircle(
                                color = backgroundLineColor.copy(alpha = 0.75f),
                                radius = 2.8.dp.toPx(),
                                center = pt
                            )
                        }
                    }
                }

                val coords = points.mapIndexed { index, pt ->
                    val x = if (points.size == 1) {
                        padHorizontal + chartW / 2f
                    } else {
                        padHorizontal + chartW * (index.toFloat() / (points.size - 1).toFloat())
                    }
                    val normalized = ((pt.value - yMin) / ySpan).coerceIn(0f, 1f)
                    val y = padTop + chartH * (1f - normalized)
                    Offset(x, y)
                }

                if (coords.size >= 2) {
                    val linePath = Path().apply {
                        moveTo(coords.first().x, coords.first().y)
                        for (i in 1 until coords.size) {
                            val prev = coords[i - 1]
                            val curr = coords[i]
                            val midX = (prev.x + curr.x) / 2f
                            cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                        }
                    }

                    val fillPath = Path().apply {
                        addPath(linePath)
                        lineTo(coords.last().x, padTop + chartH)
                        lineTo(coords.first().x, padTop + chartH)
                        close()
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor.copy(alpha = 0.30f), Color.Transparent),
                            startY = padTop,
                            endY = padTop + chartH
                        )
                    )

                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(
                            width = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                // Vertical dashed guide line for the selected point
                if (selIdx != null && selIdx in coords.indices) {
                    val selPt = coords[selIdx]
                    drawLine(
                        color = lineColor.copy(alpha = 0.6f),
                        start = Offset(selPt.x, padTop),
                        end = Offset(selPt.x, padTop + chartH),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    )
                }

                coords.forEachIndexed { idx, pt ->
                    val isSelected = idx == selIdx
                    if (isSelected) {
                        drawCircle(
                            color = lineColor.copy(alpha = 0.28f),
                            radius = 12.dp.toPx(),
                            center = pt
                        )
                        drawCircle(
                            color = lineColor,
                            radius = 6.5.dp.toPx(),
                            center = pt
                        )
                        drawCircle(
                            color = surfaceColor,
                            radius = 3.dp.toPx(),
                            center = pt
                        )
                    } else {
                        drawCircle(
                            color = lineColor,
                            radius = 4.5.dp.toPx(),
                            center = pt
                        )
                        drawCircle(
                            color = surfaceColor,
                            radius = 2.dp.toPx(),
                            center = pt
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        val labelIndices = when {
            points.size <= 5 -> points.indices.toList()
            else -> listOf(
                0,
                points.size / 4,
                points.size / 2,
                (points.size * 3) / 4,
                points.lastIndex
            ).distinct()
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            labelIndices.forEach { idx ->
                Text(
                    text = points[idx].label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (idx == selectedIndex) lineColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (idx == selectedIndex) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
fun VerticalBarChart(
    points: List<ChartPoint>,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp,
    barColor: Color = MaterialTheme.colorScheme.secondary,
    emptyMessage: String = "No data yet"
) {
    if (points.isEmpty() || points.all { it.value == 0f }) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = emptyMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val maxVal = points.maxOf { it.value }.coerceAtLeast(1f)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    fun indexForX(xPx: Float): Int {
        if (points.isEmpty() || canvasSize.width <= 0) return 0
        val slot = canvasSize.width.toFloat() / points.size
        return (xPx / slot).toInt().coerceIn(0, points.lastIndex)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        val active = selectedIndex?.let { points.getOrNull(it) }
        if (active != null) {
            Row(
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(barColor.copy(alpha = 0.16f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Week of ${active.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("•", color = barColor)
                Text(
                    text = "${active.value.roundToInt()} workouts",
                    style = MaterialTheme.typography.labelLarge,
                    color = barColor,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .onSizeChanged { canvasSize = it }
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        val idx = indexForX(offset.x)
                        selectedIndex = if (selectedIndex == idx) null else idx
                    }
                }
        ) {
            val count = points.size
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.56f).coerceAtMost(32.dp.toPx())
            val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())

            points.forEachIndexed { idx, pt ->
                val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                val isSelected = idx == selectedIndex
                drawRoundRect(
                    color = if (isSelected) barColor.copy(alpha = 0.16f) else trackColor,
                    topLeft = Offset(left, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = radius
                )
                val barHeight = (pt.value / maxVal).coerceIn(0f, 1f) * size.height
                if (barHeight > 0f) {
                    drawRoundRect(
                        color = if (selectedIndex == null || isSelected) barColor else barColor.copy(alpha = 0.45f),
                        topLeft = Offset(left, size.height - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = radius
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            points.forEachIndexed { idx, pt ->
                val isSelected = idx == selectedIndex
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = pt.value.roundToInt().toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = when {
                            isSelected -> barColor
                            pt.value > 0f -> MaterialTheme.colorScheme.onSurface
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = pt.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) barColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun MuscleDistributionList(
    items: List<MuscleDistributionItem>,
    modifier: Modifier = Modifier,
    emptyMessage: String = "Complete workouts this week to see sets per muscle."
) {
    if (items.isEmpty()) {
        Text(
            text = emptyMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(vertical = 12.dp)
        )
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items.forEach { item ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = item.muscleGroup.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${item.setCount} sets (${(item.fraction * 100).roundToInt()}%)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LinearProgressIndicator(
                    progress = { item.fraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }
    }
}
