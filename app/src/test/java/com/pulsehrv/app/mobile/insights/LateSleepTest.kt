package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.HealthConnectRepository.Sleep
import com.pulsehrv.app.mobile.HealthConnectRepository.Stage
import org.junit.Assert.*
import org.junit.Test

class LateSleepTest {
    private val min = 60_000L
    private val day = Days.startOf(1_798_200_000_000L)
    /** A night ending on [d], begun [after] minutes past midnight. */
    private fun night(d: Long, after: Int, stages: List<Stage>? = null) = Sleep(d + after * min, d + 7 * 60 * min, emptyMap(), timeline = stages)
    private fun week(vararg after: Int) = after.mapIndexed { i, a -> night(Days.plus(day, -(i + 1)), a) }

    @Test fun lateIsMoreThan45MinutesAfterTheUsual() {
        val usual = week(-10, 0, 10, 5, -5)
        assertEquals(false, LateSleep.of(usual + night(day, 45), day))
        assertEquals(true, LateSleep.of(usual + night(day, 46), day))
        assertEquals(false, LateSleep.of(usual + night(day, -90), day))
    }

    @Test fun lyingAwakeFirstIsNotSleep() {
        val awakeFirst = listOf(Stage(day - 30 * min, day + 60 * min, "Awake"), Stage(day + 60 * min, day + 420 * min, "Light"))
        assertEquals(true, LateSleep.of(week(0, 0, 0, 0, 0) + night(day, -30, awakeFirst), day))
    }

    @Test fun saysNothingWithoutTheNightOrEnoughNights() {
        assertNull(LateSleep.of(week(0, 0, 0, 0, 0), day))
        assertNull(LateSleep.of(week(0, 0, 0, 0) + night(day, 120), day))
    }
}
