package com.pulsehrv.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Golden tests for the Kubios/NeuroKit2 beat cleaning and the robust Stress index.
 * Expected values from tools/hrv-reference/beat_filter_v2.py (the Python twin).
 */
class BeatCleaningAndStressTest {

    /** 200 beats: breathing 15/min (40 ms) + 0.1 Hz wave (30 ms). Same as the twin's series. */
    private fun clean(): MutableList<Int> {
        var t = 0.0
        return MutableList(200) {
            val v = (900 + 40 * sin(2 * PI * 0.25 * t) + 30 * sin(2 * PI * 0.1 * t + 1)).roundToInt()
            t += v / 1000.0
            v
        }
    }

    /** Every 40 beats one beat 15 % early and its compensating beat 15 % late. */
    private fun withEarlyBeats() = clean().also { s ->
        for (i in 20 until 195 step 40) { s[i] = (s[i] * 0.85).toInt(); s[i + 1] = (s[i + 1] * 1.15).toInt() }
    }

    private fun rmssdOf(r: FilteredIbiResult) = IbiArtifactFilter.rmssd(r.consecutivePairs).toDouble()

    private fun truthRmssd(): Double {
        val c = clean()
        return sqrt((1 until c.size).sumOf { ((c[it] - c[it - 1]) * (c[it] - c[it - 1])).toDouble() } / (c.size - 1))
    }

    @Test
    fun earlyBeats_areRemovedAndRmssdStaysTrue() {
        val raw = withEarlyBeats().mapIndexed { i, v -> RawIbi(i, v) }
        val r = IbiArtifactFilter.filter(raw, raw.size, 67, 0.25)
        val removed = (0 until 200).toSet() - r.cleaned.map { it.seq }.toSet()
        assertEquals(setOf(20, 21, 22, 60, 61, 62, 100, 101, 102, 140, 141, 142, 180, 181, 182), removed)
        assertEquals(38.34, rmssdOf(r), 0.05)               // twin
        assertEquals(truthRmssd(), rmssdOf(r), truthRmssd() * 0.02) // within 2 % of the clean series (old filter: +57 %)
    }

    @Test
    fun cleanData_losesNoBeats() {
        val raw = clean().mapIndexed { i, v -> RawIbi(i, v) }
        assertEquals(200, IbiArtifactFilter.filter(raw, 200, 67, 0.25).validIbiCount)
    }

    @Test
    fun slowDeepBreathing_isNotMistakenForArtefacts() {
        // 6 breaths/min with a 120 ms swing: big but real beat-to-beat changes
        var t = 0.0
        val raw = (0 until 200).map { i ->
            val v = (900 + 120 * sin(2 * PI * 0.1 * t)).roundToInt(); t += v / 1000.0; RawIbi(i, v)
        }
        assertEquals(200, IbiArtifactFilter.filter(raw, 200, 67, 0.25).validIbiCount)
    }

    @Test
    fun stressIndex_matchesTwin_andOneStrayBeatBarelyMovesIt() {
        val c = clean()
        val si = StressIndex.baevsky(c).si
        assertEquals(181.45f, si, 0.2f)
        val stray = c.toMutableList().also { it[100] = (it[100] * 1.24).toInt() }
        val si2 = StressIndex.baevsky(stray).si
        assertEquals(175.3f, si2, 0.2f)                    // old min–max version: 72
        assertTrue(si2 / si > 0.95f)
    }

    @Test
    fun stressPercent_keepsItsScale() {
        // Robust SI is ~1.16× the old SI, so the same reading keeps its Stress %:
        // old SI 100 gave 42 %; the robust SI of that reading is ~116.
        assertEquals(42, StressIndex.percent(116f))
        assertEquals(15, StressIndex.percent(0f))
        assertEquals(95, StressIndex.percent(5000f))
    }

    /** Realistic-ish 3 min recording with sensor noise (seeded, so the test is repeatable). */
    private fun noisy(seed: Int, meanMs: Double = 900.0): MutableList<Int> {
        val rnd = kotlin.random.Random(seed)
        fun gauss() = sqrt(-2 * kotlin.math.ln(1 - rnd.nextDouble())) * kotlin.math.cos(2 * PI * rnd.nextDouble())
        var t = 0.0
        val out = mutableListOf<Int>()
        while (t < 180) {
            val v = (meanMs + 40 * sin(2 * PI * 0.25 * t) + 30 * sin(2 * PI * 0.1 * t + 1) + 8 * gauss()).roundToInt()
            out.add(v); t += v / 1000.0
        }
        return out
    }

