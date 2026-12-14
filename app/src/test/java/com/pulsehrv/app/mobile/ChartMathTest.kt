package com.pulsehrv.app.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChartMathTest {

    @Test
    fun baselineBandNeedsSevenDaysOfData() {
        assertNull(ChartMath.baselineBand(listOf(30f, 32f, null, 34f, 36f, 38f, 40f)))
    }

    @Test
    fun baselineBandIsMeanPlusMinusSampleSd() {
        // 7 values 30..42 step 2: mean 36, sample SD = sqrt(112/6) = 4.32
        val b = ChartMath.baselineBand(listOf(null, 30f, 32f, 34f, 36f, 38f, 40f, 42f))!!
        assertEquals(36f, b.mean, 0.01f)
        assertEquals(4.32f, b.sd, 0.01f)
        assertEquals(31.68f, b.low, 0.01f)
        assertEquals(40.32f, b.high, 0.01f)
        assertEquals(7, b.days)
    }

    @Test
    fun baselineBandUsesOnlyTheLast14Values() {
        val old = List(10) { 100f }
        val recent = List(14) { 40f }
        val b = ChartMath.baselineBand(old + recent)!!
        assertEquals(40f, b.mean, 0.01f)
        assertEquals(0f, b.sd, 0.01f)
    }

    @Test
    fun niceTicksAreRoundAndCoverTheRange() {
        assertEquals(listOf(20f, 30f, 40f, 50f, 60f), ChartMath.niceTicks(23f, 58f, 4))
        assertEquals(listOf(600f, 700f, 800f, 900f, 1000f), ChartMath.niceTicks(640f, 980f, 4))
        assertEquals(listOf(40f, 45f, 50f), ChartMath.niceTicks(41f, 49f, 3))
    }

    @Test
    fun niceTicksHandleAFlatRange() {
        val t = ChartMath.niceTicks(50f, 50f, 4)
        assert(t.first() <= 50f && t.last() >= 50f && t.size >= 2)
    }

    @Test
    fun nearestIndexSkipsMissingDays() {
        val present = listOf(true, false, false, true, true)
        // 5 points over x 0..400 → 0, 100, 200, 300, 400. x = 180 is nearest to index 2 (missing) → nearest present is 3.
        assertEquals(3, ChartMath.nearestIndex(180f, 0f, 400f, 5) { present[it] })
        assertEquals(0, ChartMath.nearestIndex(-50f, 0f, 400f, 5) { present[it] })
        assertEquals(4, ChartMath.nearestIndex(999f, 0f, 400f, 5) { present[it] })
        assertNull(ChartMath.nearestIndex(100f, 0f, 400f, 3) { false })
    }

    @Test
    fun nearestIndexWithASinglePoint() {
        assertEquals(0, ChartMath.nearestIndex(300f, 0f, 400f, 1) { true })
    }

    @Test
    fun nearestByValueFindsClosestTime() {
        val xs = listOf(0f, 0.8f, 2.0f, 3.1f)
        assertEquals(1, ChartMath.nearestByValue(1.3f, xs))
        assertEquals(2, ChartMath.nearestByValue(1.5f, xs))
        assertEquals(0, ChartMath.nearestByValue(-4f, xs))
        assertEquals(3, ChartMath.nearestByValue(99f, xs))
        assertNull(ChartMath.nearestByValue(1f, emptyList()))
    }

    @Test
    fun elapsedSecondsStartAtZeroAndAddIntervals() {
        val e = ChartMath.elapsedSeconds(listOf(1000, 800, 1200))
        assertEquals(listOf(0f, 0.8f, 2.0f), e)
    }

    @Test
    fun timeTicksEveryMinuteForLongReadings() {
        assertEquals(listOf(0, 60, 120, 180), ChartMath.timeTicks(185f))
        assertEquals(listOf(0, 30, 60), ChartMath.timeTicks(75f))
        assertEquals(listOf(0, 120, 240, 360), ChartMath.timeTicks(400f))
    }

    @Test
    fun clockFormatsElapsedTime() {
        assertEquals("0:05", ChartMath.clock(5.4f))
        assertEquals("2:03", ChartMath.clock(123f))
    }

    @Test
    fun describeDeltaSaysWhereTheValueSitsInWords() {
        val band = ChartMath.Band(mean = 43f, sd = 3f, days = 10) // normal 40–46
        assertEquals("+3 ms vs baseline · within your normal", ChartMath.describeDelta(46f, band, 0f, true, "ms"))
        assertEquals("+7 ms vs baseline · above your normal (better)", ChartMath.describeDelta(50f, band, 0f, true, "ms"))
        assertEquals("−6 bpm vs baseline · below your normal (better)", ChartMath.describeDelta(37f, band, 0f, false, "bpm"))
        assertEquals("+5 points vs baseline (worse)", ChartMath.describeDelta(45f, null, 40f, false, "%"))
        assertEquals("Same as baseline", ChartMath.describeDelta(40f, null, 40f, true, "ms"))
    }
}
