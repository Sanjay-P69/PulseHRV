package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class HistoryActivityTest {
    private fun at(day: Int, hour: Int) = Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, day, hour, 0) }.timeInMillis
    private fun practice(t: Long, sec: Int) = PracticeRecord("p", 10, sec, 4.0, null, t, true)
    private fun workout(t: Long, minutes: Int) = FitifyWorkout(t, "w", minutes, 0, emptyList(), 0)

    @Test fun aWeekHasOnePointADayWithItsMinutes() {
        val points = HistoryActivity.of(listOf(practice(at(22, 7), 360), practice(at(22, 20), 300), practice(at(16, 7), 60)),
            listOf(workout(at(21, 9), 37)), emptyList(), month = false, now = at(22, 22))
        assertEquals(7, points.size)
        assertEquals(11, points.last().breathing)
        assertEquals(1, points.first().breathing)
        assertEquals(37, points[5].exercise)
    }

    @Test fun aMonthAddsUpByWeek() {
        val points = HistoryActivity.of(emptyList(), listOf(workout(at(22, 9), 20), workout(at(17, 9), 30), workout(at(10, 9), 15)), emptyList(), month = true, now = at(22, 22))
        assertEquals(listOf(0, 0, 15, 50), points.map { it.exercise })
    }

    @Test fun aWorkoutSeenTwiceIsCountedOnceAndWalksNotAtAll() {
        val hc = listOf(
            HealthConnectRepository.Workout(at(22, 9) + 60_000L, at(22, 9) + 31 * 60_000L, "Strength training", null, "samsung"),
            HealthConnectRepository.Workout(at(22, 12), at(22, 12) + 40 * 60_000L, "Walking", null, "samsung"),
            HealthConnectRepository.Workout(at(22, 18), at(22, 18) + 25 * 60_000L, "Cycling", null, "samsung")
        )
        val points = HistoryActivity.of(emptyList(), listOf(workout(at(22, 9), 30)), hc, month = false, now = at(22, 22))
        assertEquals(55, points.last().exercise)
    }
}
