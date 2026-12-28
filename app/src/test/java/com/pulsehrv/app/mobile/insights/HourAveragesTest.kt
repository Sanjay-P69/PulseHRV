package com.pulsehrv.app.mobile.insights

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class HourAveragesTest {
    private fun t(day: Int, hour: Int) = LocalDateTime.of(2026, 12, day, hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun averages(list: List<Pair<Long, Float>>) = HourAverages(list, ZoneOffset.UTC)

    @Test fun onlyTheSameHoursCountAndEachDayCountsOnce() {
        val a = averages(listOf(t(28, 12) to 32f, t(27, 11) to 20f, t(27, 13) to 30f, t(27, 13) to 40f, t(26, 12) to 20f, t(26, 20) to 90f)).at(t(28, 12))
        assertEquals(32, a.today)
        assertEquals(25, a.d3)
    }

    @Test fun tooFewDaysShowNothing() {
        val a = averages((14..27).map { t(it, 12) to 30f }).at(t(28, 12))
        assertEquals(30, a.d7)
        assertNull(a.d30)
        assertNull(a.today)
        assertEquals("3-day 30 · 7-day 30", a.words())
        assertEquals(30, averages((13..27).map { t(it, 12) to 30f }).at(t(28, 12)).d30)
    }

    @Test fun theWindowGoesRoundMidnight() {
        assertEquals(40, averages(listOf(t(28, 23) to 40f)).at(t(28, 0)).today)
    }
}
