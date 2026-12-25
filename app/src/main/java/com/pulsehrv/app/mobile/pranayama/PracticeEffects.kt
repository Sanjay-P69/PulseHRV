package com.pulsehrv.app.mobile.pranayama

import com.pulsehrv.app.mobile.MeasurementSession

/**
 * "What works for you": pairs each breathing session with the user's own readings just before and
 * just after it, and averages the change per practice. Only real readings; no invented numbers.
 */
object PracticeEffects {
    const val BEFORE_WINDOW_MS = 60 * 60 * 1000L
    const val AFTER_WINDOW_MS = 30 * 60 * 1000L
    const val MIN_PAIRS = 3

    data class Pair(val record: PracticeRecord, val before: MeasurementSession, val after: MeasurementSession) {
        val rmssdChange: Float get() = after.rmssdStandard - before.rmssdStandard
    }

    data class Effect(val practiceId: String, val pairs: Int, val avgRmssdChangeMs: Float, val avgStressChange: Float)

    private fun clean(s: MeasurementSession) = !s.isLowQuality && !s.isExercise && s.rmssdStandard > 0f

    /** The clear reading nearest before the practice, at most an hour earlier. */
    fun readingBefore(r: PracticeRecord, readings: List<MeasurementSession>): MeasurementSession? =
        readings.filter { clean(it) && it.timestamp in (r.timestamp - BEFORE_WINDOW_MS)..r.timestamp }.maxByOrNull { it.timestamp }

    /** A reading that began during the practice can finish this long after it. */
    private const val READING_TAIL_MS = 4 * 60 * 1000L

    /** HRV was already taken with this practice, so there is nothing to ask for: measured while breathing, or a reading alongside. */
    fun hrvTaken(r: PracticeRecord, measuredDuring: Boolean, readings: List<MeasurementSession>): Boolean =
        measuredDuring || r.hrvLine != null || readings.any { it.timestamp in r.timestamp..(r.endTs + READING_TAIL_MS) }

    fun pairFor(r: PracticeRecord, readings: List<MeasurementSession>): Pair? {
        val ok = readings.filter(::clean)
        val before = readingBefore(r, ok) ?: return null
        val after = ok.filter { it.timestamp in r.endTs..(r.endTs + AFTER_WINDOW_MS) }.minByOrNull { it.timestamp } ?: return null
        return Pair(r, before, after)
    }

    fun effects(history: List<PracticeRecord>, readings: List<MeasurementSession>): List<Effect> =
        history.filterNot { it.practiceId == PranayamaCatalog.PACE_TEST }.mapNotNull { pairFor(it, readings) }
            .groupBy { it.record.practiceId }
            .filter { it.value.size >= MIN_PAIRS }
            .map { (id, ps) ->
                Effect(id, ps.size, ps.map { it.rmssdChange }.average().toFloat(),
                    ps.map { (it.after.stressBaevsky - it.before.stressBaevsky).toFloat() }.average().toFloat())
            }
            .sortedByDescending { it.avgRmssdChangeMs }

    /** Days (yyyy-mm-dd, local) with any practice, for the calendar dots, and the current streak in days. */
    fun streak(days: Set<java.time.LocalDate>, today: java.time.LocalDate): Int {
        var d = if (today in days) today else today.minusDays(1)
        var n = 0
        while (d in days) { n++; d = d.minusDays(1) }
        return n
    }
}
