package com.pulsehrv.app.mobile.strap

import java.util.Calendar

/** When the night recording starts and gives up. Pure. */
object NightPlan {
    const val START_HOUR = 22
    const val END_HOUR = 10
    /** With no beat at all by this long after starting, the strap is not being worn. */
    const val WAIT_MS = 45 * 60_000L
    /** After beats, silence this long means it was taken off. */
    const val OFF_MS = 60 * 60_000L

    /** The next 10 pm after [now]. */
    fun nextStart(now: Long): Long = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, START_HOUR); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
    }.timeInMillis

    fun shouldHaveStarted(now: Long): Boolean = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY).let { it >= START_HOUR || it < 1 }

    fun over(started: Long, lastBeat: Long, now: Long): Boolean {
        val end = Calendar.getInstance().apply {
            timeInMillis = started
            if (get(Calendar.HOUR_OF_DAY) >= END_HOUR) add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, END_HOUR); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
        }.timeInMillis
        return now >= end || (lastBeat == 0L && now - started > WAIT_MS) || (lastBeat > 0L && now - lastBeat > OFF_MS)
    }
}
