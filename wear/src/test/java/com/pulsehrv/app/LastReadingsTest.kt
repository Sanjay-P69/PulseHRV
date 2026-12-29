package com.pulsehrv.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LastReadingsTest {
    private val readings = listOf(LatestScore.Reading(900L, 30), LatestScore.Reading(500L, 40))

    @Test fun aSkipLeadsUntilAFreshReading() {
        assertTrue(LatestScore.skipOnTop(readings, 1_000L))
        assertFalse(LatestScore.skipOnTop(readings, 800L))
        assertTrue(LatestScore.skipOnTop(emptyList(), 800L))
    }
}