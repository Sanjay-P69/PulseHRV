package com.pulsehrv.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Golden tests for the shared spectrum, breathing rate and Energy index (fix 1).
 * Expected values come from tools/hrv-reference/golden_fix1.py (the Python twin, checked
 * against the NeuroKit2/Kubios method) and from the known truth of the test signal:
 * a sine of amplitude A ms has band power A²/2 ms².
 */
class HrvSpectrumTest {

    /** 200 beats: 900 ms + breathing sine (rsaHz) + 0.1 Hz blood-pressure wave. Same as golden_fix1.det. */
    private fun det(n: Int = 200, rsa: Double = 40.0, rsaHz: Double = 0.25, lf: Double = 30.0): List<RawIbi> {
        var t = 0.0
        return (0 until n).map { i ->
            val v = (900 + rsa * sin(2 * PI * rsaHz * t) + lf * sin(2 * PI * 0.1 * t + 1)).roundToInt()
            t += v / 1000.0
            RawIbi(i, v)
        }
    }

    private fun near(expected: Double, actual: Float, pct: Double) =
        assertEquals("expected $expected ±$pct %, got $actual", expected, actual.toDouble(), expected * pct / 100)

    @Test
    fun clean_matchesTwinAndTruth() {
        val beats = det()
        val r = HrvSpectrum.analyze(beats, beats)
        near(450.0, r.lf, 2.0)    // truth 30²/2 = 450
        near(787.6, r.hf, 2.0)    // truth 40²/2 = 800
        near(0.57, r.lfHf, 3.0)
        assertEquals(15.0f, HrvSpectrum.breathingRate(beats, beats), 0.3f)
    }

    @Test
    fun removedBeats_keepTheirPlaceInTime() {
        val raw = det().filter { it.seq != 120 }               // rejected at the sensor
        val kept = raw.filter { it.seq != 50 && it.seq != 51 } // removed by the beat filter
        val r = HrvSpectrum.analyze(kept, raw)
        near(470.56, r.lf, 2.0)
        near(775.0, r.hf, 2.0)
        assertEquals(15.0f, HrvSpectrum.breathingRate(kept, raw), 0.3f)
    }

    @Test
    fun breathing_isNotFooledByTheBloodPressureWave() {
        // Strong 0.1 Hz wave (50 ms) and weaker breathing at 18/min: the old estimator said 6.0
        val beats = det(rsa = 25.0, rsaHz = 0.3, lf = 50.0)
        assertEquals(18.0f, HrvSpectrum.breathingRate(beats, beats), 0.3f)
        val r = HrvSpectrum.analyze(beats, beats)
        near(1246.34, r.lf, 2.0)
        near(299.9, r.hf, 2.0)
    }

    @Test
    fun tooShort_givesNothingInsteadOfAGuess() {
        val beats = det(n = 40) // about 36 s
        val r = HrvSpectrum.analyze(beats, beats)
        assertEquals(0f, r.lfHf)
        assertEquals(0f, r.totalPower)
        assertEquals(0f, HrvSpectrum.breathingRate(det(n = 20), det(n = 20)))
    }

    @Test
    fun energy_keepsTheOldScaleForATypicalReading() {
        // Old formula gave 35 + 0.5·40 + 0.05·√(old power, about 67 × the ms² value); the new one must match.
        assertEquals(69, EnergyIndex.score(rmssd = 40f, totalPowerMs2 = 1237f))
        assertEquals(35, EnergyIndex.score(rmssd = 0f, totalPowerMs2 = 0f))
        assertEquals(85, EnergyIndex.score(rmssd = 200f, totalPowerMs2 = 20000f))
        assertTrue(EnergyIndex.score(50f, 1000f) > EnergyIndex.score(30f, 1000f))
    }

    @Test
    fun breathing_noRealPeak_givesNothing() {
        // Only the 0.1 Hz wave, no breathing rhythm: the HF maximum is the band edge, not a peak.
        // (Review found the old parabola step returned -0.8 to 258 /min for such spectra.)
        val beats = det(rsa = 0.0, lf = 50.0)
        assertEquals(0f, HrvSpectrum.breathingRate(beats, beats))
    }

    @Test
    fun breathing_slowPacedBreathing_givesNothingInsteadOfAWrongRate() {
        // 6 breaths/min (0.1 Hz) with a large swing: can't be told from the blood-pressure wave
        val beats = det(rsa = 80.0, rsaHz = 0.1, lf = 0.0)
        assertEquals(0f, HrvSpectrum.breathingRate(beats, beats))
    }

    @Test
    fun breathing_alwaysInsideTheBand() {
        for (hz in listOf(0.16, 0.2, 0.3, 0.38)) {
            val beats = det(rsaHz = hz)
            val br = HrvSpectrum.breathingRate(beats, beats)
            assertEquals("at $hz Hz", (hz * 60).toFloat(), br, 0.4f)
        }
    }

    @Test
    fun energy_withoutSpectrum_usesTypicalPowerSoItDoesNotDrop() {
        // A 30 s reading has no spectrum: Energy must stay close to a full reading's (here 69)
        assertEquals(EnergyIndex.score(40f, 0.85f * 40f * 40f), EnergyIndex.score(40f, 0f))
        assertTrue(EnergyIndex.score(40f, 0f) in 66..72)
    }

    @Test
    fun between30And50Seconds_breathingOnly() {
        val beats = det(n = 45) // about 40 s
        val r = HrvSpectrum.analyze(beats, beats)
        assertEquals(0f, r.totalPower)
        assertEquals(15f, r.breathingRate, 1.0f)
    }
}
