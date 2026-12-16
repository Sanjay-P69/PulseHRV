package com.pulsehrv.app.mobile.insights

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsMathTest {
    private val H = 3_600_000L
    private val day = 100L * 24 * H

    @Test fun cv_isSdnnOverMeanRr() {
        assertEquals(5f, ReadingScores.cvPct(40f, 800)!!, 0.001f)
        assertNull(ReadingScores.cvPct(0f, 800))
    }

    @Test fun hrvScore_lnScaledAndClamped() {
        assertEquals(58, ReadingScores.hrvScore(43f))      // ln 43 = 3.76 → 57.9
        assertEquals(100, ReadingScores.hrvScore(5000f))
        assertNull(ReadingScores.hrvScore(0f))
    }

    @Test fun restShare_fiftyAtNormal_higherWhenCalmer() {
        assertEquals(50, ReadingScores.restSharePct(40f, 60f, 100f, 40f, 60f, 100f))
        assertTrue(ReadingScores.restSharePct(60f, 52f, 70f, 40f, 60f, 100f)!! > 60)
        assertTrue(ReadingScores.restSharePct(25f, 75f, 180f, 40f, 60f, 100f)!! < 40)
    }

    @Test fun inNormal_countsWithinTwentyPercentAndSkipsMissing() {
        assertEquals(2 to 3, ReadingScores.inNormalCount(listOf(40f to 42f, 66f to 60f, 200f to 100f, 0f to 10f)))
    }

    private fun p(hoursFromMidnight: Double, rmssd: Float, d: Long = day) =
        NightInsight.Point(d + (hoursFromMidnight * H).toLong(), rmssd, 55, 80f, 30, false)

    @Test fun trend_risingFallingFlat() {
        assertEquals(NightInsight.Trend.RISING, NightInsight.trend(listOf(p(-1.0, 30f), p(1.0, 35f), p(3.0, 45f), p(5.0, 50f))))
        assertEquals(NightInsight.Trend.FALLING, NightInsight.trend(listOf(p(-1.0, 50f), p(1.0, 45f), p(3.0, 35f), p(5.0, 30f))))
        assertEquals(NightInsight.Trend.FLAT, NightInsight.trend(listOf(p(-1.0, 40f), p(1.0, 41f), p(3.0, 40f))))
        assertEquals(NightInsight.Trend.UNKNOWN, NightInsight.trend(listOf(p(1.0, 40f))))
    }

    @Test fun summarize_usesSleepWindowAndNormalNight() {
        // Previous 5 nights at 40 ms; last night 46 ms → +15 %.
        val prev = (1..5).flatMap { k -> listOf(p(1.0, 40f, day - k * 24 * H), p(3.0, 40f, day - k * 24 * H)) }
        val last = listOf(p(0.0, 40f), p(2.0, 46f), p(4.0, 52f))
        val outside = p(10.0, 10f)  // daytime, not part of the night
        val sleep = NightInsight.SleepInfo(day - 1 * H, day + 6 * H, mapOf("Awake" to 20L))
        val s = NightInsight.summarize(day, prev + last + outside, { if (it == day) sleep else null }, 60f, 100f)
        assertEquals(46f, s.avgRmssd!!, 0.01f)
        assertEquals(40f, s.normalNightRmssd!!, 0.01f)
        assertEquals(15, s.pctVsNormal)
        assertEquals(NightInsight.Trend.RISING, s.trend)
        assertEquals("Recovered well last night", s.title)
        assertEquals(400L, sleep.asleepMinutes)
        assertEquals(7, s.last7.size)
        assertEquals(NightInsight.Tone.NONE, s.last7[0].tone) // 6 nights ago: no readings
    }

    @Test fun summarize_noReadings_saysHowToTurnOn() {
        val s = NightInsight.summarize(day, emptyList(), { null }, 60f, 100f)
        assertNull(s.avgRmssd)
        assertEquals("No night readings", s.title)
    }
}
