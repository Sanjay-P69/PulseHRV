package com.pulsehrv.app.mobile.strap

import java.util.Calendar

/** When the night recording starts and gives up. Pure. */
object NightPlan {
    const val START_HOUR = 22
    const val END_HOUR = 10
    /** With no beat at all by this long after starting (2 am), the strap is not being worn. */
    const val WAIT_MS = 4 * 3_600_000L
    /** From this hour a long silence means it was taken off; before it, the strap is waited for. */
    const val WAKE_HOUR = 5
    /** After beats, silence this long in the morning means it was taken off. */
    const val OFF_MS = 60 * 60_000L

    /** The next 10 pm after [now]. */
    fun nextStart(now: Long): Long = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, START_HOUR); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
    }.timeInMillis

    fun shouldHaveStarted(now: Long): Boolean = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY).let { it >= START_HOUR || it < 1 }

    const val WARN_MS = 10 * 60_000L
    /** Ten minutes in and not one beat: worth waking the owner's attention. */
    fun silentStart(started: Long, lastBeat: Long, now: Long): Boolean = lastBeat == 0L && now - started >= WARN_MS

    fun over(started: Long, lastBeat: Long, now: Long): Boolean {
        val end = Calendar.getInstance().apply {
            timeInMillis = started
            if (get(Calendar.HOUR_OF_DAY) >= END_HOUR) add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, END_HOUR); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
        }.timeInMillis
        val morning = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY) in WAKE_HOUR until END_HOUR
        return now >= end || (lastBeat == 0L && now - started > WAIT_MS) || (lastBeat > 0L && now - lastBeat > OFF_MS && (morning || !nightHours(started)))
    }

    /** Whether a recording Android closed should be taken up again. */
    fun nightHours(now: Long): Boolean = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY).let { it >= START_HOUR || it < END_HOUR }
}

/** A link that has gone quiet is made afresh: waiting on a stuck one loses the data. Pure. */
object StrapWatch {
    const val STALL_MS = 30_000L
    /** With no strap in range the tries spread out, up to 5 minutes apart, to spare the battery. */
    fun stale(now: Long, heard: Long, tried: Long, fails: Int = 0): Boolean = now - maxOf(heard, tried) > STALL_MS * (if (fails < 4) 1 else if (fails < 8) 4 else 10)
    /** Polar's toolkit listens all the time; it is only started afresh after a silent minute, never less often. */
    const val POLAR_STALL_MS = 60_000L
    fun polarStale(now: Long, heard: Long, tried: Long): Boolean = now - maxOf(heard, tried) > POLAR_STALL_MS
    /** Sends heart rate but no beat intervals for this long: HRV cannot be worked out from it. */
    const val HEART_ONLY_MS = 30_000L
    fun heartOnly(now: Long, firstBpm: Long, lastRr: Long): Boolean = firstBpm > 0L && lastRr == 0L && now - firstBpm >= HEART_ONLY_MS
}
