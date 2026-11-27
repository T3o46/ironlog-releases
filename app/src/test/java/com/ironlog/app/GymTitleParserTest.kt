package com.ironlog.app

import com.ironlog.app.util.GymTitleParser
import org.junit.Assert.assertEquals
import org.junit.Test

class GymTitleParserTest {

    @Test
    fun extractGymFromTitle_variousFormats() {
        assertEquals("Pulse", GymTitleParser.extractGymFromTitle("Push Day Pulse"))
        assertEquals("Next Level", GymTitleParser.extractGymFromTitle("Leg Day - Next Level"))
        assertEquals("Flais", GymTitleParser.extractGymFromTitle("Upper Body (Flais)"))
        assertEquals("Titanic", GymTitleParser.extractGymFromTitle("Pull @ Titanic"))
        assertEquals(
            "Next Level",
            GymTitleParser.extractGymFromTitle("Pull Day Next Level", listOf("Next Level", "Pulse"))
        )
        assertEquals("", GymTitleParser.extractGymFromTitle("Push Day"))
        assertEquals("", GymTitleParser.extractGymFromTitle("Morning Workout"))
    }

    @Test
    fun stripGymFromTitle_removesTrailingGymCleanly() {
        assertEquals("Push Day", GymTitleParser.stripGymFromTitle("Push Day Pulse", "Pulse"))
        assertEquals("Leg Day", GymTitleParser.stripGymFromTitle("Leg Day - Next Level", "Next Level"))
        assertEquals("Upper Body", GymTitleParser.stripGymFromTitle("Upper Body (Flais)", "Flais"))
        assertEquals("Pull", GymTitleParser.stripGymFromTitle("Pull @ Titanic", "Titanic"))
        assertEquals("Pulse", GymTitleParser.stripGymFromTitle("Pulse", "Pulse"))
    }
}
