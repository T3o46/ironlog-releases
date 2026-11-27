package com.ironlog.app.data.backup

import androidx.room.withTransaction
import com.ironlog.app.data.local.IronLogDatabase
import com.ironlog.app.data.local.entity.BodyMeasurementEntity
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.util.Formatters
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

data class MeasurementsImportSummary(
    val importedEntries: Int,
    val skippedDuplicates: Int,
    val latestWeightKg: Double?
)

class HevyMeasurementsImporter(private val db: IronLogDatabase) {

    suspend fun importCsv(csvText: String): Result<MeasurementsImportSummary> {
        return runCatching {
            val parsed = parseMeasurementsCsv(csvText)
            if (parsed.isEmpty()) {
                throw IllegalArgumentException("No body measurement rows found in CSV file.")
            }

            var imported = 0
            var skipped = 0
            var latestWeightKg: Double? = null

            db.withTransaction {
                val dao = db.bodyMeasurementDao()
                val existing = dao.getAll()
                val existingDays = existing.map { Formatters.millisToLocalDate(it.dateMillis) }.toMutableSet()

                val toInsert = mutableListOf<BodyMeasurementEntity>()
                for (entry in parsed) {
                    val day = Formatters.millisToLocalDate(entry.dateMillis)
                    if (existingDays.contains(day)) {
                        skipped++
                        continue
                    }
                    existingDays.add(day)
                    toInsert.add(entry)
                    imported++
                }

                if (toInsert.isNotEmpty()) {
                    dao.insertAll(toInsert)
                }

                latestWeightKg = dao.getAll()
                    .sortedByDescending { it.dateMillis }
                    .firstOrNull { it.weightKg != null }
                    ?.weightKg
            }

            MeasurementsImportSummary(
                importedEntries = imported,
                skippedDuplicates = skipped,
                latestWeightKg = latestWeightKg
            )
        }
    }

