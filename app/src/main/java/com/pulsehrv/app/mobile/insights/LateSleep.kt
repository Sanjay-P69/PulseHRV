package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.HealthConnectRepository.Sleep

/** Whether the user fell asleep later than usual, worked out from the sleep record. Pure. */
object LateSleep {
    /** This much later than the usual time counts as late (owner, 25 Dec). */
    const val LATE_MIN = 45
    private const val NIGHTS = 14
    private const val MIN_NIGHTS = 5

    /** When sleep itself began: lying awake first does not count. */
    fun fellAsleep(s: Sleep): Long = s.timeline.orEmpty().filter { it.name != "Awake" }.minOfOrNull { it.from } ?: s.start

    /** The night that ended on [day] against the middle of the 14 nights before it; null without that night or 5 earlier ones. */
    fun of(sleep: List<Sleep>, day: Long): Boolean? {
        val night = SleepTrend.nightFor(sleep, day) ?: return null
        val before = (1..NIGHTS).map { Days.plus(day, -it) }.mapNotNull { d -> SleepTrend.nightFor(sleep, d)?.let { NightInsight.eveningMinutes(fellAsleep(it), d) } }.sorted()
        if (before.size < MIN_NIGHTS) return null
        return NightInsight.eveningMinutes(fellAsleep(night), day) - before[before.size / 2] > LATE_MIN
    }

    /** The usual time asleep: the middle of up to 30 nights before [day]; null under 7. */
    fun usualAsleepMin(sleep: List<Sleep>, day: Long): Long? =
        (1..30).mapNotNull { SleepTrend.nightFor(sleep, Days.plus(day, -it)) }.map(SleepTrend::asleepMinutes).sorted().takeIf { it.size >= 7 }?.let { it[it.size / 2] }
}
