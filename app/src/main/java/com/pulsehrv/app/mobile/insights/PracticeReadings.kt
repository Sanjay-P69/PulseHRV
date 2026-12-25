package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.pranayama.PracticeEffects
import com.pulsehrv.app.mobile.pranayama.PranayamaCatalog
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

    private const val RECENT_MS = 14 * 86_400_000L

    private const val NOT_COUNTED = " Readings taken during it are not counted in your day's HRV."

    /**
     * Under today's breathing, from the user's own readings of the last 2 weeks. "Raised" needs three clear
     * readings taken before and after the same practice; with fewer, only what was seen while doing it is said.
     */
    fun recentNote(history: List<PracticeRecord>, readings: List<MeasurementSession>, now: Long): String {
        val recent = history.filter { now - it.timestamp in 0..RECENT_MS && it.practiceId != PranayamaCatalog.PACE_TEST && it.name != null }
        fun gains(least: Int, change: (PracticeRecord) -> Int?) = recent.mapNotNull { r -> change(r)?.let { r.name!! to it } }
            .groupBy({ it.first }, { it.second }).filterValues { it.size >= least }.mapValues { it.value.average().roundToInt() }
        val after = gains(PracticeEffects.MIN_PAIRS) { r ->
            // A reading that ran alongside the practice is not an "after" reading.
            PracticeEffects.pairFor(r, readings.filterNot { isDuring(it, listOf(r)) })?.rmssdChange?.roundToInt()
        }
        after.filterValues { it > 0 }.maxByOrNull { it.value }?.let {
            return "In the last 2 weeks, controlled breathing such as ${it.key} raised your HRV by about ${it.value} ms afterwards.$NOT_COUNTED"
        }
        val during = gains(1) { r ->
            val before = PracticeEffects.readingBefore(r, readings)?.rmssdStandard ?: return@gains null
            hrvDuring(r, readings)?.let { it - before.roundToInt() }
        }.filterKeys { it !in after }.filterValues { it > 0 }.maxByOrNull { it.value }
        return if (during == null) "Controlled breathing can raise HRV.$NOT_COUNTED"
        else "In the last 2 weeks your HRV read about ${during.value} ms higher while you did ${during.key} than before it.$NOT_COUNTED"
    }
}
