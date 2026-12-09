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
}
