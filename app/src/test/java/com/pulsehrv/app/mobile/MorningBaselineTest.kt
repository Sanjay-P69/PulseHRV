package com.pulsehrv.app.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MorningBaselineTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 100 * day

    private fun s(i: Int, rmssd: Float, morning: Boolean) = MeasurementSession(
        id = "s$i", timestamp = now - i * day / 4, rmssdStandard = rmssd,
        triggerType = if (morning) "MORNING" else "HOURLY_SCHEDULED"
    )

    @Test
    fun usesAllReadingsUntilThreeMorningOnesExist() {
        val list = (1..10).map { s(it, 30f, false) } + listOf(s(11, 60f, true), s(12, 60f, true))
        val b = ReadingInsights.baseline(list, now)
        assertEquals(30f, b.rmssd, 0.01f)
        assertFalse(b.fromMorning)
    }

    @Test
    fun switchesToMorningReadingsAtThree() {
        val list = (1..10).map { s(it, 30f, false) } + listOf(s(11, 60f, true), s(12, 60f, true), s(13, 60f, true))
        val b = ReadingInsights.baseline(list, now)
        assertEquals(60f, b.rmssd, 0.01f)
        assertTrue(b.fromMorning && b.isPersonal)
        assertEquals("Morning", list.last().getTriggerLabel())
    }
}
