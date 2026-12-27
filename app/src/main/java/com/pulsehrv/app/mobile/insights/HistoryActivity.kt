package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.ReadingTrends
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

/** Minutes of breathing and of exercise for History's Week (a day each) and Month (a week each). Pure. */
object HistoryActivity {
    data class Point(val from: Long, val to: Long, val breathing: Int, val exercise: Int)

    private fun addDays(day: Long, n: Int) = Calendar.getInstance().apply { timeInMillis = day; add(Calendar.DAY_OF_YEAR, n) }.timeInMillis

    /** Health Connect workouts that Fitify's list does not already hold; walks are left out (as on the calendar). */
    fun others(fitify: List<FitifyWorkout>, hc: List<HealthConnectRepository.Workout>) =
        hc.filter { w -> !w.type.contains("walk", true) && fitify.none { abs(it.start - w.start) < 15 * 60_000L || (w.title == "Chest strap" && w.start < it.start + it.minutes * 60_000L && it.start < w.end) } }

    fun of(practices: List<PracticeRecord>, fitify: List<FitifyWorkout>, hc: List<HealthConnectRepository.Workout>, month: Boolean, now: Long): List<Point> {
        val size = if (month) 7 else 1
        val count = if (month) HistoryPeriod.WEEKS else 7
        val start = addDays(ReadingTrends.dayStart(now), 1 - size * count)
        val extra = others(fitify, hc)
        return (0 until count).map { i ->
            val from = addDays(start, i * size); val to = addDays(from, size)
            val breathing = practices.filter { it.completed && it.timestamp in from until to }.sumOf { it.durationSec }
            val exercise = fitify.filter { it.start in from until to }.sumOf { it.minutes } +
                extra.filter { it.start in from until to }.sumOf { it.durationMin.toInt() }
            Point(from, to, (breathing / 60.0).roundToInt(), exercise)
        }
    }
}
