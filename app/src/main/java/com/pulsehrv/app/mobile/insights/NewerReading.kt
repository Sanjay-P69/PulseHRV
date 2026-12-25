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
            .map { it.timestamp to "A newer one at ${time(it.timestamp)} is not used: " +
                (if (it.isExercise) "taken during exercise." else "weak signal.") }
        // A skip is not a reading: the watch never took one.
        val skipped = skips.filter { it.first > since }.map { it.first to "No reading at ${time(it.first)}: ${it.second.lowercase()}." }
        (unused + skipped).maxByOrNull { it.first }?.let { return it.second }
        return if (main.timestamp >= dayStart && now - main.timestamp > OLD_MS) "Nothing newer has reached the phone from the watch." else null
    }
}
