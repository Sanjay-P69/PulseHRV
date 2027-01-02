package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.insights.TodayLayout.Box
import com.pulsehrv.app.mobile.insights.TodayLayout.Page
import com.pulsehrv.app.mobile.insights.TodayLayout.Part
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayLayoutTest {
    private fun order(page: Page, breathe: Boolean = false) = TodayLayout.of(page, breathe).map { it.box }

    @Test fun theThreeOrdersOfThePage() {
        assertEquals(listOf(Box.LATEST, Box.EXERCISE, Box.RECOVERY, Box.MORNINGS, Box.PROGRESS, Box.HEART, Box.READINGS, Box.FITNESS), order(Page.MORNING))
        assertEquals(listOf(Box.LATEST, Box.PROGRESS, Box.EXERCISE, Box.HEART, Box.READINGS, Box.RECOVERY, Box.MORNINGS, Box.FITNESS), order(Page.DAY))
        assertEquals(listOf(Box.LATEST, Box.PROGRESS, Box.HEART, Box.EXERCISE, Box.READINGS, Box.RECOVERY, Box.MORNINGS, Box.FITNESS), order(Page.EVENING))
    }

    @Test fun breathingIsOfferedFromFiveOnlyFifthAndClosed() {
        val evening = TodayLayout.of(Page.EVENING, true)
        assertEquals(TodayLayout.Place(Box.BREATHING, false), evening[4])
        assertFalse(Box.BREATHING in order(Page.MORNING, true))
        assertFalse(Box.BREATHING in order(Page.DAY, true))
    }

    @Test fun thePageTurnsAtTenOrExerciseFiveAndOne() {
        assertEquals(listOf(Page.EVENING, Page.MORNING, Page.MORNING, Page.DAY, Page.DAY, Page.EVENING, Page.EVENING), listOf(0, 1, 9, 10, 16, 17, 23).map { TodayLayout.page(it, false) })
        assertEquals(Page.DAY, TodayLayout.page(7, true))
        assertEquals(Page.EVENING, TodayLayout.page(18, true))
    }

    @Test fun beforeOneThePageIsStillYesterday() {
        val utc = java.time.ZoneOffset.UTC
        val midnight = 40 * 86_400_000L
        assertEquals(midnight - 1, TodayLayout.pageTime(midnight + 30 * 60_000L, utc))
        assertEquals(midnight + 3_600_000L, TodayLayout.pageTime(midnight + 3_600_000L, utc))
    }

    @Test fun noExerciseSuggestionFromNine() {
        assertEquals(listOf(false, true, true, false, false), listOf(0, 1, 20, 21, 23).map(TodayLayout::adviceTime))
    }

    @Test fun partsChangeAtFourOneFiveAndTen() {
        assertEquals(listOf(Part.NIGHT, Part.MORNING, Part.MORNING, Part.AFTERNOON, Part.EVENING, Part.NIGHT), listOf(3, 4, 12, 13, 17, 22).map(TodayLayout::part))
    }

    @Test fun lowMeansMoreThanThreeUnderTheWeek() {
        assertTrue(TodayLayout.low(28, 32))
        assertFalse(TodayLayout.low(29, 32))
        assertFalse(TodayLayout.low(10, null))
    }

    @Test fun threeLowMorningsInARow() {
        assertTrue(TodayLayout.lowRun(listOf(50f to 40f, 30f to 40f, 31f to 40f, 20f to 40f)))
        assertFalse(TodayLayout.lowRun(listOf(30f to 40f, null to 40f, 20f to 40f)))
    }

    @Test fun aBoxTheUserOpenedNeverVanishesWhenTheHourOpensIt() {
        Page.entries.forEach { p -> TodayLayout.of(p, false).forEach { assertTrue(TodayLayout.isOpen(it, listOf(it.box.name))) } }
    }

    @Test fun theSentenceNeverCheersALowReading() {
        assertEquals("Go gently this morning.", TodayLayout.headline(Part.MORNING, true, false, 2))
        assertEquals("No reading yet today. Tap Measure below.", TodayLayout.headline(Part.AFTERNOON, false, false, null, readToday = false))
    }
}
