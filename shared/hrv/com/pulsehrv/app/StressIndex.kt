package com.pulsehrv.app

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class BaevskyResult(
    val si: Float = 100f,
    val modaMs: Int = 750,
    val amo50Pct: Float = 40f,
    val mxdmnSec: Float = 0.20f
)

/**
 * Baevsky Stress Index SI = AMo50 / (2 · Mo · MxDMn) (Baevsky 2002; Kubios shows √SI) and the app's
 * Stress % scale.
 *
 * MxDMn (the spread of beat lengths) is taken between the 2.5th and 97.5th percentile instead of the
 * shortest and longest beat: with min–max, one stray beat that got past the filter halved SI
 * (161 → 85 in tests); now it moves ~3 %. Python twin: tools/hrv-reference/beat_filter_v2.py.
 */
object StressIndex {

    /** Robust SI is on average 1.16× the min–max SI (synthetic set); the Stress % map divides by it
     *  so a typical reading keeps its Stress % and history stays comparable. */
    private const val RE_ANCHOR = 1.16f

    fun baevsky(ibis: List<Int>): BaevskyResult {
        if (ibis.size < 10) return BaevskyResult()
        val sorted = DoubleArray(ibis.size) { ibis[it].toDouble() }.also { it.sort() }
        val spreadMs = EctopicBeatDetector.quantile(sorted, 0.975) - EctopicBeatDetector.quantile(sorted, 0.025)
        val mxdmnSec = max(0.08f, (spreadMs / 1000.0).toFloat())

        // Mode (Mo): centre of the fullest 50 ms bin; ties go to the shorter bin
        val bins = HashMap<Int, Int>()
        for (ibi in ibis) {
            val key = (ibi / 50) * 50 + 25
            bins[key] = (bins[key] ?: 0) + 1
        }
        val modaMs = bins.entries.maxWith(compareBy<Map.Entry<Int, Int>> { it.value }.thenByDescending { it.key }).key
        val modaSec = max(0.40f, modaMs / 1000f)

        // AMo50: % of beats within Mode ± 25 ms
        val amo50Pct = max(10f, ibis.count { abs(it - modaMs) <= 25 }.toFloat() / ibis.size * 100f)
        val si = amo50Pct / (2f * modaSec * mxdmnSec)
        return BaevskyResult(
            si = (si * 10).toInt() / 10f,
            modaMs = modaMs,
            amo50Pct = (amo50Pct * 10).toInt() / 10f,
            mxdmnSec = (mxdmnSec * 100).toInt() / 100f
        )
    }

    /** App Stress % (10–95) from SI. Same breakpoints as before, on the re-anchored SI:
     *  SI < 50 -> 15-30 %, 50-150 -> 30-55 %, 150-350 -> 55-72 %, > 350 -> 72-95 %. */
    fun percent(si: Float): Int {
        val s = si / RE_ANCHOR
        val raw = when {
            s <= 50f -> 15f + (s / 50f) * 15f
            s <= 150f -> 30f + ((s - 50f) / 100f) * 25f
            s <= 350f -> 55f + ((s - 150f) / 200f) * 17f
            else -> 72f + min(23f, ((s - 350f) / 300f) * 23f)
        }
        return raw.toInt().coerceIn(10, 95)
    }
}