    private fun rmssdOfList(c: List<Int>) =
        sqrt((1 until c.size).sumOf { ((c[it] - c[it - 1]) * (c[it] - c[it - 1])).toDouble() } / (c.size - 1))

    @Test
    fun noisyRecordings_earlyBeatsGiveSmallErrorOnAverage() {
        // Honest claim (review 2026-12-10): about 2 % on average, single readings up to ~10 %.
        // The old median filter was +54 % on this kind of data.
        val errors = (1..12).map { seed ->
            val c = noisy(seed)
            val truth = rmssdOfList(c)
            val d = c.toMutableList()
            for (i in 20 until d.size - 5 step 40) { d[i] = (c[i] * 0.85).toInt(); d[i + 1] = (c[i + 1] * 1.15).toInt() }
            val raw = d.mapIndexed { i, v -> RawIbi(i, v) }
            rmssdOf(IbiArtifactFilter.filter(raw, raw.size, 67, 0.25)) / truth - 1
        }
        assertTrue("mean error ${errors.average()}", kotlin.math.abs(errors.average()) < 0.04)
        assertTrue("worst error ${errors.maxOf { kotlin.math.abs(it) }}", errors.all { kotlin.math.abs(it) < 0.12 })
    }

    @Test
    fun frequentExtraBeats_areMarkedLowQuality() {
        // Bigeminy: every other beat early. Not a reading HRV can be measured on.
        val c = noisy(3)
        val d = c.mapIndexed { i, v -> if (i % 2 == 0) (v * 0.65).toInt() else (v * 1.35).toInt() }
        val raw = d.mapIndexed { i, v -> RawIbi(i, v) }
        assertTrue(IbiArtifactFilter.filter(raw, raw.size, 67, 0.25).isLowQuality)
    }

    @Test
    fun standingUp_heartRateRiseIsNotRemoved() {
        // Heart rate goes from ~60 to ~95 over 15 beats halfway through
        val c = noisy(5, meanMs = 1000.0)
        val n = c.size
        val d = c.mapIndexed { i, v ->
            val f = when {
                i < n / 2 -> 1.0
                i < n / 2 + 15 -> 1.0 - 0.37 * (i - n / 2) / 15.0
                else -> 0.63
            }
            (v * f).roundToInt()
        }
        val raw = d.mapIndexed { i, v -> RawIbi(i, v) }
        val r = IbiArtifactFilter.filter(raw, raw.size, 0, 0.25) // no HR anchor: test stages 2 and 3
        assertTrue("removed ${n - r.validIbiCount}", n - r.validIbiCount <= 2)
    }

    @Test
    fun perfectlyRegularRhythm_extraBeatsStillCaught_andCleanControlUntouched() {
        // Review case: 800 ms every beat, a 680/920 pair every 40 beats. Thresholds from quartiles
        // are 0 here; without the 5 ms floor nothing was flagged and RMSSD read ~47 instead of 0.
        val d = MutableList(200) { 800 }
        for (i in 20 until 195 step 40) { d[i] = 680; d[i + 1] = 920 }
        val raw = d.mapIndexed { i, v -> RawIbi(i, v) }
        val r = IbiArtifactFilter.filter(raw, raw.size, 75, 0.25)
        assertEquals(0.0, rmssdOf(r), 0.01)
        val control = List(200) { RawIbi(it, 800) }
        assertEquals(200, IbiArtifactFilter.filter(control, 200, 75, 0.25).validIbiCount)
    }

    @Test
    fun pnn50_withCap_skipsCappedPairsEntirely() {
        // Review case: differences of 200 ms (above a 150 ms cap) and 60 ms
        val pairs = (0 until 100).map { 800 to 1000 } + (0 until 99).map { 800 to 860 }
        assertEquals(100f, IbiArtifactFilter.pnn50(pairs, clipMs = 150.0), 0.01f)
        assertEquals(100f, IbiArtifactFilter.pnn50(pairs), 0.01f)          // cap off: all > 50 ms
        assertEquals(0f, IbiArtifactFilter.pnn50(listOf(800 to 1000), clipMs = 150.0))
    }
}
