package com.pulsehrv.app.mobile

import android.content.Context
import com.pulsehrv.app.BreathingRateEstimator
import com.pulsehrv.app.FilteredIbiResult
import com.pulsehrv.app.IbiArtifactFilter
import com.pulsehrv.app.RawIbi
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Re-runs the beat filter on a stored reading's beat intervals with the current Beat filter
 * setting, using the same code as the watch (shared/hrv). Stress index and spectral values are
 * kept; Energy moves with the change in RMSSD.
 */
object ReadingRecalc {

    fun parse(raw: String): List<RawIbi> = raw.split(',').mapNotNull { p ->
        val i = p.indexOf(':')
        if (i <= 0) null else {
            val seq = p.substring(0, i).toIntOrNull()
            val ms = p.substring(i + 1).toIntOrNull()
            if (seq == null || ms == null) null else RawIbi(seq, ms)
        }
    }

    /** Current setting saved by Settings > Beat filter: tolerance (0.20–0.30) and cap in ms (0 = off). */
    fun currentSetting(context: Context): Pair<Double, Double> {
        val p = context.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE)
        val tol = p.getInt("beat_filter_tolerance_pct", 25) / 100.0
        val cap = p.getInt("beat_filter_cap_ms", 0)
        return tol to (if (cap > 0) cap.toDouble() else Double.MAX_VALUE)
    }

    fun filter(ibis: SessionIbiEntity, tolerance: Double): FilteredIbiResult =
        IbiArtifactFilter.filter(parse(ibis.raw), ibis.totalBeats, ibis.sensorHrAvg, tolerance)

    fun recalc(session: MeasurementSession, ibis: SessionIbiEntity, tolerance: Double, capMs: Double): MeasurementSession {
        val r = filter(ibis, tolerance)
        val pairs = r.consecutivePairs
        val rmssd = if (pairs.size >= 2) round1(IbiArtifactFilter.rmssd(pairs, clipMs = capMs)) else 0f
        val pnn50 = if (pairs.size >= 4) round1(pairs.count { (a, b) -> abs(b - a) > 50 && abs(b - a) <= capMs } * 100f / pairs.size) else 0f
        val sdnn = detrendedSdnn(r.cleanedIbis)
        val breathing = BreathingRateEstimator.estimate(r.cleanedIbis).takeIf { it > 0f } ?: session.breathingRateAvg
        val energy = (session.energyWelltory + (rmssd - session.rmssdStandard) * 0.5f).roundToInt().coerceIn(20, 85)
        return session.copy(
            rmssdStandard = rmssd,
            sdnnStandard = sdnn,
            pnn50Standard = pnn50,
            meanIbiMs = r.meanIbiMs,
            heartRateAvg = if (r.consistentHrAvg > 0) r.consistentHrAvg else session.heartRateAvg,
            breathingRateAvg = breathing,
            validIbiCount = r.validIbiCount,
            artifactRatio = r.artifactRatio,
            isLowQuality = r.isLowQuality,
            energyWelltory = energy
        )
    }

    /** Same detrended SDNN as the watch (7-beat moving-average residuals). */
    fun detrendedSdnn(ibis: List<Int>): Float {
        val n = ibis.size
        if (n < 5) return 0f
        val half = 7.coerceAtMost(n) / 2
        var ss = 0.0
        for (i in 0 until n) {
            val s = (i - half).coerceAtLeast(0)
            val e = (i + half + 1).coerceAtMost(n)
            var sum = 0.0
            for (j in s until e) sum += ibis[j]
            val res = ibis[i] - sum / (e - s)
            ss += res * res
        }
        return round1(sqrt(ss / n).toFloat())
    }

    private fun round1(v: Float) = (v * 10).toInt() / 10f
}
