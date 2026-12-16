package com.pulsehrv.app.mobile.insights

import kotlin.math.sqrt

/**
 * Geometric HRV from one reading's beats: the RR histogram (Mode, AMo) and the Poincaré plot (SD1, SD2).
 * Pure Kotlin, unit-tested. Definitions (Task Force 1996; Brennan et al. 2001):
 *  - Histogram bins are 50 ms wide, the bin width behind AMo50 and the Baevsky stress index,
 *    so the Mode / AMo shown here match the numbers already in the reading.
 *  - Poincaré pairs (RR_n, RR_n+1) use only consecutive kept beats (a removed beat breaks the pair, as for RMSSD).
 *  - SD1 = sqrt(½·var(RR_n+1 − RR_n)), SD2 = sqrt(2·SDNN² − SD1²) computed from the same pairs.
 */
object HrvGeometry {

    const val BIN_MS = 50

    data class Bin(val fromMs: Int, val toMs: Int, val count: Int) { val centre get() = (fromMs + toMs) / 2 }
    data class Histogram(val bins: List<Bin>, val total: Int, val modeIndex: Int) {
        val modeMs: Int get() = bins.getOrNull(modeIndex)?.centre ?: 0
        val amoPct: Float get() = if (total == 0) 0f else (bins.getOrNull(modeIndex)?.count ?: 0) * 100f / total
    }

    /** [kept] = the kept beat intervals in ms. Bins start on a multiple of [BIN_MS]. */
    fun histogram(kept: List<Int>): Histogram {
        if (kept.isEmpty()) return Histogram(emptyList(), 0, -1)
        val start = kept.min() / BIN_MS * BIN_MS
        val end = kept.max() / BIN_MS * BIN_MS + BIN_MS
        val bins = (start until end step BIN_MS).map { f -> Bin(f, f + BIN_MS, kept.count { it in f until f + BIN_MS }) }
        val mode = bins.indices.maxBy { bins[it].count }
        return Histogram(bins, kept.size, mode)
    }

    data class Pair2(val rrN: Int, val rrN1: Int, val kept: Boolean)
    data class Poincare(val pairs: List<Pair2>, val sd1: Float, val sd2: Float, val centre: Float) {
        val ratio: Float get() = if (sd2 > 0f) sd1 / sd2 else 0f
    }

    /** [beats] = (sequence number, ms) in order; [kept] = sequence numbers the filter kept. */
    fun poincare(beats: List<Pair<Int, Int>>, kept: Set<Int>): Poincare {
        val pairs = beats.zipWithNext().filter { (a, b) -> b.first == a.first + 1 }
            .map { (a, b) -> Pair2(a.second, b.second, a.first in kept && b.first in kept) }
        val good = pairs.filter { it.kept }
        if (good.size < 3) return Poincare(pairs, 0f, 0f, 0f)
        val diffs = good.map { (it.rrN1 - it.rrN).toDouble() }
        val sums = good.map { (it.rrN1 + it.rrN).toDouble() }
        fun variance(v: List<Double>): Double { val m = v.average(); return v.sumOf { (it - m) * (it - m) } / (v.size - 1) }
        val sd1 = sqrt(variance(diffs) / 2)
        val sd2 = sqrt(variance(sums) / 2)
        val centre = good.flatMap { listOf(it.rrN, it.rrN1) }.average()
        return Poincare(pairs, sd1.toFloat(), sd2.toFloat(), centre.toFloat())
    }

    /** One plain paragraph about the shape, for "What this means". */
    fun histogramMeaning(h: Histogram): String = when {
        h.total == 0 -> "Not enough clean beats."
        h.amoPct >= 50f -> "Most beats sit in one narrow band (AMo ${h.amoPct.toInt()}%): a rigid, 'held' rhythm typical of stress or tiredness. A few minutes of slow breathing (about 6 breaths a minute) usually widens it."
        h.amoPct >= 35f -> "A moderately narrow spread (AMo ${h.amoPct.toInt()}%): normal for a busy day. Fine for routine work."
        else -> "Beats are spread widely (AMo ${h.amoPct.toInt()}%): a flexible, relaxed rhythm. A good state for focus or training."
    }

    fun poincareMeaning(p: Poincare): String = when {
        p.sd1 <= 0f -> "Not enough clean beat pairs."
        p.sd1 < 10f -> "A thin cloud (SD1 ${p.sd1.toInt()} ms): little beat-to-beat change, so the rest-and-repair side is quiet right now. Slow breathing or a lighter day helps."
        p.sd1 < 25f -> "A medium cloud (SD1 ${p.sd1.toInt()} ms): typical resting balance."
        else -> "A wide cloud (SD1 ${p.sd1.toInt()} ms): strong rest-and-repair activity. Ready for focus or training."
    }
}
