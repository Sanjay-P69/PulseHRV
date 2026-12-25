package com.pulsehrv.app.mobile.insights

import java.util.Calendar

/** The hours the night graph shows: from falling asleep to waking. */
object NightWindow {
    private const val HOUR = 3_600_000L

    fun of(sleepStart: Long, sleepEnd: Long): Pair<Long, Long> = sleepStart to sleepEnd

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
