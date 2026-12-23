package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.insights.DayCards.Card.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DayCardsTest {
    private val hour = 3_600_000L

    @Test fun theOrderChangesAtThreeAndAtFive() {
        assertEquals(listOf(SLEEP, EXERCISE, PREVIOUS_HEART, HRV, BREATHING), DayCards.order(true, 9))
        assertEquals(listOf(SLEEP, EXERCISE, HRV, PREVIOUS_HEART, BREATHING), DayCards.order(true, 15))
        assertEquals(listOf(HRV, EXERCISE, BREATHING, SLEEP, PREVIOUS_HEART), DayCards.order(true, 17))
        assertEquals(DayCards.order(true, 9), DayCards.order(false, 22))
    }

    @Test fun theShortNoteKeepsSleepWorkoutPracticesAndTheLatestReading() {
        fun e(t: Long, k: DayStory.Kind) = DayStory.Event(t, k, "$t", "")
        val events = listOf(e(0, DayStory.Kind.SLEEP), e(1, DayStory.Kind.HRV), e(2, DayStory.Kind.HRV), e(3, DayStory.Kind.BREATHING),
            e(4, DayStory.Kind.EXERCISE), e(5, DayStory.Kind.BREATHING), e(6, DayStory.Kind.HRV), e(7, DayStory.Kind.HRV))
        assertEquals(listOf(0L, 3L, 4L, 5L, 7L), DayCards.top(events).map { it.time })
        assertEquals(events.take(3), DayCards.top(events.take(3)))
    }

    @Test fun aWeeksSleepIsTheAverageOfTheNightsMeasured() {
        fun night(day: Long, hours: Int) = HealthConnectRepository.Sleep(day - hour, day - hour + hours * hour, emptyMap())
        val week = 100 * 24 * hour
        val nights = listOf(night(week, 6), night(week + 24 * hour, 8))
        assertEquals(7 * 60L, SleepTrend.average(nights, week, week + 7 * 24 * hour))
        assertNull(SleepTrend.average(nights, week + 3 * 24 * hour, week + 7 * 24 * hour))
    }
}
