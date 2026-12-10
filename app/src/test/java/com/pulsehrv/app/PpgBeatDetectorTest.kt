package com.pulsehrv.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class PpgBeatDetectorTest {

    /** Synthetic green PPG at 25 Hz: each beat is a dip (more blood = less light), plus slow drift and noise. */
    private fun synth(ibis: List<Int>, fs: Double = 25.0, noise: Double = 0.02, seed: Int = 1): Pair<LongArray, FloatArray> {
        val beatTimes = ibis.runningFold(1000.0) { t, i -> t + i }
        val end = beatTimes.last() + 1000
        val dt = 1000.0 / fs
        val n = (end / dt).toInt()
        val rnd = Random(seed)
        val t = LongArray(n) { (it * dt).toLong() + 1_000L }
        val v = FloatArray(n) { k ->
            val tk = k * dt
            var s = 0.0
            for (b in beatTimes) {
                val d = (tk - b) / 1000.0
                if (d > -0.3 && d < 0.8) s += exp(-d * d / (2 * 0.08 * 0.08)) + 0.3 * exp(-(d - 0.3) * (d - 0.3) / (2 * 0.1 * 0.1))
            }
            (10000 - 500 * s + 200 * sin(2 * PI * 0.1 * tk / 1000) + noise * 500 * rnd.nextDouble(-1.0, 1.0)).toFloat()
        }
        return t to v
    }

    @Test
    fun findsBeatsAtTheRightIntervals() {
        val rnd = Random(7)
        val truth = List(200) { 750 + (60 * sin(it / 3.0)).toInt() + rnd.nextInt(-10, 10) }
        val (t, v) = synth(truth)
        val found = PpgBeatDetector.detect(t, v)
        assertTrue("found ${found.size}", found.size >= truth.size - 4)
        // Match interior beats: the mean absolute error stays well below one sample (40 ms)
        val got = found.map { it.ibiMs }
        val err = truth.drop(2).take(190).zip(got.drop(2).take(190)).map { (a, b) -> abs(a - b) }.average()
        assertTrue("mean error $err ms", err < 12)
    }

    @Test
    fun rmssdFromPulseSignalIsCloseToTheTruth() {
        val rnd = Random(3)
        val truth = List(220) { 800 + (40 * sin(it / 2.5)).toInt() + rnd.nextInt(-15, 15) }
        val (t, v) = synth(truth, noise = 0.01)
        val raw = truth.mapIndexed { i, ms -> RawIbi(i, ms) }
        val ours = PpgBeatDetector.detect(t, v)
        val a = HrvMethods.run(HrvMethod.SAMSUNG, raw, raw.size, 75, 0.25, Double.MAX_VALUE)
        val b = HrvMethods.run(HrvMethod.PULSE_SIGNAL, ours, ours.size, 75, 0.25, Double.MAX_VALUE)
        assertTrue(b.available)
        assertTrue("truth ${a.rmssd} vs ours ${b.rmssd}", abs(a.rmssd - b.rmssd) / a.rmssd < 0.15)
        assertEquals(a.heartRate.toDouble(), b.heartRate.toDouble(), 2.0)
    }

    @Test
    fun aPauseInTheSignalBreaksAdjacency() {
        val (t, v) = synth(List(60) { 800 })
        // Remove 3 seconds in the middle (e.g. a sensor dropout)
        val keep = t.indices.filter { t[it] < 20_000 || t[it] > 23_000 }
        val ibis = PpgBeatDetector.detect(LongArray(keep.size) { t[keep[it]] }, FloatArray(keep.size) { v[keep[it]] })
        assertTrue(ibis.all { it.ibiMs in 700..900 })
        assertTrue("a sequence gap is expected", ibis.zipWithNext().any { (a, b) -> b.seq != a.seq + 1 })
    }

    @Test
    fun tooLittleSignalGivesNothing() {
        assertEquals(0, PpgBeatDetector.detect(LongArray(10) { it * 40L }, FloatArray(10)).size)
    }

    @Test
    fun noPulseSignalMeansMethodNotAvailable() {
        val raw = List(150) { RawIbi(it, 800 + (it % 2) * 40) }
        val r = HrvMethods.compare(raw, 150, 75, emptyList(), 0.25)
        assertEquals(2, r.size)
        assertTrue(r[0].available)
        assertTrue(!r[1].available)
    }

    @Test
    fun jitteryPulseBeatsAreFlaggedNoisy() {
        val rnd = Random(5)
        val samsung = List(200) { RawIbi(it, 800 + (20 * sin(it / 3.0)).toInt()) }
        val close = samsung.map { RawIbi(it.seq, it.ibiMs + rnd.nextInt(-3, 4)) }
        val jittery = samsung.map { RawIbi(it.seq, it.ibiMs + rnd.nextInt(-90, 91)) }
        assertTrue(!HrvMethods.pulseNoisy(close, samsung, 200, 75, 0.25))
        assertTrue(HrvMethods.pulseNoisy(jittery, samsung, 200, 75, 0.25))
    }

    @Test
    fun pulseBeatsUsableOnlyWithEnoughCleanBeats() {
        val good = List(200) { RawIbi(it, 800 + (it % 3) * 20) }
        assertTrue(HrvMethods.pulseUsable(good, 75, 0.25))
        assertTrue(!HrvMethods.pulseUsable(good.take(80), 75, 0.25))
        // Every other beat missing: too few adjacent clean beats, so fall back to Samsung's
        val gappy = good.filterIndexed { i, _ -> i % 2 == 0 }
        assertTrue(!HrvMethods.pulseUsable(gappy, 75, 0.25))
    }
}
