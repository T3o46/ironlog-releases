package com.ironlog.app.util

import com.ironlog.app.data.model.WeightUnit
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Formatters {
    private const val KG_TO_LBS = 2.20462262185
    private const val CM_TO_IN = 0.3937007874

    private val dateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())
    private val shortDateFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    private val isoDateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)

    fun kgToDisplay(kg: Double, unit: WeightUnit): Double =
        if (unit == WeightUnit.KG) kg else kg * KG_TO_LBS

    fun displayToKg(value: Double, unit: WeightUnit): Double =
        if (unit == WeightUnit.KG) value else value / KG_TO_LBS

    fun cmToDisplay(cm: Double, unit: WeightUnit): Double =
        if (unit == WeightUnit.KG) cm else cm * CM_TO_IN

    fun displayToCm(value: Double, unit: WeightUnit): Double =
        if (unit == WeightUnit.KG) value else value / CM_TO_IN

    private fun formatBigDecimal(value: BigDecimal): String {
        val rounded = value.setScale(3, RoundingMode.HALF_UP)
        return if (rounded.compareTo(BigDecimal.ZERO) == 0) {
            "0"
        } else {
            rounded.stripTrailingZeros().toPlainString()
        }
    }

    fun formatNumber(value: Double): String =
        if (!value.isFinite()) "0" else formatBigDecimal(BigDecimal.valueOf(value))

    fun formatNumber(value: Float): String =
        if (!value.isFinite()) "0" else formatBigDecimal(BigDecimal(value.toString()))

    /**
     * Restores weights previously rounded to 1 decimal place:
     * fractional `.3` -> `.25` and `.8` -> `.75`. All other values are returned unchanged.
     */
    fun fixRoundedQuarterWeight(value: Double): Double {
        if (!value.isFinite() || value <= 0.0) return value
        val scaled = BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP)
        val whole = scaled.setScale(0, RoundingMode.DOWN)
        val frac = scaled.subtract(whole)
        return when {
            frac.compareTo(BigDecimal("0.3")) == 0 -> whole.add(BigDecimal("0.25")).toDouble()
            frac.compareTo(BigDecimal("0.8")) == 0 -> whole.add(BigDecimal("0.75")).toDouble()
            else -> value
        }
    }

    fun formatWeight(kg: Double, unit: WeightUnit, includeUnit: Boolean = true): String {
        val converted = kgToDisplay(kg, unit)
        val formatted = formatNumber(converted)
        return if (includeUnit) "$formatted ${unit.label}" else formatted
    }

    fun formatBodyweightLoadParts(
        bwLoadKg: Double,
        addedKg: Double,
        unit: WeightUnit
    ): String {
        val bwNum = formatNumber(kgToDisplay(bwLoadKg, unit))
        return if (addedKg > 0.0) {
            "BW $bwNum + ${formatWeight(addedKg, unit)}"
        } else {
            "BW $bwNum ${unit.label}"
        }
    }

    fun formatBodyweightLoadBreakdown(
        bwLoadKg: Double,
        addedKg: Double,
        totalLoadKg: Double,
        unit: WeightUnit
    ): String {
        val parts = formatBodyweightLoadParts(bwLoadKg, addedKg, unit)
        return if (addedKg > 0.0) {
            "$parts = ${formatWeight(totalLoadKg, unit)}"
        } else {
            parts
        }
    }

    fun formatBestSetVolumeBreakdown(
        reps: Int,
        loadKg: Double,
        volumeKg: Double,
        unit: WeightUnit,
        bwLoadKg: Double = 0.0,
        addedKg: Double = 0.0
    ): String {
        if (reps <= 0 || loadKg <= 0.0) return formatWeight(volumeKg, unit)
        if (bwLoadKg > 0.0) {
            val parts = formatBodyweightLoadParts(bwLoadKg, addedKg, unit)
            return if (addedKg > 0.0) {
                "$reps × ($parts) = ${formatWeight(volumeKg, unit)}"
            } else {
                "$reps × $parts = ${formatWeight(volumeKg, unit)}"
            }
        }
        return "$reps × ${formatWeight(loadKg, unit)} = ${formatWeight(volumeKg, unit)}"
    }

    fun formatLength(cm: Double, unit: WeightUnit, includeUnit: Boolean = true): String {
        val converted = cmToDisplay(cm, unit)
        val formatted = formatNumber(converted)
        return if (includeUnit) "$formatted ${unit.lengthLabel}" else formatted
    }

    fun formatVolume(volumeKg: Double, unit: WeightUnit): String {
        val converted = kgToDisplay(volumeKg, unit)
        return when {
            converted >= 1_000_000 -> "${formatNumber(converted / 1_000_000.0)}M ${unit.label}"
            converted >= 10_000 -> "${formatNumber(converted / 1_000.0)}k ${unit.label}"
            else -> "${formatNumber(converted)} ${unit.label}"
        }
    }

    fun formatDurationMillis(millis: Long): String {
        val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }

    fun formatElapsedClock(millis: Long): String {
        val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatRestSeconds(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val m = safe / 60
        val s = safe % 60
        return String.format(Locale.US, "%d:%02d", m, s)
    }

    fun formatDate(millis: Long): String {
        val zdt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        return zdt.format(dateFormatter)
    }

    fun formatShortDate(millis: Long): String {
        val zdt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        return zdt.format(shortDateFormatter)
    }

    fun formatTime(millis: Long): String {
        val zdt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        return zdt.format(timeFormatter)
    }

    fun formatIsoDateTime(millis: Long): String {
        val zdt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        return zdt.format(isoDateTimeFormatter)
    }

    fun millisToLocalDate(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

    /**
     * Epley estimated 1RM formula. Returns 0 for invalid weight/reps.
     */
    fun estimateOneRepMax(weightKg: Double, reps: Int): Double {
        if (weightKg <= 0.0 || reps <= 0) return 0.0
        if (reps == 1) return weightKg
        return weightKg * (1.0 + reps / 30.0)
    }

    fun parseClusterReps(clusterReps: String?): List<Int> {
        if (clusterReps.isNullOrBlank()) return emptyList()
        return clusterReps.split("+")
            .mapNotNull { it.trim().toIntOrNull()?.takeIf { n -> n > 0 } }
    }

    fun formatClusterRepsString(completedReps: List<Int>): String? {
        return completedReps.filter { it > 0 }
            .takeIf { it.isNotEmpty() }
            ?.joinToString("+")
    }

    fun formatClusterSummary(clusterReps: String?, clusterRestSeconds: Int?): String? {
        val clean = clusterReps?.trim().orEmpty()
        if (clean.isEmpty()) return null
        return if (clusterRestSeconds != null && clusterRestSeconds > 0) {
            "$clean • ${clusterRestSeconds}s intra"
        } else {
            clean
        }
    }
}
