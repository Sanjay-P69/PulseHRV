package com.pulsehrv.app

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * One inter-beat interval accepted at the sensor (ibiStatus == 0).
 * [seq] is the beat's position in the ORIGINAL sensor stream. Beats rejected at the source
 * (ibiStatus != 0) still consume a sequence number, so gaps in [seq] mark removed beats and
 * two IBIs are "originally consecutive" only if their seq values differ by exactly 1.
 */
data class RawIbi(val seq: Int, val ibiMs: Int)

data class FilteredIbiResult(
    val cleaned: List<RawIbi>,
    val cleanedIbis: List<Int>,
    /** (previous, current) IBI pairs that were adjacent in the original stream and both survived. */
    val consecutivePairs: List<Pair<Int, Int>>,
    /** Every beat the sensor reported, including those rejected at the source (ibiStatus != 0). */
    val totalBeatCount: Int,
    val validIbiCount: Int,
    val artifactRatio: Float,
    val meanIbiMs: Int,
    /** 60000 / meanIbiMs, so it is mathematically consistent with [meanIbiMs]. */
    val consistentHrAvg: Int,
    val isLowQuality: Boolean
)

/**
 * Three-stage IBI artifact filter, applied before RMSSD / SDNN / pNN50 / Baevsky SI / spectrum:
 *  1. HR-anchored gate: keep IBIs within +/-30% of 60000 / sensorHrAvg, bounds clamped to 350..1500 ms.
 *  2. Kubios/NeuroKit2 beat classification ([EctopicBeatDetector], Lipponen & Tarvainen 2019):
 *     removes early/late, missed and extra beats using thresholds from the person's own data.
 *  3. 7-beat rolling (centred) median filter: keep IBIs within the chosen tolerance of the local
 *     median (20/25/30 %, default 25 %), a safety net for anything stage 2 lets through.
 * Original sequence numbers are preserved so successive differences never bridge a removed beat.
 */
object IbiArtifactFilter {

    const val MIN_IBI_MS = 350.0
    const val MAX_IBI_MS = 1500.0
    const val GATE_TOLERANCE = 0.30
    const val MEDIAN_WINDOW = 7
    const val DEFAULT_MEDIAN_TOLERANCE = 0.25

    /** Beat filter tolerance vs the local median (user setting: 0.20 / 0.25 / 0.30). */
    @Volatile var medianTolerance = DEFAULT_MEDIAN_TOLERANCE

    /** Cap on successive differences in RMSSD, in ms (user setting: 150 / 250 / Off = MAX_VALUE). */
    @Volatile var rmssdClipMs = Double.MAX_VALUE
    const val MIN_VALID_IBI_COUNT = 100
    const val MAX_ARTIFACT_RATIO = 0.25f

    fun filter(raw: List<RawIbi>, totalBeatCount: Int, sensorHrAvg: Int, tolerance: Double = medianTolerance): FilteredIbiResult {
        val total = max(totalBeatCount, raw.size)

        // Stage 1: HR-anchored gate
        val (low, high) = if (sensorHrAvg > 0) {
            val anchor = 60000.0 / sensorHrAvg
            (anchor * (1.0 - GATE_TOLERANCE)).coerceIn(MIN_IBI_MS, MAX_IBI_MS) to
                (anchor * (1.0 + GATE_TOLERANCE)).coerceIn(MIN_IBI_MS, MAX_IBI_MS)
        } else {
            MIN_IBI_MS to MAX_IBI_MS
        }
        val stage1 = raw.filter { it.ibiMs >= low && it.ibiMs <= high }

        // Stage 2: Lipponen & Tarvainen beat classification
        val flagged = EctopicBeatDetector.flag(stage1.map { it.ibiMs })
        val stage1b = stage1.filterIndexed { i, _ -> i !in flagged }

        // Stage 3: 7-beat rolling median (window truncated at the edges)
        val half = MEDIAN_WINDOW / 2
        val stage2 = ArrayList<RawIbi>(stage1b.size)
        for (i in stage1b.indices) {
            val from = max(0, i - half)
            val to = min(stage1b.lastIndex, i + half)
            val median = medianOf(stage1b.subList(from, to + 1).map { it.ibiMs })
            if (median > 0.0 && abs(stage1b[i].ibiMs - median) / median <= tolerance) {
                stage2.add(stage1b[i])
            }
        }

        val cleanedIbis = stage2.map { it.ibiMs }

        // Only pairs that were adjacent in the original stream (never bridge a removed beat)
        val pairs = ArrayList<Pair<Int, Int>>()
        for (i in 1 until stage2.size) {
            if (stage2[i].seq == stage2[i - 1].seq + 1) {
                pairs.add(stage2[i - 1].ibiMs to stage2[i].ibiMs)
            }
        }

        val valid = cleanedIbis.size
        val ratio = if (total > 0) (total - valid).toFloat() / total else 1f
        val meanIbi = if (valid > 0) cleanedIbis.average().roundToInt() else 0
        val consistentHr = if (meanIbi > 0) (60000.0 / meanIbi).roundToInt() else sensorHrAvg

        return FilteredIbiResult(
            cleaned = stage2,
            cleanedIbis = cleanedIbis,
            consecutivePairs = pairs,
            totalBeatCount = total,
            validIbiCount = valid,
            artifactRatio = ratio,
            meanIbiMs = meanIbi,
            consistentHrAvg = consistentHr,
            isLowQuality = valid < MIN_VALID_IBI_COUNT || ratio > MAX_ARTIFACT_RATIO
        )
    }

    private fun medianOf(values: List<Int>): Double {
        if (values.isEmpty()) return 0.0
        val s = values.sorted()
        val mid = s.size / 2
        return if (s.size % 2 == 1) s[mid].toDouble() else (s[mid - 1] + s[mid]) / 2.0
    }

    /**
     * pNN50 (%) over originally consecutive valid pairs. Pairs whose difference is above the cap are
     * skipped entirely (numerator and denominator); with the cap Off this is the standard pNN50.
     * 0 when fewer than 4 pairs are eligible.
     */
    fun pnn50(pairs: List<Pair<Int, Int>>, clipMs: Double = Double.MAX_VALUE): Float {
        val eligible = pairs.filter { (a, b) -> abs(b - a) <= clipMs }
        if (eligible.size < 4) return 0f
        return eligible.count { (a, b) -> abs(b - a) > 50 } * 100f / eligible.size
    }

    /** RMSSD over originally consecutive valid pairs only. */
    fun rmssd(pairs: List<Pair<Int, Int>>, clipMs: Double = Double.MAX_VALUE): Float {
        if (pairs.isEmpty()) return 0f
        var sum = 0.0
        for ((a, b) in pairs) {
            val d = (b - a).toDouble().coerceIn(-clipMs, clipMs)
            sum += d * d
        }
        return sqrt(sum / pairs.size).toFloat()
    }
}
