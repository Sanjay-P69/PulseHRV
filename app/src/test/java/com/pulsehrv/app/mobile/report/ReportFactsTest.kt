package com.pulsehrv.app.mobile.report

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

class ReportFactsTest {
    private fun at(day: Int, hour: Int) = Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, day, hour, 0) }.timeInMillis

    @Test fun nightBelongsToTheDayItEndedAndTheLongestWins() {
        val night = ReportFacts.Span(at(29, 23), at(30, 6))
        val nap = ReportFacts.Span(at(30, 9), at(30, 10))
        val days = ReportFacts.nights(listOf(nap, night), at(31, 12), 3)
        assertEquals(listOf(null, night, null), days.map { it.second })
    }

    @Test fun tonightIsPlacedAmongRecordedNightsOnly() {
        assertEquals("Second longest of 3 recorded nights. Average 5 h 0 min.", ReportFacts.placeInWeek(listOf(360L, null, 240L, 300L)))
        assertEquals("The shortest of 3 recorded nights. Average 5 h 0 min.", ReportFacts.placeInWeek(listOf(360L, 300L, 240L)))
        assertNull(ReportFacts.placeInWeek(listOf(300L, null)))
    }

    @Test fun readingBeforeAndAfterAreTheNearestWithinThreeHours() {
        val r = listOf(at(30, 5) to 50f, at(30, 8) to 44f, at(30, 10) to 31f)
        assertEquals(44f, ReportFacts.near(r, at(30, 9), before = true))
        assertEquals(31f, ReportFacts.near(r, at(30, 9), before = false))
        assertNull(ReportFacts.near(r, at(30, 20), before = false))
    }

    @Test fun oneSessionSharedByTwoAppsIsCountedOnce() {
        val fitify = listOf(com.pulsehrv.app.mobile.fitify.FitifyWorkout(at(30, 9), "Sets", 24, 200, emptyList(), 0))
        val others = listOf(Triple(at(30, 9) + 60_000L, at(30, 9) + 20 * 60_000L, "Strap"), Triple(at(30, 18), at(30, 19), "Walking"))
        assertEquals(listOf("Sets" to 24, "Walking" to 60), ExercisePeriodPdf.merge(fitify, others, at(1, 0)).map { it.name to it.minutes })
    }

    @Test fun minutesAreAddedByWeekEndingToday() {
        val items = listOf(at(31, 9) to 24, at(25, 9) to 10, at(24, 9) to 30)
        assertEquals(listOf(30, 34), ReportFacts.weeklyMinutes(items, at(31, 12), 2))
    }
}
