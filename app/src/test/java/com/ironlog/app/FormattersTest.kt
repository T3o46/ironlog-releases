package com.ironlog.app

import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {

    @Test
    fun estimateOneRepMax_epleyFormula() {
        assertEquals(100.0, Formatters.estimateOneRepMax(100.0, 1), 0.01)
        assertEquals(133.33, Formatters.estimateOneRepMax(100.0, 10), 0.05)
        assertEquals(0.0, Formatters.estimateOneRepMax(0.0, 10), 0.01)
        assertEquals(0.0, Formatters.estimateOneRepMax(80.0, 0), 0.01)
    }

    @Test
    fun unitConversion_roundTrip() {
        val originalKg = 82.5
        val lbs = Formatters.kgToDisplay(originalKg, WeightUnit.LBS)
        val backToKg = Formatters.displayToKg(lbs, WeightUnit.LBS)
        assertEquals(originalKg, backToKg, 0.001)
    }

    @Test
    fun restTimeFormatting() {
        assertEquals("1:30", Formatters.formatRestSeconds(90))
        assertEquals("0:45", Formatters.formatRestSeconds(45))
        assertEquals("3:00", Formatters.formatRestSeconds(180))
    }

    @Test
    fun formatNumber_roundsOnlyAfterThirdDecimal() {
        assertEquals("80", Formatters.formatNumber(80.0))
        assertEquals("1000", Formatters.formatNumber(1000.0))
        assertEquals("82.5", Formatters.formatNumber(82.5))
        assertEquals("12.25", Formatters.formatNumber(12.25))
        assertEquals("1.125", Formatters.formatNumber(1.125))
        assertEquals("1.235", Formatters.formatNumber(1.2345))
        assertEquals("1.234", Formatters.formatNumber(1.2344))
        assertEquals("2", Formatters.formatNumber(1.9995))
        assertEquals("0", Formatters.formatNumber(0.0))
        assertEquals("0", Formatters.formatNumber(-0.0))
        assertEquals("0", Formatters.formatNumber(Double.NaN))
        assertEquals("0", Formatters.formatNumber(Double.POSITIVE_INFINITY))
    }

    @Test
    fun formatNumber_floatOverloadAvoidsPrecisionNoise() {
        assertEquals("12.3", Formatters.formatNumber(12.3f))
        assertEquals("100000.1", Formatters.formatNumber(100000.1f))
        assertEquals("1.235", Formatters.formatNumber(1.2345f))
        assertEquals("0", Formatters.formatNumber(Float.NaN))
    }

    @Test
    fun formatVolume_preservesUpToThreeDecimals() {
        assertEquals("12.25 kg", Formatters.formatVolume(12.25, WeightUnit.KG))
        assertEquals("12.345k kg", Formatters.formatVolume(12345.0, WeightUnit.KG))
    }

    @Test
    fun fixRoundedQuarterWeight_mapsPointThreeAndPointEightOnly() {
        assertEquals(0.25, Formatters.fixRoundedQuarterWeight(0.3), 0.0001)
        assertEquals(1.25, Formatters.fixRoundedQuarterWeight(1.3), 0.0001)
        assertEquals(12.25, Formatters.fixRoundedQuarterWeight(12.3), 0.0001)
        assertEquals(52.25, Formatters.fixRoundedQuarterWeight(52.3), 0.0001)

        assertEquals(0.75, Formatters.fixRoundedQuarterWeight(0.8), 0.0001)
        assertEquals(1.75, Formatters.fixRoundedQuarterWeight(1.8), 0.0001)
        assertEquals(12.75, Formatters.fixRoundedQuarterWeight(12.8), 0.0001)
        assertEquals(52.75, Formatters.fixRoundedQuarterWeight(52.8), 0.0001)

        // Floating-point drift
        assertEquals(12.25, Formatters.fixRoundedQuarterWeight(12.299999999999999), 0.0001)
        assertEquals(12.75, Formatters.fixRoundedQuarterWeight(12.800000000000001), 0.0001)

        // Unchanged values
        assertEquals(12.25, Formatters.fixRoundedQuarterWeight(12.25), 0.0001)
        assertEquals(12.75, Formatters.fixRoundedQuarterWeight(12.75), 0.0001)
        assertEquals(12.35, Formatters.fixRoundedQuarterWeight(12.35), 0.0001)
        assertEquals(12.31, Formatters.fixRoundedQuarterWeight(12.31), 0.0001)
        assertEquals(12.5, Formatters.fixRoundedQuarterWeight(12.5), 0.0001)
        assertEquals(80.0, Formatters.fixRoundedQuarterWeight(80.0), 0.0001)
        assertEquals(0.0, Formatters.fixRoundedQuarterWeight(0.0), 0.0001)
    }

    @Test
    fun formatBestSetVolumeBreakdown_formatsRepsTimesLoadEqualsVolume() {
        assertEquals(
            "12 × 50 kg = 600 kg",
            Formatters.formatBestSetVolumeBreakdown(12, 50.0, 600.0, WeightUnit.KG)
        )
        assertEquals(
            "10 × 52.25 kg = 522.5 kg",
            Formatters.formatBestSetVolumeBreakdown(10, 52.25, 522.5, WeightUnit.KG)
        )
        assertEquals(
            "12 × (BW 80 + 15 kg) = 1140 kg",
            Formatters.formatBestSetVolumeBreakdown(12, 95.0, 1140.0, WeightUnit.KG, bwLoadKg = 80.0, addedKg = 15.0)
        )
    }

    @Test
    fun formatBodyweightLoadBreakdown_formatsWithAndWithoutAddedWeight() {
        assertEquals(
            "BW 80 + 15 kg = 95 kg",
            Formatters.formatBodyweightLoadBreakdown(80.0, 15.0, 95.0, WeightUnit.KG)
        )
        assertEquals(
            "BW 80 kg",
            Formatters.formatBodyweightLoadBreakdown(80.0, 0.0, 80.0, WeightUnit.KG)
        )
    }
}
