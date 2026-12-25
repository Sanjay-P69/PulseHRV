package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.MeasurementSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NewerReadingTest {
    private val h = 3_600_000L
    private val main = MeasurementSession(id = "a", timestamp = 10 * h, rmssdStandard = 40f)
    private fun note(all: List<MeasurementSession>, during: Set<String> = emptySet(), now: Long = 11 * h) =
        NewerReading.note(main, all, during, emptyList(), now, 0L) { "${it / h}:00" }

    @Test fun saysWhyANewerReadingIsNotUsed() {
        assertEquals("A newer one at 11:00 is not used: taken during a breathing practice.", note(listOf(main, main.copy(id = "b", timestamp = 11 * h)), setOf("b")))
        assertEquals("A newer one at 11:00 is not used: weak signal.", note(listOf(main, main.copy(id = "b", timestamp = 11 * h, isLowQuality = true))))
    }

    @Test fun aSkippedReadingIsNotCalledAReading() {
        assertEquals("No reading at 11:00: watch off wrist.",
            NewerReading.note(main, listOf(main), emptySet(), listOf(11 * h to "Watch off wrist"), 11 * h, 0L) { "${it / h}:00" })
    }

    @Test fun saysWhenNothingNewerArrived() {
        assertEquals("Nothing newer has reached the phone from the watch.", note(listOf(main), now = 13 * h))
        assertNull(note(listOf(main)))
    }
}
