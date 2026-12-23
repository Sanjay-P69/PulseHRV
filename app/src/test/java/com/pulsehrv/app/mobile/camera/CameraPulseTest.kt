package com.pulsehrv.app.mobile.camera

import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ReadingRecalc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

class CameraPulseTest {

    /** A 30 fps red-level signal with a darkening (more blood) pulse at each beat time, plus a slow drift. */
    private fun syntheticFrames(beatGapsMs: List<Int>, fps: Double = 30.0): Pair<LongArray, FloatArray> {
        val beats = beatGapsMs.runningFold(500L) { t, g -> t + g }
        val end = beats.last() + 1000
        val n = (end / (1000 / fps)).toInt()
        val times = LongArray(n) { (it * 1000 / fps).toLong() }
        val values = FloatArray(n) { i ->
            val t = times[i].toDouble()
            var pulse = 0.0
            for (b in beats) {
                val d = (t - b) / 1000.0
                if (d > -0.1 && d < 0.6) pulse += exp(-((d - 0.12) * (d - 0.12)) / (2 * 0.06 * 0.06))
            }
            (180.0 - 2.0 * pulse + 0.5 * kotlin.math.sin(t / 7000.0)).toFloat()
        }
        return times to values
    }

    @Test
    fun beats_recoversKnownIntervals() {
        val gaps = List(90) { if (it % 2 == 0) 800 else 900 }
        val (t, v) = syntheticFrames(gaps)
        val ibis = CameraPulse.beats(t, v).map { it.ibiMs }
        assertTrue("found ${ibis.size}", ibis.size >= 85)
        val inner = ibis.drop(2).dropLast(2)
        for (ms in inner) assertTrue("ibi $ms", abs(ms - 800) <= 12 || abs(ms - 900) <= 12)
        // RMSSD of alternating 800/900 is 100 ms
        val diffs = inner.zipWithNext { a, b -> (b - a).toDouble() }
        val rmssd = sqrt(diffs.sumOf { it * it } / diffs.size)
        assertEquals(100.0, rmssd, 10.0)
    }

    @Test
    fun session_runsThroughTheSameMathsAsWatchReadings() {
        val gaps = List(150) { 850 + (if (it % 3 == 0) 40 else -20) }
        val (t, v) = syntheticFrames(gaps)
        val (s, ibis) = CameraPulse.session("c1", 1_000L, 120, CameraPulse.beats(t, v))
        assertTrue(s.isCamera)
        assertEquals("Phone camera", s.getTriggerLabel())
        assertEquals(71, s.heartRateAvg, 2)
        val r = ReadingRecalc.recalc(s, ibis, 0.25, Double.MAX_VALUE)
        assertTrue("rmssd ${r.rmssdStandard}", r.rmssdStandard > 30f && r.rmssdStandard < 80f)
        assertFalse(r.isLowQuality)
    }

    @Test
    fun dropMissedAndSplit_removesDoubledAndSplitBeatsAndBreaksAdjacency() {
        val ms = listOf(800, 810, 790, 1600, 805, 400, 395, 800, 820, 790, 800)
        val ibis = ms.mapIndexed { i, m -> com.pulsehrv.app.RawIbi(i, m) }
        val kept = CameraPulse.dropMissedAndSplit(ibis)
        assertEquals(listOf(0, 1, 2, 4, 7, 8, 9, 10), kept.map { it.seq })
    }

    @Test
    fun finger_detectsCoveredLens() {
        assertEquals(CameraPulse.Finger.ON_LENS, CameraPulse.finger(meanY = 90.0, meanV = 200.0))
        assertEquals(CameraPulse.Finger.NO_FINGER, CameraPulse.finger(meanY = 120.0, meanV = 130.0))
        assertEquals(CameraPulse.Finger.NO_FINGER, CameraPulse.finger(meanY = 10.0, meanV = 200.0))
        assertEquals(CameraPulse.Finger.TOO_BRIGHT, CameraPulse.finger(meanY = 250.0, meanV = 160.0))
    }

    @Test
    fun pulseTooWeak_flagsFlatSignalOnly() {
        val (_, v) = syntheticFrames(List(10) { 850 })
        assertFalse(CameraPulse.pulseTooWeak(v.toList()))
        assertTrue(CameraPulse.pulseTooWeak(List(200) { 180f }))
    }

    @Test
    fun pairedWatchReading_picksClosestWatchReadingWithinFourMinutes() {
        val cam = MeasurementSession(id = "c", timestamp = 1_000_000L, triggerType = MeasurementSession.CAMERA_TRIGGER)
        val near = MeasurementSession(id = "w1", timestamp = 1_180_000L)
        val far = MeasurementSession(id = "w2", timestamp = 1_600_000L)
        assertEquals("w1", CameraPulse.pairedWatchReading(cam, listOf(far, near, cam))?.id)
        assertNull(CameraPulse.pairedWatchReading(cam, listOf(far, cam)))
    }

    private fun assertEquals(expected: Int, actual: Int, tol: Int) =
        assertTrue("expected $expected±$tol, got $actual", abs(expected - actual) <= tol)
}
