package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.PersonalNormal
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.ReadingTrends
import org.junit.Assert.*
import org.junit.Test

class HistoryPeriodTest {
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val today = ReadingTrends.dayStart(1_797_500_000_000L)
    private val now = today + 15 * hour

    private fun s(daysAgo: Int, atHour: Int, rmssd: Float, morning: Boolean = false, low: Boolean = false, energy: Int = 60, seconds: Int = 180) =
        MeasurementSession(id = "$daysAgo-$atHour", timestamp = today - daysAgo * day + atHour * hour, rmssdStandard = rmssd, heartRateAvg = 60, energyWelltory = energy,
            triggerType = if (morning) "MORNING" else "HOURLY_SCHEDULED", isLowQuality = low, durationSeconds = seconds)

    private fun stats(list: List<MeasurementSession>, m: HistoryMetric = HistoryMetric.HRV, month: Boolean = false, mornings: Boolean = true) =
        HistoryPeriod.stats(list, m, month, mornings, ReadingInsights.baseline(list, now), now)

    @Test fun week_takesTheMorningReadingOfEachDay() {
        val list = (0..6).flatMap { listOf(s(it, 7, 50f - it, true), s(it, 14, 30f)) } + s(0, 8, 5f, true, low = true)
        val st = stats(list)
        assertEquals(listOf(44f, 45f, 46f, 47f, 48f, 49f, 50f), st.points.map { it.value })
        assertTrue(st.mornings)
        assertEquals(today, st.points.last().from)
        assertEquals("switched off: the middle of the day's readings", 50f, stats(list, mornings = false).points.last().value!!, 0.01f)
    }

    @Test fun withoutMornings_everyReadingIsUsed_andSaidSo() {
        val st = stats((0..6).map { s(it, 14, 40f) })
        assertFalse(st.mornings); assertEquals(40f, st.average!!, 0.01f)
    }

    @Test fun month_isFourWeeks_withGaps() {
        val st = stats((0..27).filter { it !in 7..13 }.map { s(it, 7, if (it < 7) 60f else 40f, true) }, month = true)
        assertEquals(listOf(40f, 40f, null, 60f), st.points.map { it.value })
    }

    @Test fun changeFromThePeriodBefore() {
        fun two(nowV: Float, before: Float, e1: Int = 60, e2: Int = 60) = (0..6).map { s(it, 7, nowV, true, energy = e1) } + (7..13).map { s(it, 7, before, true, energy = e2) }
        assertEquals("Up 4% from the period before", stats(two(52f, 50f)).change)
        assertEquals("No change", stats(two(50f, 50f)).change)
        assertEquals("Down 1 from the period before", stats(two(50f, 50f, 67, 68), HistoryMetric.ENERGY).change)
        assertEquals("Nothing earlier to compare with", stats((0..6).map { s(it, 7, 50f, true) }).change)
        assertEquals("No readings", stats(emptyList()).change)
    }

    @Test fun headlines() {
        val range = PersonalNormal.Range(38f, 46f, 20, 30)
        fun h(month: Boolean, vararg v: Float?) = HistoryPeriod.headline(PeriodStats(HistoryMetric.HRV, v.map { PeriodPoint(0, 1, it) }, 1f, null, range, true), month)
        assertEquals("All 3 mornings in or above your normal", h(false, 40f, 50f, 38f))
        assertEquals("2 of 3 mornings in or above your normal", h(false, 40f, 50f, 30f))
        assertEquals("All 2 mornings below your normal", h(false, 30f, null, 31f))
        assertEquals("Rising for three weeks in a row", h(true, 40f, 42f, 44f, 48f))
        assertEquals("Falling for two weeks in a row", h(true, 40f, 44f, 42f, 39f))
        assertEquals("3 of 4 weeks in or above your normal", h(true, 44f, 40f, 30f, 41f))
        assertEquals("No clear readings yet", h(false, null))
    }

    @Test fun longerMorningReading_isMarkedOnce() {
        val list = (3..9).map { s(it, 7, 50f, true, seconds = 120) } + (0..2).map { s(it, 7, 50f, true, seconds = 180) }
        assertEquals(today - 2 * day, HistoryPeriod.longerSince(list, today - 6 * day, today + day))
        assertNull("before the shown days", HistoryPeriod.longerSince(list, today - day, today + day))
        assertNull(HistoryPeriod.longerSince((0..5).map { s(it, 7, 50f, true) }, 0, now))
    }

    @Test fun wordForAnAverage() {
        val r = PersonalNormal.Range(40f, 60f, 20, 30)
        assertEquals(listOf(ReadingInsights.State.STRAINED, ReadingInsights.State.BUSY, ReadingInsights.State.BALANCED, ReadingInsights.State.RECOVERED), listOf(30f, 39f, 40f, 61f).map { HistoryPeriod.wordFor(it, r) })
    }
}
