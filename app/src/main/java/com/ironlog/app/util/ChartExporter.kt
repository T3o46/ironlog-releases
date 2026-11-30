package com.ironlog.app.util

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.ironlog.app.data.local.entity.BodyMeasurementEntity
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutSetEntity
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.AnalyticsEngine
import com.ironlog.app.domain.ChartPoint
import com.ironlog.app.domain.ExerciseHistorySession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import kotlin.math.roundToInt

sealed class ChartAiExportSource {
    data class ExerciseSessions(
        val exercise: ExerciseEntity,
        val metricName: String,
        val unit: WeightUnit,
        val gymScope: String,
        val chronologicalSessions: List<ExerciseHistorySession>,
        val pinnedNote: String = ""
    ) : ChartAiExportSource()

    data class BodyWeightLogs(
        val unit: WeightUnit,
        val chronologicalMeasurements: List<BodyMeasurementEntity>
    ) : ChartAiExportSource()
}

object ChartExporter {

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("""[^A-Za-z0-9._-]+"""), "_")
            .trim('_')
        return cleaned.ifEmpty { "chart" }.take(48)
    }

    fun formatSetForAi(
        set: WorkoutSetEntity,
        exercise: ExerciseEntity,
        unit: WeightUnit
    ): String {
        val prefix = when (set.setType) {
            SetType.WARMUP -> "[W] "
            SetType.DROP_SET -> "[D] "
            SetType.FAILURE -> "[F] "
            SetType.CLUSTER -> "[C] "
            SetType.NORMAL -> ""
        }
        val repsPart = if (exercise.isUnilateral && set.leftReps != null && set.rightReps != null) {
            "L${set.leftReps}/R${set.rightReps}"
        } else {
            "${set.reps}"
        }
        val loadPart = if (exercise.usesBodyweight) {
            if (set.weightKg > 0.0) "BW+${Formatters.formatWeight(set.weightKg, unit)}" else "BW"
        } else {
            Formatters.formatWeight(set.weightKg, unit)
        }
        val clusterPart = if (set.setType == SetType.CLUSTER && !set.clusterReps.isNullOrBlank()) {
            val restSuffix = set.clusterRestSeconds?.takeIf { it > 0 }?.let { " @${it}s" } ?: ""
            " (${set.clusterReps}$restSuffix)"
        } else ""
        val rpePart = set.rpe?.let { " @${Formatters.formatNumber(it)}" } ?: ""
        val prPart = if (set.isPr) " [PR]" else ""
        return "$prefix$repsPart×$loadPart$clusterPart$rpePart$prPart"
    }

    fun escapeCsv(value: String): String {
        return if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    private fun escapeMdCell(value: String): String =
        value.replace("|", "/").replace("\n", " ").replace("\r", "")

    private fun formatIsoDateOrLive(timestampMillis: Long, isLive: Boolean, fallbackLabel: String = ""): String {
        if (isLive) return "Live"
        if (timestampMillis > 0L) return Formatters.millisToLocalDate(timestampMillis).toString()
        return fallbackLabel.ifBlank { "—" }
    }

    private fun formatDeltaSummary(points: List<ChartPoint>, valueFormatter: (Float) -> String): String {
        if (points.size < 2) return "—"
        val first = points.first().value
        val last = points.last().value
        val diff = last - first
        val sign = if (diff > 0f) "+" else ""
        val formattedDiff = if (diff < 0f) "-${valueFormatter(-diff)}" else "$sign${valueFormatter(diff)}"
        return if (first > 0f) {
            val pct = (diff / first) * 100f
            val pctSign = if (pct > 0f) "+" else ""
            "$formattedDiff ($pctSign${Formatters.formatNumber(pct)}%)"
        } else {
            formattedDiff
        }
    }

    fun buildMarkdownReport(
        title: String,
        subtitle: String = "",
        rangeLabel: String = "All",
        points: List<ChartPoint>,
        filteredIndices: List<Int> = points.indices.toList(),
        valueFormatter: (Float) -> String,
        backgroundPoints: List<ChartPoint>? = null,
        backgroundLabel: String = "BW",
        backgroundValueFormatter: ((Float) -> String)? = null,
        aiExportSource: ChartAiExportSource? = null
    ): String {
        when (aiExportSource) {
            is ChartAiExportSource.ExerciseSessions -> {
                val sessions = filteredIndices.mapNotNull { aiExportSource.chronologicalSessions.getOrNull(it) }
                if (sessions.isNotEmpty()) {
                    return buildExerciseMarkdown(
                        source = aiExportSource,
                        sessions = sessions,
                        rangeLabel = rangeLabel,
                        points = points,
                        valueFormatter = valueFormatter
                    )
                }
            }
            is ChartAiExportSource.BodyWeightLogs -> {
                val logs = filteredIndices.mapNotNull { aiExportSource.chronologicalMeasurements.getOrNull(it) }
                if (logs.isNotEmpty()) {
                    return buildBodyWeightMarkdown(
                        source = aiExportSource,
                        logs = logs,
                        rangeLabel = rangeLabel
                    )
                }
            }
            null -> Unit
        }
        return buildGenericMarkdown(
            title = title,
            subtitle = subtitle,
            rangeLabel = rangeLabel,
            points = points,
            valueFormatter = valueFormatter,
            backgroundPoints = backgroundPoints,
            backgroundLabel = backgroundLabel,
            backgroundValueFormatter = backgroundValueFormatter
        )
    }

    private fun buildExerciseMarkdown(
        source: ChartAiExportSource.ExerciseSessions,
        sessions: List<ExerciseHistorySession>,
        rangeLabel: String,
        points: List<ChartPoint>,
        valueFormatter: (Float) -> String
    ): String {
        val ex = source.exercise
        val unit = source.unit
        val firstDate = formatIsoDateOrLive(sessions.first().dateMillis, sessions.first().workoutId == AnalyticsEngine.LIVE_WORKOUT_ID)
        val lastDate = formatIsoDateOrLive(sessions.last().dateMillis, sessions.last().workoutId == AnalyticsEngine.LIVE_WORKOUT_ID)
        val sessionWord = if (sessions.size == 1) "session" else "sessions"

        val exMetaParts = mutableListOf("${ex.muscleGroup.displayName} • ${ex.equipment.displayName}")
        if (ex.isUnilateral) exMetaParts += "Unilateral (L+R)"
        if (ex.usesBodyweight) {
            val pct = (ex.bodyweightFactor * 100.0).roundToInt()
            exMetaParts += "Bodyweight ($pct% BW + added load)"
        }

        val sb = StringBuilder()
        sb.appendLine("# IronLog Progress Report: ${ex.name}")
        sb.appendLine("- **Metric:** ${source.metricName} (${unit.label})")
        sb.appendLine("- **Date Range:** $rangeLabel (${sessions.size} $sessionWord: $firstDate to $lastDate)")
        sb.appendLine("- **Gym:** ${source.gymScope}")
        sb.appendLine("- **Exercise:** ${exMetaParts.joinToString(" • ")}")
        if (source.pinnedNote.isNotBlank()) {
            sb.appendLine("- **Pinned Notes:** ${source.pinnedNote}")
        }
        if (points.isNotEmpty()) {
            val peakPoint = points.maxBy { it.value }
            val latestPoint = points.last()
            val peakText = peakPoint.detail ?: valueFormatter(peakPoint.value)
            val peakDate = formatIsoDateOrLive(peakPoint.timestampMillis, peakPoint.label == "Live", peakPoint.label)
            val latestText = latestPoint.detail ?: valueFormatter(latestPoint.value)
            val latestDate = formatIsoDateOrLive(latestPoint.timestampMillis, latestPoint.label == "Live", latestPoint.label)
            val deltaText = formatDeltaSummary(points, valueFormatter)
            sb.appendLine("- **Selected Metric Summary:** Peak $peakText ($peakDate) | Latest $latestText ($latestDate) | Change: $deltaText")
        }
        sb.appendLine()

        val includeBwCol = ex.usesBodyweight || sessions.any { it.bodyweightKg > 0.0 }
        if (includeBwCol) {
            sb.appendLine("| Date | Gym | Workout | BW | Max Load | Est. 1RM | Best Set Vol | Session Vol | Sets |")
            sb.appendLine("|---|---|---|---|---|---|---|---|---|")
        } else {
            sb.appendLine("| Date | Gym | Workout | Max Load | Est. 1RM | Best Set Vol | Session Vol | Sets |")
            sb.appendLine("|---|---|---|---|---|---|---|---|")
        }

        sessions.forEach { s ->
            val dateStr = formatIsoDateOrLive(s.dateMillis, s.workoutId == AnalyticsEngine.LIVE_WORKOUT_ID)
            val gymStr = s.gymName.ifBlank { "—" }
            val workoutStr = s.workoutTitle.ifBlank { "—" }
            val bwStr = if (s.bodyweightKg > 0.0) Formatters.formatWeight(s.bodyweightKg, unit) else "—"
            val maxLoadStr = if (ex.usesBodyweight && s.effectiveBwLoadKg > 0.0 && s.maxWeightKg > 0.0) {
                Formatters.formatBodyweightLoadBreakdown(s.effectiveBwLoadKg, s.maxAddedWeightKg, s.maxWeightKg, unit)
            } else {
                Formatters.formatWeight(s.maxWeightKg, unit)
            }
            val e1rmStr = Formatters.formatWeight(s.bestE1RmKg, unit)
            val bestSetVolStr = if (s.bestSetVolumeReps > 0 && s.bestSetVolumeLoadKg > 0.0) {
                Formatters.formatBestSetVolumeBreakdown(
                    reps = s.bestSetVolumeReps,
                    loadKg = s.bestSetVolumeLoadKg,
                    volumeKg = s.bestSetVolumeKg,
                    unit = unit,
                    bwLoadKg = if (ex.usesBodyweight) s.effectiveBwLoadKg else 0.0,
                    addedKg = s.bestSetVolumeAddedWeightKg
                )
            } else {
                Formatters.formatWeight(s.bestSetVolumeKg, unit)
            }
            val sessionVolStr = Formatters.formatWeight(s.totalVolumeKg, unit)
            val setsToExport = s.sets.filter { it.isCompleted }.ifEmpty { s.sets }
            val setsStr = setsToExport.joinToString(", ") { formatSetForAi(it, ex, unit) }.ifBlank { "—" }

            val cells = mutableListOf(
                escapeMdCell(dateStr),
                escapeMdCell(gymStr),
                escapeMdCell(workoutStr)
            )
            if (includeBwCol) cells += escapeMdCell(bwStr)
            cells += listOf(
                escapeMdCell(maxLoadStr),
                escapeMdCell(e1rmStr),
                escapeMdCell(bestSetVolStr),
                escapeMdCell(sessionVolStr),
                escapeMdCell(setsStr)
            )
            sb.appendLine("| ${cells.joinToString(" | ")} |")
        }

        sb.appendLine()
        sb.append("> **AI Coaching Prompt:** Analyze my progression, volume, and RPE trends above, flag any plateaus or fatigue signs, and suggest load/rep targets for my next session.")
        return sb.toString().trimEnd()
    }

    private fun buildBodyWeightMarkdown(
        source: ChartAiExportSource.BodyWeightLogs,
        logs: List<BodyMeasurementEntity>,
        rangeLabel: String
    ): String {
        val unit = source.unit
        val firstDate = formatIsoDateOrLive(logs.first().dateMillis, isLive = false)
        val lastDate = formatIsoDateOrLive(logs.last().dateMillis, isLive = false)
        val entryWord = if (logs.size == 1) "entry" else "entries"
        val weights = logs.mapNotNull { it.weightKg }

        val sb = StringBuilder()
        sb.appendLine("# IronLog Body Weight Report (${unit.label})")
        sb.appendLine("- **Date Range:** $rangeLabel (${logs.size} $entryWord: $firstDate to $lastDate)")
        if (weights.isNotEmpty()) {
            val startStr = Formatters.formatWeight(weights.first(), unit)
            val latestStr = Formatters.formatWeight(weights.last(), unit)
            val minStr = Formatters.formatWeight(weights.min(), unit)
            val maxStr = Formatters.formatWeight(weights.max(), unit)
            val diff = weights.last() - weights.first()
            val diffDisplay = Formatters.kgToDisplay(diff, unit)
            val sign = if (diffDisplay > 0.0) "+" else ""
            val changeStr = "$sign${Formatters.formatNumber(diffDisplay)} ${unit.label}"
            sb.appendLine("- **Summary:** Start $startStr | Latest $latestStr | Min $minStr | Max $maxStr | Change: $changeStr")
        }
        sb.appendLine()

        val hasBf = logs.any { it.bodyFatPercent != null }
        val hasWaist = logs.any { it.waistCm != null }
        val hasChest = logs.any { it.chestCm != null }
        val hasArms = logs.any { it.armsCm != null }
        val hasThighs = logs.any { it.thighsCm != null }
        val hasNotes = logs.any { it.notes.isNotBlank() }

        val headers = mutableListOf("Date", "Weight (${unit.label})")
        if (hasBf) headers += "Body Fat (%)"
        if (hasWaist) headers += "Waist (${unit.lengthLabel})"
        if (hasChest) headers += "Chest (${unit.lengthLabel})"
        if (hasArms) headers += "Arms (${unit.lengthLabel})"
        if (hasThighs) headers += "Thighs (${unit.lengthLabel})"
        if (hasNotes) headers += "Notes"

        sb.appendLine("| ${headers.joinToString(" | ")} |")
        sb.appendLine("|${headers.joinToString("|") { "---" }}|")

        logs.forEach { m ->
            val row = mutableListOf(
                escapeMdCell(formatIsoDateOrLive(m.dateMillis, isLive = false)),
                escapeMdCell(m.weightKg?.let { Formatters.formatWeight(it, unit) } ?: "—")
            )
            if (hasBf) row += escapeMdCell(m.bodyFatPercent?.let { "${Formatters.formatNumber(it)}%" } ?: "—")
            if (hasWaist) row += escapeMdCell(m.waistCm?.let { Formatters.formatLength(it, unit) } ?: "—")
            if (hasChest) row += escapeMdCell(m.chestCm?.let { Formatters.formatLength(it, unit) } ?: "—")
            if (hasArms) row += escapeMdCell(m.armsCm?.let { Formatters.formatLength(it, unit) } ?: "—")
            if (hasThighs) row += escapeMdCell(m.thighsCm?.let { Formatters.formatLength(it, unit) } ?: "—")
            if (hasNotes) row += escapeMdCell(m.notes.ifBlank { "—" })
            sb.appendLine("| ${row.joinToString(" | ")} |")
        }

        sb.appendLine()
        sb.append("> **AI Coaching Prompt:** Analyze my body weight and measurement trend above and advise whether my rate of change aligns with my current training phase.")
        return sb.toString().trimEnd()
    }

    private fun buildGenericMarkdown(
        title: String,
        subtitle: String,
        rangeLabel: String,
        points: List<ChartPoint>,
        valueFormatter: (Float) -> String,
        backgroundPoints: List<ChartPoint>?,
        backgroundLabel: String,
        backgroundValueFormatter: ((Float) -> String)?
    ): String {
        val sb = StringBuilder()
        sb.appendLine("# IronLog Progress Report: ${title.ifBlank { "Progress" }}")
        if (subtitle.isNotBlank()) {
            sb.appendLine("- **Scope:** $subtitle")
        }
        sb.appendLine("- **Date Range:** $rangeLabel (${points.size} data ${if (points.size == 1) "point" else "points"})")
        if (points.isNotEmpty()) {
            val peakPoint = points.maxBy { it.value }
            val latestPoint = points.last()
            val peakText = peakPoint.detail ?: valueFormatter(peakPoint.value)
            val latestText = latestPoint.detail ?: valueFormatter(latestPoint.value)
            val deltaText = formatDeltaSummary(points, valueFormatter)
            sb.appendLine("- **Summary:** Peak $peakText (${peakPoint.label}) | Latest $latestText (${latestPoint.label}) | Change: $deltaText")
        }
        sb.appendLine()

        val bg = backgroundPoints?.takeIf { it.size == points.size }
        val bgFmt = backgroundValueFormatter ?: valueFormatter
        val hasDetail = points.any { !it.detail.isNullOrBlank() }

        val headers = mutableListOf("Date", "Value")
        if (bg != null) headers += backgroundLabel
        if (hasDetail) headers += "Detail"

        sb.appendLine("| ${headers.joinToString(" | ")} |")
        sb.appendLine("|${headers.joinToString("|") { "---" }}|")

        points.forEachIndexed { idx, pt ->
            val dateStr = if (pt.timestampMillis > 0L) {
                Formatters.millisToLocalDate(pt.timestampMillis).toString()
            } else {
                pt.label
            }
            val row = mutableListOf(escapeMdCell(dateStr), escapeMdCell(valueFormatter(pt.value)))
            if (bg != null) row += escapeMdCell(bgFmt(bg[idx].value))
            if (hasDetail) row += escapeMdCell(pt.detail.orEmpty().ifBlank { "—" })
            sb.appendLine("| ${row.joinToString(" | ")} |")
        }

        sb.appendLine()
        sb.append("> **AI Coaching Prompt:** Analyze this trend and suggest adjustments for my upcoming training.")
        return sb.toString().trimEnd()
    }

    fun buildCsvReport(
        title: String,
        subtitle: String = "",
        rangeLabel: String = "All",
        points: List<ChartPoint>,
        filteredIndices: List<Int> = points.indices.toList(),
        valueFormatter: (Float) -> String,
        backgroundPoints: List<ChartPoint>? = null,
        backgroundLabel: String = "BW",
        backgroundValueFormatter: ((Float) -> String)? = null,
        aiExportSource: ChartAiExportSource? = null
    ): String {
        when (aiExportSource) {
            is ChartAiExportSource.ExerciseSessions -> {
                val sessions = filteredIndices.mapNotNull { aiExportSource.chronologicalSessions.getOrNull(it) }
                if (sessions.isNotEmpty()) {
                    val ex = aiExportSource.exercise
                    val unit = aiExportSource.unit
                    val u = unit.label
                    val sb = StringBuilder()
                    sb.appendLine("date,gym,workout,bodyweight_$u,max_load_$u,added_load_$u,est_1rm_$u,best_set_volume_$u,session_volume_$u,sets")
                    sessions.forEach { s ->
                        val dateStr = formatIsoDateOrLive(s.dateMillis, s.workoutId == AnalyticsEngine.LIVE_WORKOUT_ID)
                        val bwVal = if (s.bodyweightKg > 0.0) Formatters.formatNumber(Formatters.kgToDisplay(s.bodyweightKg, unit)) else ""
                        val maxLoadVal = Formatters.formatNumber(Formatters.kgToDisplay(s.maxWeightKg, unit))
                        val addedLoadVal = if (ex.usesBodyweight) Formatters.formatNumber(Formatters.kgToDisplay(s.maxAddedWeightKg, unit)) else ""
                        val e1rmVal = Formatters.formatNumber(Formatters.kgToDisplay(s.bestE1RmKg, unit))
                        val bestSetVolVal = Formatters.formatNumber(Formatters.kgToDisplay(s.bestSetVolumeKg, unit))
                        val sessVolVal = Formatters.formatNumber(Formatters.kgToDisplay(s.totalVolumeKg, unit))
                        val setsToExport = s.sets.filter { it.isCompleted }.ifEmpty { s.sets }
                        val setsStr = setsToExport.joinToString("; ") { formatSetForAi(it, ex, unit) }

                        sb.appendLine(
                            listOf(
                                dateStr,
                                s.gymName,
                                s.workoutTitle,
                                bwVal,
                                maxLoadVal,
                                addedLoadVal,
                                e1rmVal,
                                bestSetVolVal,
                                sessVolVal,
                                setsStr
                            ).joinToString(",") { escapeCsv(it) }
                        )
                    }
                    return sb.toString().trimEnd()
                }
            }
            is ChartAiExportSource.BodyWeightLogs -> {
                val logs = filteredIndices.mapNotNull { aiExportSource.chronologicalMeasurements.getOrNull(it) }
                if (logs.isNotEmpty()) {
                    val unit = aiExportSource.unit
                    val u = unit.label
                    val len = unit.lengthLabel
                    val sb = StringBuilder()
                    sb.appendLine("date,weight_$u,body_fat_pct,waist_$len,chest_$len,arms_$len,thighs_$len,notes")
                    logs.forEach { m ->
                        val dateStr = formatIsoDateOrLive(m.dateMillis, isLive = false)
                        val wVal = m.weightKg?.let { Formatters.formatNumber(Formatters.kgToDisplay(it, unit)) } ?: ""
                        val bfVal = m.bodyFatPercent?.let { Formatters.formatNumber(it) } ?: ""
                        val waistVal = m.waistCm?.let { Formatters.formatNumber(Formatters.cmToDisplay(it, unit)) } ?: ""
                        val chestVal = m.chestCm?.let { Formatters.formatNumber(Formatters.cmToDisplay(it, unit)) } ?: ""
                        val armsVal = m.armsCm?.let { Formatters.formatNumber(Formatters.cmToDisplay(it, unit)) } ?: ""
                        val thighsVal = m.thighsCm?.let { Formatters.formatNumber(Formatters.cmToDisplay(it, unit)) } ?: ""
                        sb.appendLine(
                            listOf(dateStr, wVal, bfVal, waistVal, chestVal, armsVal, thighsVal, m.notes)
                                .joinToString(",") { escapeCsv(it) }
                        )
                    }
                    return sb.toString().trimEnd()
                }
            }
            null -> Unit
        }

        val bg = backgroundPoints?.takeIf { it.size == points.size }
        val bgFmt = backgroundValueFormatter ?: valueFormatter
        val sb = StringBuilder()
        val header = mutableListOf("date", "label", "value")
        if (bg != null) header += backgroundLabel.lowercase().replace(" ", "_")
        header += "detail"
        sb.appendLine(header.joinToString(",") { escapeCsv(it) })

        points.forEachIndexed { idx, pt ->
            val dateStr = if (pt.timestampMillis > 0L) {
                Formatters.millisToLocalDate(pt.timestampMillis).toString()
            } else {
                pt.label
            }
            val row = mutableListOf(dateStr, pt.label, valueFormatter(pt.value))
            if (bg != null) row += bgFmt(bg[idx].value)
            row += pt.detail.orEmpty()
            sb.appendLine(row.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString().trimEnd()
    }

    fun copyToClipboard(
        context: Context,
        label: String,
        text: String
    ): Result<String> = runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: error("Clipboard unavailable")
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        "Copied AI report — paste into Gemini!"
    }

    suspend fun saveTextToDownloads(
        context: Context,
        content: String,
        fileBaseName: String,
        extension: String,
        mimeType: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = sanitizeFileName(fileBaseName)
            val fileName = "IronLog_${safeName}_${LocalDate.now()}.$extension"
            val bytes = content.toByteArray(Charsets.UTF_8)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/IronLog")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Could not create Downloads entry")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                    } ?: error("Could not open output stream")
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (t: Throwable) {
                    resolver.delete(uri, null, null)
                    throw t
                }
                "Saved to Downloads/IronLog/$fileName"
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "IronLog")
                if (!dir.exists()) dir.mkdirs()
                val outFile = File(dir, fileName)
                outFile.writeBytes(bytes)
                "Saved ${outFile.name}"
            }
        }
    }

    suspend fun shareTextFile(
        context: Context,
        content: String,
        fileBaseName: String,
        extension: String,
        mimeType: String,
        chooserTitle: String
    ): Result<String> = runCatching {
        val outFile = withContext(Dispatchers.IO) {
            val safeName = sanitizeFileName(fileBaseName)
            val fileName = "IronLog_${safeName}_${LocalDate.now()}.$extension"
            val dir = File(context.cacheDir, "exports")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, fileName)
            file.writeText(content, Charsets.UTF_8)
            file
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileBaseName)
            clipData = ClipData.newRawUri(fileBaseName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        withContext(Dispatchers.Main) {
            context.startActivity(chooser)
        }
        "Sharing ${outFile.name}"
    }
}
