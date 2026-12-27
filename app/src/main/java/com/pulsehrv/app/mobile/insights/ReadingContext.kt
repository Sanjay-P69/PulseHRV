package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MeasurementSession

/** What a reading came after: exercise within two hours, or waking. It says when, never why. Pure. */
object ReadingContext {
    const val AFTER_EXERCISE_MS = 2 * 3_600_000L
    private const val AFTER_WAKING_MS = 3_600_000L

    data class Note(val short: String, val full: String)

    /** [workouts] as start to end. [all] is used to tell whether this is the first reading after waking. */
    fun of(s: MeasurementSession, all: List<MeasurementSession>, workouts: List<Pair<Long, Long>>, sleep: List<HealthConnectRepository.Sleep>, score: Int? = null): Note? {
        val from = s.timestamp - s.durationSeconds * 1000L
        workouts.filter { (_, end) -> s.timestamp > end && from - end < AFTER_EXERCISE_MS }.maxByOrNull { it.second }?.let { (start, end) ->
            val ago = ((from - end) / 60_000).coerceAtLeast(0)
            return Note("${ago} min after exercise", "$ago min after a ${(end - start) / 60_000}-min workout. Lower HRV is expected now.")
        }
        // A real night, not a nap.
        val night = sleep.filter { it.end - it.start >= 3 * 3_600_000L && from >= it.end && from - it.end < AFTER_WAKING_MS }.maxByOrNull { it.end } ?: return null
        if (all.any { it.id != s.id && !it.isExercise && !it.isLowQuality && it.timestamp - it.durationSeconds * 1000L >= night.end && it.timestamp < s.timestamp }) return null
        val min = SleepTrend.asleepMinutes(night)
        val slept = "${min / 60} h ${"%02d".format(min % 60)} m sleep"
        val woke = when (night.awakenings) { 0 -> null; 1 -> "woke once"; else -> "woke ${night.awakenings} times" }
        return Note("After $slept", "After " + listOfNotNull(slept, score?.let { "score $it" }, woke).joinToString(", ") + ".")
    }
}
