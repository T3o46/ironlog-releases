package com.ironlog.app.ui.components

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ironlog.app.domain.AnalyticsEngine
import com.ironlog.app.domain.ChartPoint
import com.ironlog.app.domain.ChartTimeRange
import com.ironlog.app.domain.MuscleDistributionItem
import com.ironlog.app.util.ChartAiExportSource
import com.ironlog.app.util.ChartExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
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
    backgroundValueFormatter: ((Float) -> String)? = null,
    chartTitle: String = "",
    chartSubtitle: String = "",
    showTimeRangeFilter: Boolean = true,
    showDownloadButton: Boolean = true,
    aiExportSource: ChartAiExportSource? = null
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

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasTimestamps = remember(points) { points.any { it.timestampMillis > 0L } }
    var selectedRange by remember { mutableStateOf(ChartTimeRange.ALL) }
    var customStartDate by remember { mutableStateOf(LocalDate.now().minusMonths(1)) }
    var customEndDate by remember { mutableStateOf(LocalDate.now()) }
    var showCustomRangeDialog by remember { mutableStateOf(false) }

    val filteredIndices = remember(points, selectedRange, customStartDate, customEndDate, hasTimestamps) {
        if (!showTimeRangeFilter || !hasTimestamps) {
            points.indices.toList()
        } else {
            AnalyticsEngine.filterChartIndicesByRange(
                points = points,
                range = selectedRange,
                customStartDate = customStartDate,
                customEndDate = customEndDate
            )
        }
    }
    val filteredPoints = remember(points, filteredIndices) {
        filteredIndices.map { points[it] }
    }
    val filteredBgSource = remember(backgroundPoints, filteredIndices) {
        backgroundPoints?.takeIf { it.size == points.size }?.let { bg ->
            filteredIndices.map { bg[it] }
        }
    }

    val dateChipFmt = remember { DateTimeFormatter.ofPattern("MMM d") }

    Column(modifier = modifier.fillMaxWidth()) {
        if ((showTimeRangeFilter && hasTimestamps) || showDownloadButton) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showTimeRangeFilter && hasTimestamps) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChartTimeRange.entries.forEach { range ->
                            val isSelected = selectedRange == range
                            val chipLabel = if (range == ChartTimeRange.CUSTOM && isSelected) {
                                "${customStartDate.format(dateChipFmt)}–${customEndDate.format(dateChipFmt)}"
                            } else {
                                range.label
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSelected) lineColor.copy(alpha = 0.22f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                    )
                                    .clickable {
                                        if (range == ChartTimeRange.CUSTOM) {
                                            showCustomRangeDialog = true
                                        } else {
                                            selectedRange = range
                                        }
                                    }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = chipLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) lineColor else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }

                if (showDownloadButton && filteredPoints.isNotEmpty() && filteredPoints.any { it.value > 0f }) {
                    var showExportMenu by remember { mutableStateOf(false) }
                    val rangeLabel = if (showTimeRangeFilter && hasTimestamps) {
                        when (selectedRange) {
                            ChartTimeRange.ALL -> "All Time"
                            ChartTimeRange.THREE_MONTHS -> "Last 3 Months"
                            ChartTimeRange.SIX_MONTHS -> "Last 6 Months"
                            ChartTimeRange.ONE_YEAR -> "Last 1 Year"
                            ChartTimeRange.CUSTOM -> "$customStartDate to $customEndDate"
                        }
                    } else {
                        "All Time"
                    }
                    val exportTitle = chartTitle.ifBlank { "IronLog Progress" }
                    val exportBaseName = chartTitle.ifBlank { "progress" }

                    fun buildMd(): String = ChartExporter.buildMarkdownReport(
                        title = exportTitle,
                        subtitle = chartSubtitle,
                        rangeLabel = rangeLabel,
                        points = filteredPoints,
                        filteredIndices = filteredIndices,
                        valueFormatter = valueFormatter,
                        backgroundPoints = filteredBgSource,
                        backgroundLabel = backgroundLabel,
                        backgroundValueFormatter = backgroundValueFormatter,
                        aiExportSource = aiExportSource
                    )

                    fun buildCsv(): String = ChartExporter.buildCsvReport(
                        title = exportTitle,
                        subtitle = chartSubtitle,
                        rangeLabel = rangeLabel,
                        points = filteredPoints,
                        filteredIndices = filteredIndices,
                        valueFormatter = valueFormatter,
                        backgroundPoints = filteredBgSource,
                        backgroundLabel = backgroundLabel,
                        backgroundValueFormatter = backgroundValueFormatter,
                        aiExportSource = aiExportSource
                    )

                    Box {
                        IconButton(
                            onClick = { showExportMenu = true },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = "Export for AI",
                                tint = lineColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showExportMenu,
                            onDismissRequest = { showExportMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Copy for AI (Markdown)") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showExportMenu = false
                                    val md = buildMd()
                                    val res = ChartExporter.copyToClipboard(
                                        context = context,
                                        label = exportTitle,
                                        text = md
                                    )
                                    res.onSuccess { msg ->
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }.onFailure { err ->
                                        Toast.makeText(context, "Copy failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Share .md to Gemini / AI") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showExportMenu = false
                                    scope.launch {
                                        val md = buildMd()
                                        val res = ChartExporter.shareTextFile(
                                            context = context,
                                            content = md,
                                            fileBaseName = exportBaseName,
                                            extension = "md",
                                            mimeType = "text/markdown",
                                            chooserTitle = "Share progress with Gemini or AI"
                                        )
                                        res.onFailure { err ->
                                            Toast.makeText(context, "Share failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Save .md file") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Description,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showExportMenu = false
                                    scope.launch {
                                        val md = buildMd()
                                        val res = ChartExporter.saveTextToDownloads(
                                            context = context,
                                            content = md,
                                            fileBaseName = exportBaseName,
                                            extension = "md",
                                            mimeType = "text/markdown"
                                        )
                                        res.onSuccess { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }.onFailure { err ->
                                            Toast.makeText(context, "Save failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Save .csv file") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.TableChart,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showExportMenu = false
                                    scope.launch {
                                        val csv = buildCsv()
                                        val res = ChartExporter.saveTextToDownloads(
                                            context = context,
                                            content = csv,
                                            fileBaseName = exportBaseName,
                                            extension = "csv",
                                            mimeType = "text/csv"
                                        )
                                        res.onSuccess { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }.onFailure { err ->
                                            Toast.makeText(context, "Save failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        if (filteredPoints.isEmpty() || filteredPoints.all { it.value == 0f }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No data in selected date range",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            var selectedIndex by remember(chartTitle, chartSubtitle, selectedRange, customStartDate, customEndDate, filteredPoints.size) {
                mutableStateOf<Int?>(null)
            }
            var canvasSize by remember { mutableStateOf(IntSize.Zero) }

            val maxVal = filteredPoints.maxOf { it.value }.coerceAtLeast(1f)
            val minVal = filteredPoints.minOf { it.value }.coerceAtLeast(0f)
            val yMin = if (maxVal == minVal) (minVal * 0.8f).coerceAtLeast(0f) else (minVal * 0.9f).coerceAtLeast(0f)
            val yMax = if (maxVal == minVal) maxVal * 1.15f else maxVal * 1.08f
            val ySpan = (yMax - yMin).coerceAtLeast(1f)

            val bgPoints = remember(filteredBgSource, filteredPoints) {
                filteredBgSource?.takeIf { it.size == filteredPoints.size && it.any { p -> p.value > 0f } }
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
                if (filteredPoints.size <= 1 || canvasSize.width <= 0) return 0
                val padPx = canvasSize.width * 0.04f
                val chartW = (canvasSize.width - padPx * 2f).coerceAtLeast(1f)
                val fraction = ((xPx - padPx) / chartW).coerceIn(0f, 1f)
                return (fraction * (filteredPoints.size - 1)).roundToInt().coerceIn(0, filteredPoints.lastIndex)
            }

            // Header strip: shows selected point callout when tapped, or Peak/Latest by default
            val activePoint = selectedIndex?.let { filteredPoints.getOrNull(it) }
            val activeBgPoint = selectedIndex?.let { bgPoints?.getOrNull(it) }
            val peakPoint = filteredPoints.maxBy { it.value }
            val latestPoint = filteredPoints.last()
            val peakText = "Peak: ${peakPoint.detail ?: valueFormatter(maxVal)}"
            val latestText = "Latest: ${latestPoint.detail ?: valueFormatter(latestPoint.value)}"
            val hasDetailedLabels = filteredPoints.any { it.detail != null }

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
                        if (activeBgPoint != null && activePoint.detail?.contains(backgroundLabel, ignoreCase = true) != true) {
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
                    .pointerInput(filteredPoints.size, chartTitle, selectedRange, customStartDate, customEndDate) {
                        detectTapGestures { offset ->
                            val idx = nearestIndexForX(offset.x)
                            selectedIndex = if (selectedIndex == idx) null else idx
                        }
                    }
                    .pointerInput(filteredPoints.size, chartTitle, selectedRange, customStartDate, customEndDate) {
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

                    val coords = filteredPoints.mapIndexed { index, pt ->
                        val x = if (filteredPoints.size == 1) {
                            padHorizontal + chartW / 2f
                        } else {
                            padHorizontal + chartW * (index.toFloat() / (filteredPoints.size - 1).toFloat())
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
                filteredPoints.size <= 5 -> filteredPoints.indices.toList()
                else -> listOf(
                    0,
                    filteredPoints.size / 4,
                    filteredPoints.size / 2,
                    (filteredPoints.size * 3) / 4,
                    filteredPoints.lastIndex
                ).distinct()
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                labelIndices.forEach { idx ->
                    Text(
                        text = filteredPoints[idx].label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (idx == selectedIndex) lineColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (idx == selectedIndex) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }

    if (showCustomRangeDialog) {
        var tempStart by remember(customStartDate) { mutableStateOf(customStartDate) }
        var tempEnd by remember(customEndDate) { mutableStateOf(customEndDate) }
        val fullDateFmt = remember { DateTimeFormatter.ofPattern("MMM d, yyyy") }

        AlertDialog(
            onDismissRequest = { showCustomRangeDialog = false },
            title = { Text("Custom Date Range", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    val picked = LocalDate.of(y, m + 1, d)
                                    tempStart = picked
                                    if (tempEnd.isBefore(picked)) tempEnd = picked
                                },
                                tempStart.year,
                                tempStart.monthValue - 1,
                                tempStart.dayOfMonth
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("From: ${tempStart.format(fullDateFmt)}")
                    }
                    OutlinedButton(
                        onClick = {
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    val picked = LocalDate.of(y, m + 1, d)
                                    tempEnd = picked
                                    if (tempStart.isAfter(picked)) tempStart = picked
                                },
                                tempEnd.year,
                                tempEnd.monthValue - 1,
                                tempEnd.dayOfMonth
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("To: ${tempEnd.format(fullDateFmt)}")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    customStartDate = tempStart
                    customEndDate = tempEnd
                    selectedRange = ChartTimeRange.CUSTOM
                    showCustomRangeDialog = false
                }) {
                    Text("Apply", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomRangeDialog = false }) {
                    Text("Cancel")
                }
            }
        )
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
