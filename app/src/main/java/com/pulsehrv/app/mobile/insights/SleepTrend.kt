package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.HealthConnectRepository

/** Which sleep belongs to a day, and the average over a week or month. Pure. */
object SleepTrend {
    private const val HOUR = 3_600_000L

    /** The longest sleep that ended between 6 pm the evening before and 2 pm of [day] (its midnight). */
    fun nightFor(sleep: List<HealthConnectRepository.Sleep>, day: Long): HealthConnectRepository.Sleep? =
        sleep.filter { it.end in (day - 6 * HOUR)..(day + 14 * HOUR) }.maxByOrNull { it.durationMin }

    fun asleepMinutes(s: HealthConnectRepository.Sleep): Long = (s.durationMin - (s.stages["Awake"] ?: 0L)).coerceAtLeast(0L)

    /** The days starting in [from] until [to]. */
    fun days(from: Long, to: Long): List<Long> = generateSequence(from) { it + 24 * HOUR }.takeWhile { it < to }.toList()

    /** Average minutes asleep over the nights that were measured; null when none was. */
    fun average(sleep: List<HealthConnectRepository.Sleep>, from: Long, to: Long): Long? =
        days(from, to).mapNotNull { nightFor(sleep, it)?.let(::asleepMinutes) }.takeIf { it.isNotEmpty() }?.average()?.toLong()
}
