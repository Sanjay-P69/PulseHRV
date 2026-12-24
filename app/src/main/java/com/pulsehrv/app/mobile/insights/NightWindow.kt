package com.pulsehrv.app.mobile.insights

import java.util.Calendar

/** The hours the night graph on Today shows: 10 PM to 6 AM, stretched when you slept earlier or later. */
object NightWindow {
    private const val HOUR = 3_600_000L

    fun of(sleepStart: Long, sleepEnd: Long): Pair<Long, Long> {
        val midnight = Calendar.getInstance().apply {
            timeInMillis = sleepEnd
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return minOf(sleepStart, midnight - 2 * HOUR) to maxOf(sleepEnd, midnight + 6 * HOUR)
    }

    /** Axis marks on whole clock hours, every second one, inside the window. */
    fun ticks(from: Long, to: Long): List<Long> {
        val next = Calendar.getInstance().apply {
            timeInMillis = from
            set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis < from) add(Calendar.HOUR_OF_DAY, 1)
            if (get(Calendar.HOUR_OF_DAY) % 2 != 0) add(Calendar.HOUR_OF_DAY, 1)
        }.timeInMillis
        return generateSequence(next) { it + 2 * HOUR }.takeWhile { it <= to }.toList()
    }
}
