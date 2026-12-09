package com.pulsehrv.app

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class SpectralResult(
    /** Low-frequency power 0.04–0.15 Hz, ms². */
    val lf: Float = 0f,
    /** High-frequency power 0.15–0.40 Hz, ms². */
    val hf: Float = 0f,
    /** LF / HF; 0 means "not available". */
    val lfHf: Float = 0f,
    /** LF + HF, ms². */
    val totalPower: Float = 0f,
    val coherence: Int = 0
)

/**
 * Frequency-domain HRV and breathing rate, done the way NeuroKit2 (MIT) and Kubios do it:
 *  1. every kept beat is placed at its real time; beats removed by the filter or rejected at the
 *     sensor leave a gap (filled with the median beat) instead of squeezing the series together,
 *  2. natural cubic spline resampling at 4 Hz, linear detrend,
 *  3. Welch spectrum: 50 s Hann segments (2 cycles of 0.04 Hz), 50 % overlap, zero-padded ×2,
 *  4. band powers integrated (trapezoid) in ms²: LF 0.04–0.15 Hz, HF 0.15–0.40 Hz.
 * Breathing rate = the HF-band peak (9–24 breaths/min). The old estimator searched down to 6/min,
 * where the normal ~0.1 Hz blood-pressure wave always won, so it reported 6.0 at rest.
 * Python twin and evidence: tools/hrv-reference/spectrum_v2.py.
 */
object HrvSpectrum {

    private const val FS = 4.0
    private const val SEGMENT_SECONDS = 50.0
    private const val MIN_SPECTRUM_SECONDS = 50.0
    private const val MIN_BREATHING_SECONDS = 30.0
    private const val MAX_HZ = 0.5

    /**
     * @param kept beats that survived the beat filter.
     * @param raw every beat accepted at the sensor (same seq numbering), used for the time axis.
     */
    fun analyze(kept: List<RawIbi>, raw: List<RawIbi>): SpectralResult {
        val psd = spectrum(kept, raw, MIN_SPECTRUM_SECONDS) ?: return SpectralResult()
        val lf = psd.bandPower(0.04, 0.15)
        val hf = psd.bandPower(0.15, 0.40)
        val total = lf + hf
        val lfHf = if (hf > 0.0) lf / hf else 0.0
        // Unchanged definition (CODE_REVIEW: replace with HeartMath's in a later change)
        val coherence = if (total > 0.0) min(100.0, psd.bandPower(0.08, 0.12) / total * 140.0).toInt() else 0
        return SpectralResult(
            lf = round1(lf),
            hf = round1(hf),
            lfHf = (lfHf * 100).toInt() / 100f,
            totalPower = round1(total),
            coherence = coherence
        )
    }

    /** Breaths per minute (one decimal), or 0 when there is too little clean data. */
    fun breathingRate(kept: List<RawIbi>, raw: List<RawIbi>): Float {
        if (kept.size < 20) return 0f
        val psd = spectrum(kept, raw, MIN_BREATHING_SECONDS) ?: return 0f
        var best = -1
        for (k in psd.power.indices) {
            val f = psd.freq(k)
            if (f < 0.15 || f > 0.40) continue
            if (best < 0 || psd.power[k] > psd.power[best]) best = k
        }
        if (best <= 0 || psd.power[best] <= 0.0) return 0f
        // Parabolic interpolation between bins for sub-bin accuracy
        var offset = 0.0
        if (best < psd.power.lastIndex) {
            val a = psd.power[best - 1]; val b = psd.power[best]; val c = psd.power[best + 1]
            val den = a - 2 * b + c
            if (den != 0.0) offset = 0.5 * (a - c) / den
        }
        return round1((best + offset) * psd.df * 60.0)
    }

    private class Psd(val power: DoubleArray, val df: Double) {
        fun freq(k: Int) = k * df
        fun bandPower(lo: Double, hi: Double): Double {
            var sum = 0.0
            var prev = -1
            for (k in power.indices) {
                val f = freq(k)
                if (f < lo || f >= hi) continue
                if (prev >= 0) sum += (power[prev] + power[k]) / 2 * df
                prev = k
            }
            return sum
        }
    }

    private fun spectrum(kept: List<RawIbi>, raw: List<RawIbi>, minSeconds: Double): Psd? {
        if (kept.size < 4) return null
        val times = beatTimes(raw.ifEmpty { kept })
        val x = DoubleArray(kept.size) { times[kept[it].seq] ?: return null }
        val y = DoubleArray(kept.size) { kept[it].ibiMs.toDouble() }
        for (i in 1 until x.size) if (x[i] <= x[i - 1]) return null
        val span = x.last() - x.first()
        if (span < minSeconds) return null
        val series = detrend(NaturalSpline(x, y).sample(x.first(), (span * FS).toInt() + 1, 1 / FS))
        return welch(series)
    }

