package com.pulsehrv.app.mobile.insights

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * HRV at one time of day (owner, 28 Dec 2026): readings from two hours before to two hours after it, averaged per day
 * first so a day with many readings does not outweigh the others. Pure.
 */
class HourAverages(readings: List<Pair<Long, Float>>, private val zone: ZoneId = ZoneId.systemDefault(),
    /** Minutes either side of the time asked about; [ALL_DAY] takes the whole day. */ private val window: Int = 120) {
    /** [today] is the day of the time asked about; [d3], [d7] and [d30] are the days before it. */
    data class At(val today: Int?, val d3: Int?, val d7: Int?, val d30: Int?) {
        fun words(): String? = listOfNotNull(d3?.let { "3-day $it" }, d7?.let { "7-day $it" }, d30?.let { "30-day $it" })
            .takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    private class R(val day: LocalDate, val minute: Int, val value: Float)

    private val all = readings.map { (t, v) -> Instant.ofEpochMilli(t).atZone(zone).let { R(it.toLocalDate(), it.hour * 60 + it.minute, v) } }

    /** The same figures unrounded, for graphs of small numbers. */
    data class Exact(val today: Float?, val d3: Float?, val d7: Float?, val d30: Float?)

    fun at(time: Long): At = exact(time).let { At(it.today?.roundToInt(), it.d3?.roundToInt(), it.d7?.roundToInt(), it.d30?.roundToInt()) }

    fun exact(time: Long): Exact {
        val z = Instant.ofEpochMilli(time).atZone(zone)
        val day = z.toLocalDate()
        val minute = z.hour * 60 + z.minute
        val days = all.filter { abs(it.minute - minute).let { d -> minOf(d, 1440 - d) } <= window }
            .groupBy { it.day }.mapValues { (_, list) -> list.map { it.value }.average() }
        fun before(n: Long, least: Int): Float? = days.filterKeys { it < day && it >= day.minusDays(n) }.values
            .takeIf { it.size >= least }?.average()?.toFloat()
        return Exact(days[day]?.toFloat(), before(3, 2), before(7, 4), before(30, 15))
    }

    companion object { const val ALL_DAY = 720 }
}
