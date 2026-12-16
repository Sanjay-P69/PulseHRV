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

    @Test fun sleepDebt_sumsShortfallOnly() {
        assertEquals(90L, NightInsight.sleepDebt(listOf(420L, 390L, 480L), 450L))
    }

    @Test fun stability_usesWakeupsAndAwakeMinutes() {
        assertEquals(NightInsight.Tone.GOOD, NightInsight.stabilityTone(NightInsight.SleepInfo(0, 1, mapOf("Awake" to 10L), 1)))
        assertEquals(NightInsight.Tone.LOW, NightInsight.stabilityTone(NightInsight.SleepInfo(0, 1, mapOf("Awake" to 60L), 6)))
    }

    @Test fun earlyDip_lowestHrInFirstHalf() {
        fun hp(h: Double, hr: Int) = NightInsight.Point(day + (h * H).toLong(), 40f, hr, 80f, 30, false)
        assertEquals(true, NightInsight.earlyDip(listOf(hp(0.0, 60), hp(1.0, 52), hp(4.0, 56), hp(6.0, 58))))
        assertEquals(false, NightInsight.earlyDip(listOf(hp(0.0, 60), hp(2.0, 59), hp(5.0, 52), hp(6.0, 55))))
    }

    @Test fun summarize_tonightWindowFromUsualWakeAndDebt() {
        // Every night: bed 23:00, wake 06:00 → 7 h asleep, 30 min short of 7h30 → debt 7×30 = 210 min.
        val sleepFor = { d: Long -> NightInsight.SleepInfo(d - 1 * H, d + 6 * H, emptyMap()) }
        val s = NightInsight.summarize(day, emptyList(), sleepFor, 60f, 100f)
        val t = s.tonight!!
        assertEquals(210L, t.debtMin)
        assertEquals(450L + 52L, t.needMin)
        assertEquals(12 * 60, t.wakeMin)           // 06:00 = 12 h after 18:00
        assertEquals(12 * 60 - 502 - 15, t.bedFromMin)
        assertEquals(NightInsight.Tone.GOOD, s.dots.last().length)  // 30 min short is still within range
        assertEquals(NightInsight.Tone.GOOD, s.dots.last().schedule)
    }
}

class HrvGeometryTest {
    @Test fun histogram_50msBinsAndMode() {
        val h = HrvGeometry.histogram(listOf(810, 820, 830, 870, 790))
        assertEquals(listOf(750, 800, 850), h.bins.map { it.fromMs })
        assertEquals(825, h.modeMs)
        assertEquals(60f, h.amoPct, 0.01f)
    }

    @Test fun poincare_sd1IsRmssdOverRoot2ForAlternatingBeats() {
        // Alternating 800/840: successive differences ±40 → SD1 = sqrt(var(diff)/2) ≈ 40·sqrt(n/(n-1))/√2
        val beats = (0 until 21).map { it to if (it % 2 == 0) 800 else 840 }
        val p = HrvGeometry.poincare(beats, beats.map { it.first }.toSet())
        assertEquals(20, beats.size - 1)
        assertTrue(p.sd1 in 28f..30f)
        assertTrue(p.sd2 < 5f)
    }

    @Test fun poincare_removedBeatMarksPairsNotKept_andGapBreaksPairs() {
        val beats = listOf(0 to 800, 1 to 810, 2 to 400, 3 to 805, 5 to 800)
        val p = HrvGeometry.poincare(beats, setOf(0, 1, 3, 5))
        assertEquals(3, p.pairs.size)            // 3→5 is not consecutive
        assertEquals(1, p.pairs.count { it.kept })
    }
}
