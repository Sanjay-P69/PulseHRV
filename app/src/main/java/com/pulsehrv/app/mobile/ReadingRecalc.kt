package com.pulsehrv.app.mobile

import android.content.Context
import com.pulsehrv.app.EnergyIndex
import com.pulsehrv.app.FilteredIbiResult
import com.pulsehrv.app.HrvMaths
import com.pulsehrv.app.HrvSpectrum
import com.pulsehrv.app.IbiArtifactFilter
import com.pulsehrv.app.RawIbi
import com.pulsehrv.app.StressIndex
import kotlin.math.sqrt

/**
 * Re-runs the beat filter on a stored reading's beat intervals with the current Beat filter
 * setting, using the same code as the watch (shared/hrv): beat cleaning, RMSSD/SDNN/pNN50, Stress
 * index, spectrum, breathing and Energy.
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
        val pnn50 = round1(IbiArtifactFilter.pnn50(pairs, clipMs = capMs))
        val sdnn = detrendedSdnn(r.cleanedIbis)
        val raw = parse(ibis.raw)
        val spectral = HrvSpectrum.analyze(r.cleaned, raw)
        val baevsky = StressIndex.baevsky(r.cleanedIbis)
        // Too few beats for a Stress index: the details become "n/a" (old-method values are not kept,
        // since the reading is marked as new maths and its hints describe the new method)
        val enoughForStress = r.cleanedIbis.size >= 10
        return session.copy(
            mathsVersion = HrvMaths.VERSION,
            lfHfRatio = spectral.lfHf,
            coherenceScore = spectral.coherence,
            baevskySi = if (enoughForStress) baevsky.si else 0f,
            modaMs = if (enoughForStress) baevsky.modaMs else 0,
            amo50Pct = if (enoughForStress) baevsky.amo50Pct else 0f,
            mxdmnSec = if (enoughForStress) baevsky.mxdmnSec else 0f,
            stressBaevsky = if (enoughForStress) StressIndex.percent(baevsky.si) else session.stressBaevsky,
            rmssdStandard = rmssd,
            sdnnStandard = sdnn,
            pnn50Standard = pnn50,
            meanIbiMs = r.meanIbiMs,
            heartRateAvg = if (r.consistentHrAvg > 0) r.consistentHrAvg else session.heartRateAvg,
            breathingRateAvg = spectral.breathingRate,
            validIbiCount = r.validIbiCount,
            artifactRatio = r.artifactRatio,
            isLowQuality = r.isLowQuality,
            energyWelltory = EnergyIndex.score(rmssd, spectral.totalPower)
        )
    }

    /**
     * [cur] (the reading as it is now, with any tags or edits) with every computed value taken from
     * [r] (a [recalc] result).
     */
    fun mergeMetrics(cur: MeasurementSession, r: MeasurementSession): MeasurementSession = cur.copy(
        rmssdStandard = r.rmssdStandard, sdnnStandard = r.sdnnStandard, pnn50Standard = r.pnn50Standard,
        meanIbiMs = r.meanIbiMs, heartRateAvg = r.heartRateAvg, breathingRateAvg = r.breathingRateAvg,
        validIbiCount = r.validIbiCount, artifactRatio = r.artifactRatio, isLowQuality = r.isLowQuality,
        energyWelltory = r.energyWelltory, lfHfRatio = r.lfHfRatio, coherenceScore = r.coherenceScore,
        baevskySi = r.baevskySi, modaMs = r.modaMs, amo50Pct = r.amo50Pct, mxdmnSec = r.mxdmnSec,
        stressBaevsky = r.stressBaevsky, mathsVersion = r.mathsVersion
    )

    /** Same standard SDNN as the watch: plain SD of the cleaned NN intervals (Task Force). */
    fun detrendedSdnn(ibis: List<Int>): Float {
        val n = ibis.size
        if (n < 5) return 0f
        val mean = ibis.average()
        val ss = ibis.sumOf { (it - mean) * (it - mean) }
        return round1(sqrt(ss / (n - 1)).toFloat())
    }

    private fun round1(v: Float) = (v * 10).toInt() / 10f
}
