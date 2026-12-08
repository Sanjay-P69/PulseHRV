package com.pulsehrv.app

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Respiration rate from respiratory sinus arrhythmia (RSA) in a cleaned IBI series.
 *
 * The old estimator ran a DFT straight on the beat series from 0.06 Hz upward. Slow
 * (non-respiratory) drift always has the most power there, so it returned the lowest
 * bin, 3.6 br/min, for nearly every session. This version:
 *  1. builds the tachogram on a real time axis and resamples it evenly at 4 Hz,
 *  2. removes slow drift with a ~10 s moving-average detrend,
 *  3. finds the spectral peak only in the breathing band 0.10–0.50 Hz (6–30 br/min).
 */
object BreathingRateEstimator {

    private const val FS = 4.0              // resample rate (Hz)
    private const val MIN_HZ = 0.10         // 6 br/min (slow paced breathing)
    private const val MAX_HZ = 0.50         // 30 br/min
    private const val STEP_HZ = 0.005
    private const val DETREND_SECONDS = 10.0
    private const val MIN_SECONDS = 30.0

    /** Returns breaths per minute (one decimal), or 0 when there is too little clean data. */
    fun estimate(ibisMs: List<Int>): Float {
        if (ibisMs.size < 20) return 0f

        // Beat times (s) at the END of each interval; value = that interval (ms)
        val times = DoubleArray(ibisMs.size)
        var acc = 0.0
        for (i in ibisMs.indices) {
            acc += ibisMs[i] / 1000.0
            times[i] = acc
        }
        val duration = times.last() - times.first()
        if (duration < MIN_SECONDS) return 0f

        // 1. Even resampling by linear interpolation
        val n = (duration * FS).toInt()
        val series = DoubleArray(n)
        var j = 0
        for (k in 0 until n) {
            val t = times.first() + k / FS
            while (j < times.size - 2 && times[j + 1] < t) j++
            val t0 = times[j]
            val t1 = times[j + 1]
            val v0 = ibisMs[j].toDouble()
            val v1 = ibisMs[j + 1].toDouble()
            val f = if (t1 > t0) ((t - t0) / (t1 - t0)).coerceIn(0.0, 1.0) else 0.0
            series[k] = v0 + (v1 - v0) * f
        }

        // 2. Moving-average detrend (removes < ~0.1 Hz drift)
        val half = max(1, (DETREND_SECONDS * FS / 2).toInt())
        val prefix = DoubleArray(n + 1)
        for (k in 0 until n) prefix[k + 1] = prefix[k] + series[k]
        val detrended = DoubleArray(n)
        for (k in 0 until n) {
            val a = max(0, k - half)
            val b = minOf(n, k + half + 1)
            detrended[k] = series[k] - (prefix[b] - prefix[a]) / (b - a)
        }

        // 3. Peak of the periodogram inside the breathing band
        var bestHz = 0.0
        var bestPower = 0.0
        var hz = MIN_HZ
        while (hz <= MAX_HZ + 1e-9) {
            var re = 0.0
            var im = 0.0
            for (k in 0 until n) {
                val angle = 2.0 * PI * hz * (k / FS)
                re += detrended[k] * cos(angle)
                im -= detrended[k] * sin(angle)
            }
            val p = re * re + im * im
            if (p > bestPower) {
                bestPower = p
                bestHz = hz
            }
            hz += STEP_HZ
        }
        if (bestHz <= 0.0) return 0f
        val rate = (bestHz * 60.0).toFloat()
        return (rate * 10).toInt() / 10f
    }
}
