package com.pulsehrv.app

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Finds ectopic (early/late), missed and extra beats in an RR series, following
 * Lipponen & Tarvainen (2019), "A robust algorithm for heart rate variability time series artefact
 * correction using novel beat classification", J Med Eng Technol 43(3):173-181 — the method Kubios
 * uses — as implemented in NeuroKit2 (neurokit2/signal/signal_fixpeaks.py `_find_artifacts`,
 * MIT licence, (c) NeuroKit2 developers).
 *
 * Unlike a fixed "% from the median" rule, its thresholds come from the person's own recent
 * beat-to-beat changes (quartiles over 91 beats), so it catches beats only 10–20 % early that a
 * 25 % median filter keeps (those made RMSSD read 24–88 % high), yet leaves large natural
 * variation (slow deep breathing) alone. Python twin: tools/hrv-reference/beat_filter_v2.py.
 */
object EctopicBeatDetector {

    private const val C1 = 0.13
    private const val C2 = 0.17
    private const val ALPHA = 5.2
    private const val THRESHOLD_HALF_WINDOW = 45 // 91 beats
    private const val MEDIAN_HALF_WINDOW = 5     // 11 beats
    private const val MIN_BEATS = 20
    private const val MIN_THRESHOLD_S = 0.005

    /**
     * Indices (into [rrMs]) of beats classified as artefacts. Like NeuroKit2 (which works on peaks,
     * with the first interval set to the mean), the series is run with the mean interval in front,
     * so the first real interval can be flagged too. The last two intervals can't be classified (the
     * method looks two beats ahead); the median stage of [IbiArtifactFilter] covers them.
     */
    fun flag(rrMs: List<Int>): Set<Int> {
        // Thresholds are quartiles of the person's own beat changes: meaningless on a handful of beats
        if (rrMs.size < MIN_BEATS) return emptySet()
        val mean = rrMs.average()
        return classify(DoubleArray(rrMs.size + 1) { if (it == 0) mean / 1000.0 else rrMs[it - 1] / 1000.0 })
            .mapNotNull { if (it >= 1) it - 1 else null }.toSet()
    }

    private fun classify(rr: DoubleArray): Set<Int> {
        val n = rr.size

        val drrs = DoubleArray(n)
        for (i in 1 until n) drrs[i] = rr[i] - rr[i - 1]
        drrs[0] = (1 until n).sumOf { drrs[it] } / (n - 1)
        normalise(drrs)

        fun p(j: Int): Double = when { // numpy "reflect" padding
            j < 0 -> drrs[-j]
            j >= n -> drrs[2 * (n - 1) - j]
            else -> drrs[j]
        }
        val s12 = DoubleArray(n)
        val s22 = DoubleArray(n)
        for (d in 0 until n) {
            if (drrs[d] > 0) s12[d] = max(p(d - 1), p(d + 1))
            else if (drrs[d] < 0) s12[d] = min(p(d - 1), p(d + 1))
            s22[d] = if (drrs[d] >= 0) min(p(d + 1), p(d + 2)) else max(p(d + 1), p(d + 2))
        }

        val mrrs = DoubleArray(n) { i ->
            val w = rr.copyOfRange(max(0, i - MEDIAN_HALF_WINDOW), min(n, i + MEDIAN_HALF_WINDOW + 1))
            val m = rr[i] - median(w)
            if (m < 0) m * 2 else m
        }
        normalise(mrrs)

        val bad = HashSet<Int>()
        var i = 0
        while (i < n - 2) {
            val d = drrs[i]
            if (abs(d) <= 1) { i++; continue }
            val ectopic = (d > 1 && s12[i] < -C1 * d - C2) || (d < -1 && s12[i] > -C1 * d + C2)
            if (ectopic) { bad.add(i); i++; continue }
            if (!(abs(d) > 1 || abs(mrrs[i]) > 3)) { i++; continue }
            val candidates = if (abs(drrs[i + 1]) < abs(drrs[i + 2])) listOf(i, i + 1) else listOf(i)
            for (j in candidates) {
                val longShort = (drrs[j] > 1 && s22[j] < -1) || abs(mrrs[j]) > 3 || (drrs[j] < -1 && s22[j] > 1)
                if (longShort) bad.add(j)
            }
            i++
        }
        return bad
    }

    /**
     * Divides each value by its local threshold ALPHA·(Q3−Q1)/2 of |values| (NeuroKit2).
     * Deviation: NeuroKit2 turns a zero threshold into NaN and so flags nothing. When the quartile
     * spread is degenerate (threshold under 5 ms, which real recordings never reach), we use
     * max(5 ms, 2 × median |value|) instead: a near-perfectly regular rhythm with a few extra beats
     * is still caught, while a steady alternation (every change the same size) is left alone.
     */
    private fun normalise(v: DoubleArray) {
        val n = v.size
        val absV = DoubleArray(n) { abs(v[it]) }
        val th = DoubleArray(n) { i ->
            val w = absV.copyOfRange(max(0, i - THRESHOLD_HALF_WINDOW), min(n, i + THRESHOLD_HALF_WINDOW + 1))
            w.sort()
            val t = ALPHA * (quantile(w, 0.75) - quantile(w, 0.25)) / 2
            if (t >= MIN_THRESHOLD_S) t else max(MIN_THRESHOLD_S, 2 * quantile(w, 0.5))
        }
        for (i in 0 until n) v[i] = v[i] / th[i]
    }

    /** Linear-interpolation quantile of a sorted array (numpy/pandas default). */
    internal fun quantile(sorted: DoubleArray, q: Double): Double {
        val pos = (sorted.size - 1) * q
        val lo = floor(pos).toInt()
        val hi = min(lo + 1, sorted.size - 1)
        return sorted[lo] + (sorted[hi] - sorted[lo]) * (pos - lo)
    }

    private fun median(w: DoubleArray): Double {
        w.sort()
        val m = w.size / 2
        return if (w.size % 2 == 1) w[m] else (w[m - 1] + w[m]) / 2
    }
}
