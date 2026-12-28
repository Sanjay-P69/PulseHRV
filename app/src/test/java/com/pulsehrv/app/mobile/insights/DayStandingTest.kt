package com.pulsehrv.app.mobile.insights

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DayStandingTest {
    @Test fun aDayIsComparedWithTheWeekBefore() {
        assertEquals("Above your week", DayStanding.word(40, 36))
        assertEquals("About your usual", DayStanding.word(39, 36))
        assertEquals("Below your week", DayStanding.word(32, 36))
        assertEquals("Day average", DayStanding.word(32, null))
    }

    @Test fun theSentenceSaysWhenTheNightWasShort() {
        assertEquals("A steady day after a short night.", DayStanding.sentence(36, 36, 300))
        assertEquals("A lower day than your week.", DayStanding.sentence(30, 36, 420))
        assertEquals("A short night.", DayStanding.sentence(null, 36, 300))
        assertNull(DayStanding.sentence(null, null, null))
    }

    @Test fun wholeDayAveragesLookOnlyAtEarlierDays() {
        val zone = java.time.ZoneOffset.UTC
        fun at(day: Int, hour: Int) = java.time.LocalDateTime.of(2026, 12, day, hour, 0).toInstant(zone).toEpochMilli()
        val a = HourAverages(listOf(at(26, 2) to 20f, at(27, 23) to 40f, at(28, 1) to 50f), zone, window = HourAverages.ALL_DAY).at(at(28, 12))
        assertEquals(50, a.today)
        assertEquals(30, a.d3)
    }
}
