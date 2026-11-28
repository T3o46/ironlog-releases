package com.ironlog.app.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.ironlog.app.domain.ChartPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import kotlin.math.abs

object ChartExporter {

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("""[^A-Za-z0-9._-]+"""), "_")
            .trim('_')
        return cleaned.ifEmpty { "chart" }.take(48)
    }

    fun renderLineChartBitmap(
        title: String,
        subtitle: String,
        points: List<ChartPoint>,
        lineColorArgb: Int,
        valueFormatter: (Float) -> String,
        backgroundPoints: List<ChartPoint>? = null,
        backgroundLineColorArgb: Int = 0xFF39C5CF.toInt(),
        backgroundLabel: String = "BW",
        backgroundValueFormatter: ((Float) -> String)? = null
    ): Bitmap {
        val width = 1440
        val height = 900
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Dark card background
        canvas.drawColor(0xFF0D1117.toInt())
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF161B22.toInt()
        }
        canvas.drawRoundRect(RectF(36f, 36f, width - 36f, height - 36f), 36f, 36f, cardPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE6EDF3.toInt()
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF8B949E.toInt()
            textSize = 28f
        }
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF58A6FF.toInt()
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }

        val displayTitle = title.ifBlank { "IronLog Progress" }
        canvas.drawText(displayTitle, 84f, 118f, titlePaint)
        canvas.drawText("IronLog", width - 84f, 114f, brandPaint)
        if (subtitle.isNotBlank()) {
            canvas.drawText(subtitle, 84f, 162f, subtitlePaint)
        }

        val maxVal = points.maxOf { it.value }.coerceAtLeast(1f)
        val minVal = points.minOf { it.value }.coerceAtLeast(0f)
        val yMin = if (maxVal == minVal) (minVal * 0.8f).coerceAtLeast(0f) else (minVal * 0.9f).coerceAtLeast(0f)
        val yMax = if (maxVal == minVal) maxVal * 1.15f else maxVal * 1.08f
        val ySpan = (yMax - yMin).coerceAtLeast(1f)

        val peakPoint = points.maxBy { it.value }
        val latestPoint = points.last()
        val peakText = "Peak: ${peakPoint.detail ?: valueFormatter(maxVal)}"
        val latestText = "Latest: ${latestPoint.detail ?: valueFormatter(latestPoint.value)}"

        val peakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF8B949E.toInt()
            textSize = 28f
        }
        val latestPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColorArgb
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(peakText, 84f, 218f, peakPaint)
        canvas.drawText(latestText, 84f, 258f, latestPaint)

        val bgPoints = backgroundPoints?.takeIf { it.size == points.size && it.any { p -> p.value > 0f } }
        val bgFmt = backgroundValueFormatter ?: valueFormatter
        if (bgPoints != null) {
            val bgMinRaw = bgPoints.minOf { it.value }
            val bgMaxRaw = bgPoints.maxOf { it.value }
            val rangeLabel = if (abs(bgMaxRaw - bgMinRaw) < 0.05f) {
                bgFmt(bgMaxRaw)
            } else {
                "${bgFmt(bgMinRaw)}–${bgFmt(bgMaxRaw)}"
            }
            val bgLegendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = backgroundLineColorArgb
                textSize = 26f
            }
            canvas.drawText("$backgroundLabel behind ($rangeLabel)", 84f, 298f, bgLegendPaint)
        }

        val leftPad = 150f
        val rightPad = 84f
        val topPad = if (bgPoints != null) 340f else 310f
        val bottomPad = height - 120f
        val chartW = (width - leftPad - rightPad).coerceAtLeast(1f)
        val chartH = (bottomPad - topPad).coerceAtLeast(1f)

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF30363D.toInt()
            strokeWidth = 2f
        }
        val axisTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF8B949E.toInt()
            textSize = 22f
            textAlign = Paint.Align.RIGHT
        }

        for (i in 0..3) {
            val frac = i / 3f
            val y = topPad + chartH * frac
            canvas.drawLine(leftPad, y, width - rightPad, y, gridPaint)
            val tickVal = yMax - ySpan * frac
            canvas.drawText(Formatters.formatNumber(tickVal), leftPad - 18f, y + 8f, axisTextPaint)
        }

        // Background BW curve
        if (bgPoints != null) {
            val bgMinRaw = bgPoints.minOf { it.value }
            val bgMaxRaw = bgPoints.maxOf { it.value }
            val bgPad = maxOf((bgMaxRaw - bgMinRaw) * 0.35f, bgMaxRaw * 0.04f, 1f)
            val bgYMin = (bgMinRaw - bgPad).coerceAtLeast(0f)
            val bgYSpan = (bgMaxRaw + bgPad - bgYMin).coerceAtLeast(1f)
            val bgBandTop = topPad + chartH * 0.15f
            val bgBandH = (chartH * 0.85f).coerceAtLeast(1f)

            val bgCoords = bgPoints.mapIndexed { idx, pt ->
                val x = if (bgPoints.size == 1) leftPad + chartW / 2f else leftPad + chartW * (idx.toFloat() / (bgPoints.size - 1))
                val norm = ((pt.value - bgYMin) / bgYSpan).coerceIn(0f, 1f)
                x to (bgBandTop + bgBandH * (1f - norm))
            }
            if (bgCoords.size >= 2) {
                val bgPath = Path().apply {
                    moveTo(bgCoords.first().first, bgCoords.first().second)
                    for (i in 1 until bgCoords.size) {
                        val (px, py) = bgCoords[i - 1]
                        val (cx, cy) = bgCoords[i]
                        val mx = (px + cx) / 2f
                        cubicTo(mx, py, mx, cy, cx, cy)
                    }
                }
                val bgStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = (backgroundLineColorArgb and 0x00FFFFFF) or 0xB8000000.toInt()
                    style = Paint.Style.STROKE
                    strokeWidth = 4f
                    strokeCap = Paint.Cap.ROUND
                    pathEffect = DashPathEffect(floatArrayOf(18f, 14f), 0f)
                }
                canvas.drawPath(bgPath, bgStroke)
            }
        }

        // Primary curve
        val coords = points.mapIndexed { idx, pt ->
            val x = if (points.size == 1) leftPad + chartW / 2f else leftPad + chartW * (idx.toFloat() / (points.size - 1))
            val norm = ((pt.value - yMin) / ySpan).coerceIn(0f, 1f)
            x to (topPad + chartH * (1f - norm))
        }

        if (coords.size >= 2) {
            val linePath = Path().apply {
                moveTo(coords.first().first, coords.first().second)
                for (i in 1 until coords.size) {
                    val (px, py) = coords[i - 1]
                    val (cx, cy) = coords[i]
                    val mx = (px + cx) / 2f
                    cubicTo(mx, py, mx, cy, cx, cy)
                }
            }
            val fillPath = Path(linePath).apply {
                lineTo(coords.last().first, bottomPad)
                lineTo(coords.first().first, bottomPad)
                close()
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = LinearGradient(
                    0f,
                    topPad,
                    0f,
                    bottomPad,
                    (lineColorArgb and 0x00FFFFFF) or 0x55000000,
                    0x00000000,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawPath(fillPath, fillPaint)

            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = lineColorArgb
                style = Paint.Style.STROKE
                strokeWidth = 6f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            canvas.drawPath(linePath, strokePaint)
        }

        val dotOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = lineColorArgb }
        val dotInner = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF161B22.toInt() }
        coords.forEach { (x, y) ->
            canvas.drawCircle(x, y, 9f, dotOuter)
            canvas.drawCircle(x, y, 4f, dotInner)
        }

        // X-axis date labels
        val labelIndices = when {
            points.size <= 5 -> points.indices.toList()
            else -> listOf(0, points.size / 4, points.size / 2, (points.size * 3) / 4, points.lastIndex).distinct()
        }
        val xLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF8B949E.toInt()
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }
        labelIndices.forEach { idx ->
            canvas.drawText(points[idx].label, coords[idx].first, bottomPad + 44f, xLabelPaint)
        }

        return bitmap
    }

    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        fileBaseName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = sanitizeFileName(fileBaseName)
            val fileName = "IronLog_${safeName}_${LocalDate.now()}.png"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/IronLog")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Could not create MediaStore image entry")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                            error("PNG compression failed")
                        }
                    } ?: error("Could not open image output stream")
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (t: Throwable) {
                    resolver.delete(uri, null, null)
                    throw t
                }
                "Saved to Pictures/IronLog/$fileName"
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "IronLog")
                if (!dir.exists()) dir.mkdirs()
                val outFile = File(dir, fileName)
                FileOutputStream(outFile).use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        error("PNG compression failed")
                    }
                }
                "Saved ${outFile.name}"
            }
        }
    }
}