    companion object {

        private val DATE_ONLY_FORMATTERS: List<DateTimeFormatter> = listOf(
            DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMM yyyy").toFormatter(Locale.ENGLISH),
            DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("dd MMM yyyy").toFormatter(Locale.ENGLISH),
            DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMM d, yyyy").toFormatter(Locale.ENGLISH),
            DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US),
            DateTimeFormatter.ofPattern("MM/dd/yyyy", Locale.US),
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.US)
        )

        fun parseMeasurementsCsv(csvText: String): List<BodyMeasurementEntity> {
            val cleaned = csvText.removePrefix("\uFEFF")
            val records = HevyCsvImporter.parseRfc4180Csv(cleaned)
            if (records.size < 2) return emptyList()

            val headers = records.first().map { it.trim().lowercase(Locale.US) }
            fun idx(vararg names: String): Int {
                for (name in names) {
                    val i = headers.indexOf(name)
                    if (i >= 0) return i
                }
                return -1
            }

            val dateIdx = idx("date", "time", "timestamp", "recorded_at")
            if (dateIdx < 0) {
                throw IllegalArgumentException("Unrecognized Measurements CSV (missing 'date' column).")
            }

            val weightKgIdx = idx("weight_kg", "bodyweight_kg")
            val weightLbsIdx = idx("weight_lbs", "weight_lb", "bodyweight_lbs")
            val weightGenericIdx = idx("weight")
            val fatIdx = idx("fat_percent", "body_fat_percent", "body_fat", "bodyfat")

            val chestCmIdx = idx("chest_cm")
            val chestInIdx = idx("chest_in")
            val waistCmIdx = idx("waist_cm", "abdomen_cm")
            val waistInIdx = idx("waist_in", "abdomen_in")

            val armsCmIdx = idx("arms_cm")
            val armsInIdx = idx("arms_in")
            val bicepLeftCmIdx = idx("bicep_left_cm", "left_bicep_cm")
            val bicepRightCmIdx = idx("bicep_right_cm", "right_bicep_cm")
            val bicepLeftInIdx = idx("bicep_left_in", "left_bicep_in")
            val bicepRightInIdx = idx("bicep_right_in", "right_bicep_in")

            val thighsCmIdx = idx("thighs_cm")
            val thighsInIdx = idx("thighs_in")
            val thighLeftCmIdx = idx("thigh_left_cm", "left_thigh_cm")
            val thighRightCmIdx = idx("thigh_right_cm", "right_thigh_cm")
            val thighLeftInIdx = idx("thigh_left_in", "left_thigh_in")
            val thighRightInIdx = idx("thigh_right_in", "right_thigh_in")

            val neckCmIdx = idx("neck_cm")
            val neckInIdx = idx("neck_in")
            val shouldersCmIdx = idx("shoulders_cm", "shoulder_cm")
            val shouldersInIdx = idx("shoulders_in", "shoulder_in")
            val hipsCmIdx = idx("hips_cm", "hip_cm")
            val hipsInIdx = idx("hips_in", "hip_in")

            val results = mutableListOf<BodyMeasurementEntity>()

            for (i in 1 until records.size) {
                val cols = records[i]
                if (cols.all { it.isBlank() }) continue

                fun num(colIdx: Int): Double? {
                    if (colIdx !in cols.indices) return null
                    val raw = cols[colIdx].trim()
                    if (raw.isEmpty()) return null
                    return raw.toDoubleOrNull()?.takeIf { it > 0.0 }
                }

                val dateMillis = parseMeasurementDateMillis(cols.getOrNull(dateIdx).orEmpty()) ?: continue

                val weightKg = num(weightKgIdx)
                    ?: num(weightLbsIdx)?.let { Formatters.displayToKg(it, WeightUnit.LBS) }
                    ?: num(weightGenericIdx)

                val bodyFat = num(fatIdx)

                val chestCm = num(chestCmIdx)
                    ?: num(chestInIdx)?.let { Formatters.displayToCm(it, WeightUnit.LBS) }

                val waistCm = num(waistCmIdx)
                    ?: num(waistInIdx)?.let { Formatters.displayToCm(it, WeightUnit.LBS) }

                val armsCm = num(armsCmIdx)
                    ?: num(armsInIdx)?.let { Formatters.displayToCm(it, WeightUnit.LBS) }
                    ?: averageOrSingle(num(bicepLeftCmIdx), num(bicepRightCmIdx))
                    ?: averageOrSingle(num(bicepLeftInIdx), num(bicepRightInIdx))?.let {
                        Formatters.displayToCm(it, WeightUnit.LBS)
                    }

                val thighsCm = num(thighsCmIdx)
                    ?: num(thighsInIdx)?.let { Formatters.displayToCm(it, WeightUnit.LBS) }
                    ?: averageOrSingle(num(thighLeftCmIdx), num(thighRightCmIdx))
                    ?: averageOrSingle(num(thighLeftInIdx), num(thighRightInIdx))?.let {
                        Formatters.displayToCm(it, WeightUnit.LBS)
                    }

                val extraNotes = buildList {
                    val neck = num(neckCmIdx) ?: num(neckInIdx)?.let { Formatters.displayToCm(it, WeightUnit.LBS) }
                    val shoulders = num(shouldersCmIdx) ?: num(shouldersInIdx)?.let { Formatters.displayToCm(it, WeightUnit.LBS) }
                    val hips = num(hipsCmIdx) ?: num(hipsInIdx)?.let { Formatters.displayToCm(it, WeightUnit.LBS) }
                    if (neck != null) add("Neck ${Formatters.formatNumber(neck)}cm")
                    if (shoulders != null) add("Shoulders ${Formatters.formatNumber(shoulders)}cm")
                    if (hips != null) add("Hips ${Formatters.formatNumber(hips)}cm")
                }.joinToString(" • ")

                if (weightKg == null && bodyFat == null && chestCm == null && waistCm == null && armsCm == null && thighsCm == null) {
                    continue
                }

                results.add(
                    BodyMeasurementEntity(
                        dateMillis = dateMillis,
                        weightKg = weightKg,
                        bodyFatPercent = bodyFat,
                        chestCm = chestCm,
                        waistCm = waistCm,
                        armsCm = armsCm,
                        thighsCm = thighsCm,
                        notes = extraNotes
                    )
                )
            }
            return results
        }

        private fun averageOrSingle(a: Double?, b: Double?): Double? = when {
            a != null && b != null -> (a + b) / 2.0
            a != null -> a
            b != null -> b
            else -> null
        }

        fun parseMeasurementDateMillis(raw: String): Long? {
            val s = raw.trim()
            if (s.isEmpty()) return null
            // First try full datetime formats from HevyCsvImporter
            HevyCsvImporter.parseTimestampMillis(s)?.let { return it }
            // Then try date-only formats
            for (fmt in DATE_ONLY_FORMATTERS) {
                runCatching {
                    val ld = LocalDate.parse(s, fmt)
                    return ld.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                }
            }
            return null
        }

        /**
         * Resolves the user's bodyweight on a given workout timestamp from chronological body measurements.
         * Uses the latest recorded weight on or before the workout date; if the workout predates all weight
         * logs, uses the earliest logged weight; otherwise falls back to [fallbackKg].
         */
        fun resolveBodyweightForTimestamp(
            workoutTimeMillis: Long,
            measurements: List<BodyMeasurementEntity>,
            fallbackKg: Double
        ): Double {
            val weights = measurements
                .filter { it.weightKg != null && it.weightKg > 0.0 }
                .sortedBy { it.dateMillis }
            if (weights.isEmpty()) return fallbackKg

            val onOrBefore = weights.lastOrNull { it.dateMillis <= workoutTimeMillis }
            return onOrBefore?.weightKg ?: weights.first().weightKg ?: fallbackKg
        }
    }
}
