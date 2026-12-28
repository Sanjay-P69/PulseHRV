package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.insights.TodayLayout.Box
import com.pulsehrv.app.mobile.insights.TodayLayout.Part
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayLayoutTest {
    private fun open(part: Part, low: Boolean = false) = TodayLayout.of(part, low).filter { it.open }.map { it.box }

    @Test fun eachPartOfTheDayOpensItsOwnBoxes() {
        assertEquals(listOf(Box.LATEST, Box.RECOVERY, Box.MORNINGS), open(Part.MORNING))
        assertEquals(listOf(Box.LATEST, Box.PROGRESS, Box.READINGS), open(Part.AFTERNOON))
        assertEquals(listOf(Box.LATEST, Box.PROGRESS), open(Part.EVENING))
        assertEquals(listOf(Box.LATEST), open(Part.NIGHT))
    }

    @Test fun lowHrvBringsBreathingUpAfterOnePm() {
        assertEquals(listOf(Box.LATEST, Box.BREATHING, Box.PROGRESS), open(Part.EVENING, low = true))
        assertEquals(open(Part.MORNING), open(Part.MORNING, low = true))
    }

    @Test fun everyBoxIsThereOnceWhateverTheHour() {
        Part.entries.forEach { p -> listOf(false, true).forEach { low -> assertEquals(Box.entries.toSet(), TodayLayout.of(p, low).map { it.box }.toSet()); assertEquals(Box.entries.size, TodayLayout.of(p, low).size) } }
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
        Part.entries.forEach { p -> TodayLayout.of(p, false).forEach { assertTrue(TodayLayout.isOpen(it, listOf(it.box.name))) } }
    }

    @Test fun theSentenceNeverCheersALowReading() {
        assertEquals("Go gently this morning.", TodayLayout.headline(Part.MORNING, true, false, 2))
        assertEquals("No reading yet today. Tap Measure below.", TodayLayout.headline(Part.AFTERNOON, false, false, null, readToday = false))
    }
}
