package com.pulsehrv.app

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Finds heart beats in the watch's raw green-light pulse signal (PPG), independently of Samsung's
 * own beat detection. Written from the published method, no third-party code:
 *
 * 1. Band-pass 0.5–8 Hz (2nd-order Butterworth sections, run forwards and backwards so peaks don't shift).
 * 2. Elgendi et al. 2013, "Systolic peak detection in acceleration photoplethysmograms measured from
 *    emergency responders in tropical conditions", PLoS ONE 8(10): e76585: two moving averages of the
 *    squared signal (111 ms and 667 ms) mark "blocks of interest"; the highest point of each block is a beat.
 * 3. Each peak is refined with a parabola through its three samples, because at 25 Hz one sample is 40 ms.
 *
 * Input is pairs of (time ms, value). Returns beat intervals as [RawIbi] with sequence numbers; a
 * pause in the signal or a missed beat skips a number, so RMSSD never bridges across it.
 */
object PpgBeatDetector {

    /** Shortest and longest accepted beat interval (200 bpm .. 30 bpm). */
    private const val MIN_IBI_MS = 300
    private const val MAX_IBI_MS = 2000

    fun detect(times: LongArray, values: FloatArray): List<RawIbi> {
        val n = minOf(times.size, values.size)
        if (n < 50) return emptyList()
        val beats = mutableListOf<Double>() // peak times, ms; NaN marks a break in the signal
        for ((from, to) in segments(times, n)) {
            if (to - from < 50) { beats.add(Double.NaN); continue }
            beats.addAll(peaksInSegment(times, values, from, to))
            beats.add(Double.NaN)
        }
        val out = mutableListOf<RawIbi>()
        var seq = 0
        var prev = Double.NaN
        for (t in beats) {
            if (t.isNaN()) { if (!prev.isNaN()) seq++; prev = Double.NaN; continue }
            if (!prev.isNaN()) {
                val ibi = (t - prev).roundToInt()
                if (ibi in MIN_IBI_MS..MAX_IBI_MS) out.add(RawIbi(seq++, ibi))
                else seq++ // a missed beat or noise: break adjacency
            }
            prev = t
        }
        return out
    }

    /** Splits at pauses longer than 4 sample periods (screen-off batching, sensor dropouts). */
    private fun segments(times: LongArray, n: Int): List<Pair<Int, Int>> {
        val dt = medianStep(times, n)
        val out = mutableListOf<Pair<Int, Int>>()
        var start = 0
        for (i in 1 until n) {
            val step = times[i] - times[i - 1]
            if (step <= 0 || step > 4 * dt) { out.add(start to i); start = i }
        }
        out.add(start to n)
        return out
    }

    private fun medianStep(times: LongArray, n: Int): Double {
        val steps = (1 until n).map { (times[it] - times[it - 1]).toDouble() }.filter { it > 0 }.sorted()
        return if (steps.isEmpty()) 40.0 else steps[steps.size / 2]
    }

    private fun peaksInSegment(times: LongArray, values: FloatArray, from: Int, to: Int): List<Double> {
        val len = to - from
        val t = LongArray(len) { times[from + it] }
        val dt = medianStep(t, len)
        val fs = 1000.0 / dt
        // Green light: more blood absorbs more light, so the pulse is a dip in the raw value. Invert it.
        var x = DoubleArray(len) { -values[from + it].toDouble() }
        val mean = x.average()
        for (i in x.indices) x[i] -= mean
        x = filtfilt(x, Biquad.highPass(0.5, fs))
        x = filtfilt(x, Biquad.lowPass(minOf(8.0, fs * 0.4), fs))

        val sq = DoubleArray(len) { if (x[it] > 0) x[it] * x[it] else 0.0 }
        val w1 = max(1, (0.111 * fs).roundToInt())
        val w2 = max(w1 + 1, (0.667 * fs).roundToInt())
        val maPeak = movingAverage(sq, w1)
        val maBeat = movingAverage(sq, w2)
        val alpha = 0.02 * sq.average()

        val peaks = mutableListOf<Double>()
        var i = 0
        while (i < len) {
            if (maPeak[i] > maBeat[i] + alpha) {
                val s = i
                while (i < len && maPeak[i] > maBeat[i] + alpha) i++
                if (i - s >= w1) {
                    var p = s
                    for (k in s until i) if (x[k] > x[p]) p = k
                    val tp = steepestRise(x, t, p, dt, fs)
                    // A second peak closer than 300 ms is a notch on the same beat: keep the first
                    if (peaks.isEmpty() || tp - peaks.last() >= MIN_IBI_MS) peaks.add(tp)
                }
            } else i++
        }
        return peaks
    }

    /**
     * Beat time = the steepest point of the rise before peak [p] (maximum first derivative), the
     * standard PPG fiducial for beat timing: the rounded top of the wave is easily blurred (seen:
     * 50–150 ms jitter between beats, RMSSD 63 vs Welltory 35), the upstroke much less so.
     * Searches up to 300 ms before the peak; refined with a parabola through the derivative.
     */
    private fun steepestRise(x: DoubleArray, t: LongArray, p: Int, dt: Double, fs: Double): Double {
        val from = max(1, p - (0.3 * fs).roundToInt())
        if (p - 1 < from) return refine(x, t, p, dt)
        fun d(k: Int) = (x[k + 1] - x[k - 1]) / 2
        var k = from
        for (j in from until p) if (d(j) > d(k)) k = j
        if (d(k) <= 0) return refine(x, t, p, dt)
        if (k <= 1 || k >= x.size - 2) return t[k].toDouble()
        val a = d(k - 1); val b = d(k); val c = d(k + 1)
        val den = a - 2 * b + c
        val off = if (abs(den) < 1e-12) 0.0 else (0.5 * (a - c) / den).coerceIn(-0.5, 0.5)
        return t[k] + off * dt
    }

    /** Parabolic interpolation of the peak time between samples. */
    private fun refine(x: DoubleArray, t: LongArray, p: Int, dt: Double): Double {
        if (p <= 0 || p >= x.size - 1) return t[p].toDouble()
        val a = x[p - 1]; val b = x[p]; val c = x[p + 1]
        val den = a - 2 * b + c
        if (abs(den) < 1e-12) return t[p].toDouble()
        val off = (0.5 * (a - c) / den).coerceIn(-0.5, 0.5)
        return t[p] + off * dt
    }

    private fun movingAverage(x: DoubleArray, w: Int): DoubleArray {
        val out = DoubleArray(x.size)
        val half = w / 2
        val prefix = DoubleArray(x.size + 1)
        for (i in x.indices) prefix[i + 1] = prefix[i] + x[i]
        for (i in x.indices) {
            val a = max(0, i - half)
            val b = minOf(x.size, i - half + w).coerceAtLeast(a + 1)
            out[i] = (prefix[b] - prefix[a]) / (b - a)
        }
        return out
    }

    private class Biquad(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
        fun run(x: DoubleArray): DoubleArray {
            val y = DoubleArray(x.size)
            var x1 = x.firstOrNull() ?: 0.0; var x2 = x1
            // Start from steady state on the first value, so the edge doesn't ring.
            val dc = (b0 + b1 + b2) / (1 + a1 + a2)
            var y1 = x1 * dc; var y2 = y1
            for (i in x.indices) {
                val v = b0 * x[i] + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
                x2 = x1; x1 = x[i]; y2 = y1; y1 = v
                y[i] = v
            }
            return y
        }

        companion object {
            // Audio-EQ cookbook (R. Bristow-Johnson) Butterworth sections, Q = 1/sqrt(2).
            private val Q = 1 / sqrt(2.0)
            fun lowPass(fc: Double, fs: Double): Biquad {
                val w = 2 * PI * fc / fs; val al = sin(w) / (2 * Q); val c = cos(w); val a0 = 1 + al
                return Biquad((1 - c) / 2 / a0, (1 - c) / a0, (1 - c) / 2 / a0, -2 * c / a0, (1 - al) / a0)
            }
            fun highPass(fc: Double, fs: Double): Biquad {
                val w = 2 * PI * fc / fs; val al = sin(w) / (2 * Q); val c = cos(w); val a0 = 1 + al
                return Biquad((1 + c) / 2 / a0, -(1 + c) / a0, (1 + c) / 2 / a0, -2 * c / a0, (1 - al) / a0)
            }
        }
    }

    private fun filtfilt(x: DoubleArray, f: Biquad): DoubleArray = f.run(f.run(x).reversedArray()).reversedArray()

    /** "seq:ms,..." like the Samsung beats, for storing with a reading. */
    fun export(ibis: List<RawIbi>): String = ibis.joinToString(",") { "${it.seq}:${it.ibiMs}" }
}
