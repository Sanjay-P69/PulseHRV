package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import kotlin.math.roundToInt

/** Which readings were taken while breathing slowly, and the HRV to show for a practice. */
object PracticeReadings {
    private const val MINUTE = 60_000L
    /** Said in place of a verdict for a reading taken during a practice. */
    const val NO_VERDICT = "Taken while you were breathing slowly, which raises HRV, so it is not judged against your normal."

    /** A reading's time is when it ended. It counts as "during" when a good part of it ran alongside a practice. */
    fun isDuring(s: MeasurementSession, history: List<PracticeRecord>): Boolean {
        val length = s.durationSeconds * 1000L
        val start = s.timestamp - length
        val needed = minOf(MINUTE, length / 2).coerceAtLeast(1L)
        return !s.isExercise && history.any { minOf(s.timestamp, it.endTs) - maxOf(start, it.timestamp) >= needed }
    }

    /** RMSSD in ms taken with this practice: a clear reading alongside, else the middle of the live line; null if neither. */
    fun hrvDuring(r: PracticeRecord, readings: List<MeasurementSession>): Int? {
        val alongside = readings.lastOrNull { !it.isLowQuality && it.rmssdStandard > 0f && isDuring(it, listOf(r)) }
        if (alongside != null) return alongside.rmssdStandard.roundToInt()
        val live = r.hrvLine.orEmpty().mapNotNull { it.getOrNull(1) }.sorted()
        return live.getOrNull(live.size / 2)
    }
}
