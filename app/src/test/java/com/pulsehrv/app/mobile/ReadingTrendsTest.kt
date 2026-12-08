package com.pulsehrv.app.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadingTrendsTest {
    private val day = 24L * 60 * 60 * 1000

    @Test
    fun dailyGivesOnePointPerDayWithMedians() {
        val now = ReadingTrends.dayStart(System.currentTimeMillis()) + 12 * 3600_000L
        val s = listOf(
            MeasurementSession(id = "a", timestamp = now, rmssdStandard = 30f, heartRateAvg = 60),
            MeasurementSession(id = "b", timestamp = now - 1000, rmssdStandard = 50f, heartRateAvg = 70),
            MeasurementSession(id = "c", timestamp = now - 1000, rmssdStandard = 40f, heartRateAvg = 65),
            MeasurementSession(id = "x", timestamp = now - 2 * day, rmssdStandard = 99f, isLowQuality = true)
        )
        val pts = ReadingTrends.daily(s, 7, now)
        assertEquals(7, pts.size)
        assertEquals(40f, pts.last().rmssd!!, 0.01f)
        assertEquals(3, pts.last().count)
        assertNull(pts[4].rmssd) // low-quality reading ignored
    }

    @Test
    fun changePctComparesHalves() {
        assertEquals(50, ReadingTrends.changePct(listOf(20f, null, 30f, 30f)))
        assertNull(ReadingTrends.changePct(listOf(null, null, 30f, 30f)))
    }
}