    /** End time (s) of each beat by seq. Seq gaps (value unknown) count as the median beat. */
    private fun beatTimes(raw: List<RawIbi>): Map<Int, Double> {
        val sorted = raw.map { it.ibiMs }.sorted()
        val median = sorted[sorted.size / 2] / 1000.0
        val out = HashMap<Int, Double>(raw.size * 2)
        var t = 0.0
        var prev = -1
        for (b in raw) {
            if (prev >= 0 && b.seq > prev + 1) t += (b.seq - prev - 1) * median
            t += b.ibiMs / 1000.0
            out[b.seq] = t
            prev = b.seq
        }
        return out
    }

    private fun detrend(v: DoubleArray): DoubleArray {
        val n = v.size
        val mx = (n - 1) / 2.0
        val my = v.average()
        var sxy = 0.0
        var sxx = 0.0
        for (i in 0 until n) { sxy += (i - mx) * (v[i] - my); sxx += (i - mx) * (i - mx) }
        val slope = if (sxx > 0) sxy / sxx else 0.0
        return DoubleArray(n) { v[it] - (my + slope * (it - mx)) }
    }

    private fun welch(v: DoubleArray): Psd {
        val n = v.size
        val seg = min(n, (SEGMENT_SECONDS * FS).toInt())
        val step = maxOf(1, seg / 2)
        val nfft = 2 * seg
        val w = DoubleArray(seg) { 0.5 - 0.5 * cos(2 * PI * it / (seg - 1)) }
        val u = w.sumOf { it * it }
        val kMax = (MAX_HZ * nfft / FS).toInt()
        val p = DoubleArray(kMax + 1)
        var count = 0
        var start = 0
        val x = DoubleArray(seg)
        while (start + seg <= n) {
            var mean = 0.0
            for (i in 0 until seg) mean += v[start + i]
            mean /= seg
            for (i in 0 until seg) x[i] = (v[start + i] - mean) * w[i]
            for (k in 0..kMax) {
                var re = 0.0
                var im = 0.0
                val step2 = 2 * PI * k / nfft
                for (i in 0 until seg) { re += x[i] * cos(step2 * i); im -= x[i] * sin(step2 * i) }
                p[k] += (re * re + im * im) * 2 / (FS * u)
            }
            count++
            start += step
        }
        for (k in p.indices) p[k] /= count
        return Psd(p, FS / nfft)
    }

    /** Natural cubic spline through (x, y), sampled at even steps. */
    private class NaturalSpline(private val x: DoubleArray, private val y: DoubleArray) {
        private val m = DoubleArray(x.size)

        init {
            val n = x.size
            val h = DoubleArray(n - 1) { x[it + 1] - x[it] }
            val cp = DoubleArray(n)
            val dp = DoubleArray(n)
            for (i in 0 until n) {
                val a = if (i in 1 until n - 1) h[i - 1] else 0.0
                val b = if (i in 1 until n - 1) 2 * (h[i - 1] + h[i]) else 1.0
                val c = if (i in 1 until n - 1) h[i] else 0.0
                val d = if (i in 1 until n - 1) 3 * ((y[i + 1] - y[i]) / h[i] - (y[i] - y[i - 1]) / h[i - 1]) else 0.0
                val denom = b - (if (i > 0) a * cp[i - 1] else 0.0)
                cp[i] = c / denom
                dp[i] = (d - (if (i > 0) a * dp[i - 1] else 0.0)) / denom
            }
            for (i in n - 1 downTo 0) m[i] = dp[i] - (if (i < n - 1) cp[i] * m[i + 1] else 0.0)
        }

        fun sample(start: Double, count: Int, step: Double): DoubleArray {
            val out = DoubleArray(count)
            var j = 0
            for (k in 0 until count) {
                val t = start + k * step
                while (j < x.size - 2 && x[j + 1] < t) j++
                val h = x[j + 1] - x[j]
                val dt = t - x[j]
                val b = (y[j + 1] - y[j]) / h - h * (2 * m[j] + m[j + 1]) / 3
                val d = (m[j + 1] - m[j]) / (3 * h)
                out[k] = y[j] + b * dt + m[j] * dt * dt + d * dt * dt * dt
            }
            return out
        }
    }

    private fun round1(v: Double) = (v * 10).roundToInt() / 10f
}

/**
 * PulseHRV Energy index (an app-specific score, not a published standard), 20–85.
 * 35 + 0.5·RMSSD + 0.41·√(LF+HF power in ms²). The 0.41 replaces 0.05 when power moved to real
 * ms² units (old power ≈ 67× larger: √67 ≈ 8.2, 0.05 × 8.2 = 0.41), so scores keep their scale.
 */
object EnergyIndex {
    fun score(rmssd: Float, totalPowerMs2: Float): Int =
        (35f + rmssd * 0.5f + sqrt(totalPowerMs2.coerceAtLeast(0f)) * 0.41f).toInt().coerceIn(20, 85)
}
