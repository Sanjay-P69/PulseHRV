package com.pulsehrv.app.mobile.insights

import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Extra per-reading numbers in the style of Welltory, built only from published, standard maths.
 * Pure Kotlin (no Android) so it is unit-tested.
 *
 * - CV: coefficient of variation of beat intervals = SDNN / mean RR × 100 (Task Force 1996 family).
 * - HRV score 0–100: ln(RMSSD) scaled so ln(RMSSD)=6.5 (≈665 ms) is 100, the scale used by
 *   Elite HRV / Marco Altini (ln RMSSD is the field's standard way to make RMSSD readable).
 * - Rest vs alert balance: Kubios-style PNS/SNS idea (parasympathetic = long beats and high RMSSD,
 *   sympathetic = fast heart rate and high Baevsky stress index), but compared with the user's own
 *   normal instead of a population table, so it reads "more rest or more alert than your usual".
 */
object ReadingScores {

    /** Coefficient of variation of beat intervals, %; null if either input is missing. */
    fun cvPct(sdnnMs: Float, meanRrMs: Int): Float? =
        if (sdnnMs <= 0f || meanRrMs <= 0) null else sdnnMs / meanRrMs * 100f

    /** HRV score 0–100 from RMSSD (ms); null if RMSSD is missing. */
    fun hrvScore(rmssdMs: Float): Int? {
        if (rmssdMs <= 0f) return null
        return (ln(rmssdMs.toDouble().coerceAtLeast(1.0)) / 6.5 * 100).roundToInt().coerceIn(0, 100)
    }

    fun hrvScoreWord(score: Int): String = when {
        score >= 65 -> "Good"
        score >= 50 -> "Fair"
        else -> "Low"
    }

    /**
     * Share of the "rest" side, 10–90 %. 50 = same balance as your normal.
     * Rest side rises with longer beats and higher RMSSD; alert side with higher HR and stress index.
     * Returns null when there is no usable reference.
     */
    fun restSharePct(
        rmssd: Float, hr: Float, si: Float,
        normRmssd: Float, normHr: Float, normSi: Float
    ): Int? {
        if (rmssd <= 0f || hr <= 0f || normRmssd <= 0f || normHr <= 0f) return null
        fun rel(v: Float, ref: Float) = ((v - ref) / ref).coerceIn(-1f, 1f)
        // Mean RR is 60000/HR, so a lower HR counts once for rest (as long beats) and once against alert.
        val rest = (rel(rmssd, normRmssd) + rel(normHr, hr)) / 2f
        val alert = if (si > 0f && normSi > 0f) (rel(hr, normHr) + rel(si, normSi)) / 2f else rel(hr, normHr)
        return (50f + (rest - alert) * 50f).roundToInt().coerceIn(10, 90)
    }

    fun balanceSentence(restPct: Int): String = when {
        restPct >= 60 -> "More in rest-and-repair than your usual."
        restPct <= 40 -> "More in alert (fight-or-flight) mode than your usual."
        else -> "Close to your usual balance."
    }

    /**
     * How many of the main measures sit inside ±[tolerancePct] % of your normal.
     * Each pair is (value, normal); pairs with a missing value or normal are skipped.
     */
    fun inNormalCount(pairs: List<Pair<Float, Float>>, tolerancePct: Float = 20f): Pair<Int, Int> {
        val usable = pairs.filter { it.first > 0f && it.second > 0f }
        val ok = usable.count { kotlin.math.abs(it.first - it.second) / it.second * 100f <= tolerancePct }
        return ok to usable.size
    }
}
