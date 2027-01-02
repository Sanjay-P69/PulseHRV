package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.insights.TodayCustom.Show
import com.pulsehrv.app.mobile.insights.TodayCustom.Slot
import com.pulsehrv.app.mobile.insights.TodayLayout.Box
import com.pulsehrv.app.mobile.workout.FitnessBands
import org.junit.Assert.*
import org.junit.Test

class TodayCustomTest {
    @Test fun eachTimeHasItsSlot() {
        assertEquals(Slot.EARLY, TodayCustom.slot(TodayLayout.page(9, false), 9))
        assertEquals(Slot.LATE_MORNING, TodayCustom.slot(TodayLayout.page(9, true), 9))
        assertEquals(Slot.AFTERNOON, TodayCustom.slot(TodayLayout.page(13, false), 13))
        assertEquals(Slot.EVENING, TodayCustom.slot(TodayLayout.page(0, false), 0))
    }

    @Test fun savedOrderIsKeptAndNewCardsGoToTheEnd() {
        val rows = TodayCustom.read(Slot.EARLY, "HEART:OPEN,EXERCISE:HIDDEN,NOTHING:OPEN")
        assertEquals(listOf(Box.HEART, Box.EXERCISE), rows.take(2).map { it.box })
        assertEquals(TodayCustom.standard(Slot.EARLY).size, rows.size)
        assertEquals(rows, TodayCustom.read(Slot.EARLY, TodayCustom.write(rows)))
    }

    @Test fun hiddenCardsGoAndLatestStaysFirst() {
        val rows = TodayCustom.read(Slot.EVENING, "HEART:OPEN,BREATHING:OPEN,PROGRESS:HIDDEN")
        val shown = TodayCustom.apply(TodayLayout.of(TodayLayout.Page.EVENING, breathe = false), rows)
        assertEquals(Box.LATEST, shown.first().box)
        assertEquals(Box.HEART, shown[1].box)
        assertTrue(shown[1].open)
        assertTrue(shown.none { it.box == Box.PROGRESS || it.box == Box.BREATHING })
    }

    @Test fun aMovedCardTakesTheNewPlace() {
        assertEquals(listOf(2, 1, 3), TodayCustom.moved(listOf(1, 2, 3), 1, 0))
        assertEquals(listOf(1, 2, 3), TodayCustom.moved(listOf(1, 2, 3), 0, -1))
    }

    @Test fun theTrendStaysInsideTheReadings() {
        val line = Trend.line(listOf(0f to 30f, 1f to 50f, 2f to 20f, 3f to 45f, 90f to 35f, 100f to 40f))
        assertEquals(0f, line.first().first, 0.001f)
        assertEquals(100f, line.last().first, 0.001f)
        assertTrue(line.all { it.second in 20f..50f })
        assertEquals(2, Trend.line(listOf(0f to 1f, 1f to 2f)).size)
    }

    @Test fun vo2MaxClassesFollowPolarsTable() {
        assertEquals("Elite", FitnessBands.rate(50.0, 57, true)!!.name)
        assertEquals("Good", FitnessBands.rate(35.0, 57, true)!!.name)
        assertEquals("Moderate", FitnessBands.rate(34.0, 57, true)!!.name)
        assertEquals("40–43", FitnessBands.rate(41.0, 57, true)!!.range(5))
        assertEquals("Very low", FitnessBands.rate(15.0, 57, false)!!.name)
        assertNull(FitnessBands.rate(40.0, null, true))
        assertNull(FitnessBands.rate(40.0, 70, true))
    }
}