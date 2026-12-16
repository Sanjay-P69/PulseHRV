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
    val coherence: Int = 0,
    /** Breaths per minute from the HF-band peak; 0 means "not available". */
    val breathingRate: Float = 0f
)

/** Version of the HRV maths a reading was computed with (stored per reading). */
object HrvMaths {
    /** 2 = Kubios/NeuroKit2 beat cleaning, robust Stress index, spectrum in ms², HF-band breathing, Energy re-fit (2026-12). Readings without it are 0. */
    const val VERSION = 2
}

/**
 * Frequency-domain HRV and breathing rate, done the way NeuroKit2 (MIT) and Kubios do it:
 *  1. every kept beat is placed at its real time; beats removed by the filter or rejected at the
 *     sensor leave a gap (filled with the median beat) instead of squeezing the series together,
 *  2. natural cubic spline resampling at 4 Hz, linear detrend,
 *  3. Welch spectrum: 50 s Hann segments (2 cycles of 0.04 Hz), 50 % overlap, zero-padded ×2,
 *  4. band powers integrated (trapezoid) in ms²: LF 0.04–0.15 Hz, HF 0.15–0.40 Hz.
 * Breathing rate = the HF-band peak (9–24 breaths/min). The old estimator searched down to 6/min,
 * where the normal ~0.1 Hz blood-pressure wave always won, so it reported 6.0 at rest.
 * No value ("—") when the HF maximum is not a real peak (it sits on the band edge), or when the LF
 * peak is over 50× stronger: that is slow paced breathing (< 9/min), which a 2–3 min reading can't
 * tell apart from the blood-pressure wave. Threshold chosen on synthetic tests in
 * tools/hrv-reference (catches 24/24 slow-breathing cases, blanks only very weak breathing beside
 * a very strong blood-pressure wave).
 * Python twin and evidence: tools/hrv-reference/spectrum_v2.py.
 */
object HrvSpectrum {

    private const val FS = 4.0
    private const val SEGMENT_SECONDS = 50.0
    private const val MIN_SPECTRUM_SECONDS = 50.0
    private const val MIN_BREATHING_SECONDS = 30.0
    private const val MAX_HZ = 0.5
    private const val SLOW_BREATHING_RATIO = 0.02

    /**
     * @param kept beats that survived the beat filter.
     * @param raw every beat accepted at the sensor (same seq numbering), used for the time axis.
     * Band powers need [MIN_SPECTRUM_SECONDS] of data; breathing needs [MIN_BREATHING_SECONDS].
     */
    fun analyze(kept: List<RawIbi>, raw: List<RawIbi>): SpectralResult {
        if (kept.size < 20) return SpectralResult()
        val (psd, span) = spectrum(kept, raw) ?: return SpectralResult()
        val breathing = if (span >= MIN_BREATHING_SECONDS) breathingFrom(psd) else 0f
        if (span < MIN_SPECTRUM_SECONDS) return SpectralResult(breathingRate = breathing)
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
            coherence = coherence,
            breathingRate = breathing
        )
    }

    /**
     * The spectrum itself for drawing: (frequency Hz, power ms²/Hz) up to 0.40 Hz, from the same
     * Welch estimate as [analyze], so the chart and the numbers always agree. Null when too short.
     */
    fun curve(kept: List<RawIbi>, raw: List<RawIbi>): List<Pair<Double, Double>>? {
        if (kept.size < 20) return null
        val (psd, span) = spectrum(kept, raw) ?: return null
        if (span < MIN_SPECTRUM_SECONDS) return null
        return psd.power.indices.map { psd.freq(it) to psd.power[it] }.filter { it.first <= 0.40 }
    }

    /** Breaths per minute (one decimal), or 0 when not available. Same as `analyze(...).breathingRate`. */
    fun breathingRate(kept: List<RawIbi>, raw: List<RawIbi>): Float = analyze(kept, raw).breathingRate

    private fun breathingFrom(psd: Psd): Float {
        val p = psd.power
        var best = -1
        var lfMax = 0.0
        for (k in p.indices) {
            val f = psd.freq(k)
            if (f >= 0.04 && f < 0.15 && p[k] > lfMax) lfMax = p[k]
            if (f < 0.15 || f > 0.40) continue
            if (best < 0 || p[k] > p[best]) best = k
        }
        if (best <= 0 || best >= p.lastIndex || p[best] <= 0.0) return 0f
        val a = p[best - 1]; val b = p[best]; val c = p[best + 1]
        if (a > b || c > b) return 0f                       // band edge, not a real peak
        if (b < SLOW_BREATHING_RATIO * lfMax) return 0f      // slow paced breathing: can't measure
        // Parabolic interpolation between bins for sub-bin accuracy
        val den = a - 2 * b + c
        val offset = if (den < 0.0) (0.5 * (a - c) / den).coerceIn(-0.5, 0.5) else 0.0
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

    private fun spectrum(kept: List<RawIbi>, raw: List<RawIbi>): Pair<Psd, Double>? {
        val times = beatTimes(raw.ifEmpty { kept })
        val x = DoubleArray(kept.size) { times[kept[it].seq] ?: return null }
        val y = DoubleArray(kept.size) { kept[it].ibiMs.toDouble() }
        for (i in 1 until x.size) if (x[i] <= x[i - 1]) return null
        val span = x.last() - x.first()
        if (span < MIN_BREATHING_SECONDS) return null
        val series = detrend(NaturalSpline(x, y).sample(x.first(), (span * FS).toInt() + 1, 1 / FS))
        return welch(series) to span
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
        // cos/sin table: no trigonometry inside the loop (runs every second during a watch reading)
        val cosT = DoubleArray(nfft) { cos(2 * PI * it / nfft) }
        val sinT = DoubleArray(nfft) { sin(2 * PI * it / nfft) }
        while (start + seg <= n) {
            var mean = 0.0
            for (i in 0 until seg) mean += v[start + i]
            mean /= seg
            for (i in 0 until seg) x[i] = (v[start + i] - mean) * w[i]
            for (k in 0..kMax) {
                var re = 0.0
                var im = 0.0
                var idx = 0
                for (i in 0 until seg) {
                    re += x[i] * cosT[idx]
                    im -= x[i] * sinT[idx]
                    idx += k
                    if (idx >= nfft) idx -= nfft
                }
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
 * Readings too short for a spectrum (< 50 s) use the typical power 0.85·RMSSD² (median on the
 * synthetic set in tools/hrv-reference) so Energy doesn't drop ~14 points for them.
 */
object EnergyIndex {
    private const val TYPICAL_POWER_PER_RMSSD2 = 0.85f

    fun score(rmssd: Float, totalPowerMs2: Float): Int {
        val power = if (totalPowerMs2 > 0f) totalPowerMs2 else TYPICAL_POWER_PER_RMSSD2 * rmssd * rmssd
        return (35f + rmssd * 0.5f + sqrt(power) * 0.41f).toInt().coerceIn(20, 85)
    }
}
