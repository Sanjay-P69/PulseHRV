package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.MeasurementSession

/** Why the big reading on Today is not a newer one, so an old time never looks like a fault. */
object NewerReading {
    private const val OLD_MS = 2 * 3_600_000L

    /**
     * [main] is the reading on the card; [skips] are times and reasons of readings the watch did not take.
     * Null when the card's reading is the newest thing there is and still fresh.
     */
    fun note(main: MeasurementSession, all: List<MeasurementSession>, skips: List<Pair<Long, String>>,
             now: Long, dayStart: Long, time: (Long) -> String): String? {
        val since = maxOf(main.timestamp, dayStart)
        val unused = all.filter { it.timestamp > since && (it.isExercise || it.isLowQuality || it.rmssdStandard <= 0f) }
        // A skip is not a reading: the watch never took one.
        val skip = skips.filter { it.first > since }.maxByOrNull { it.first }
        val last = unused.maxByOrNull { it.timestamp }
        if (last != null && last.timestamp >= (skip?.first ?: 0L)) {
            val n = unused.count { it.isExercise == last.isExercise }
            val what = if (n == 1) "1 later reading" else "$n later readings"
            return what + (if (last.isExercise) " during exercise" else " had a weak signal") + ", not used"
        }
        if (skip != null) return "no reading at ${time(skip.first)}: ${skip.second.lowercase()}"
        return if (main.timestamp >= dayStart && now - main.timestamp > OLD_MS) "nothing newer from the watch" else null
    }
}
