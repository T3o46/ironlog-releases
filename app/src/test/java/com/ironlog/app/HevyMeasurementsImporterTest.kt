package com.ironlog.app

import com.ironlog.app.data.backup.HevyMeasurementsImporter
import com.ironlog.app.data.local.entity.BodyMeasurementEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class HevyMeasurementsImporterTest {

    @Test
    fun parseHevyMeasurementsCsv_metricAndImperial() {
        val metricCsv = """
            date,weight_kg,fat_percent,neck_cm,chest_cm,waist_cm,bicep_left_cm,bicep_right_cm,thigh_left_cm,thigh_right_cm
            "15 Jul 2026, 08:00",81.5,14.2,39.0,104.0,82.0,38.0,39.0,60.0,61.0
            "2026-08-01",82.4,14.5,,105.0,82.5,,,,
        """.trimIndent()

        val metricRows = HevyMeasurementsImporter.parseMeasurementsCsv(metricCsv)
        assertEquals(2, metricRows.size)
        assertEquals(81.5, metricRows[0].weightKg!!, 0.01)
        assertEquals(14.2, metricRows[0].bodyFatPercent!!, 0.01)
        assertEquals(104.0, metricRows[0].chestCm!!, 0.01)
        assertEquals(38.5, metricRows[0].armsCm!!, 0.01)
        assertEquals(60.5, metricRows[0].thighsCm!!, 0.01)
        assertNotNull(metricRows[1].weightKg)
        assertEquals(82.4, metricRows[1].weightKg!!, 0.01)

        val imperialCsv = """
            date,weight_lbs,fat_percent,waist_in
            "10 Sep 2026",180,15.0,32
        """.trimIndent()

        val impRows = HevyMeasurementsImporter.parseMeasurementsCsv(imperialCsv)
        assertEquals(1, impRows.size)
        assertEquals(81.64, impRows[0].weightKg!!, 0.05)
        assertEquals(81.28, impRows[0].waistCm!!, 0.1)
    }

    @Test
    fun resolveBodyweightForTimestamp_usesClosestPriorMeasurement() {
        fun millis(y: Int, m: Int, d: Int): Long =
            LocalDate.of(y, m, d).atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val logs = listOf(
            BodyMeasurementEntity(dateMillis = millis(2026, 1, 10), weightKg = 74.0),
            BodyMeasurementEntity(dateMillis = millis(2026, 3, 15), weightKg = 78.5),
            BodyMeasurementEntity(dateMillis = millis(2026, 6, 1), weightKg = 82.0)
        )

        // Workout before first log -> earliest weight
        assertEquals(74.0, HevyMeasurementsImporter.resolveBodyweightForTimestamp(millis(2026, 1, 2), logs, 75.0), 0.01)
        // Workout between Jan and Mar -> Jan weight (74.0)
        assertEquals(74.0, HevyMeasurementsImporter.resolveBodyweightForTimestamp(millis(2026, 2, 20), logs, 75.0), 0.01)
        // Workout after Mar, before Jun -> Mar weight (78.5)
        assertEquals(78.5, HevyMeasurementsImporter.resolveBodyweightForTimestamp(millis(2026, 4, 12), logs, 75.0), 0.01)
        // Workout after Jun -> Jun weight (82.0)
        assertEquals(82.0, HevyMeasurementsImporter.resolveBodyweightForTimestamp(millis(2026, 7, 1), logs, 75.0), 0.01)
    }
}
