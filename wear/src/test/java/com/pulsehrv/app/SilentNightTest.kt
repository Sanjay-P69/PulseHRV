package com.pulsehrv.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SilentNightTest {
    @Test fun automaticReadingsAreQuietFromTenToSix() {
        listOf(22, 23, 0, 3, 5).forEach { assertTrue("$it", SilentNight.isQuiet(true, "HOURLY_SCHEDULED", it)) }
        listOf(6, 7, 13, 21).forEach { assertFalse("$it", SilentNight.isQuiet(true, "HOURLY_SCHEDULED", it)) }
    }
    @Test fun aReadingStartedByHandAlwaysBuzzes() = assertFalse(SilentNight.isQuiet(true, "MANUAL_180S", 2))
    @Test fun switchedOff() = assertFalse(SilentNight.isQuiet(false, "HOURLY_SCHEDULED", 2))
    @Test fun morningReadingIsThreeMinutes() = assertEquals(180, MorningReading.DURATION_SEC)
}
