package com.pulsehrv.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class IbiArtifactFilterTest {

    private fun seqOf(vararg ibis: Int) = ibis.mapIndexed { i, v -> RawIbi(i, v) }

    /** A clean ~75 bpm series with gentle respiratory variation. */
    private fun cleanSeries(n: Int, base: Int = 800, amp: Double = 30.0): List<Int> =
        (0 until n).map { (base + amp * sin(2 * PI * it / 5.0)).roundToInt() }

    @Test
    fun hrGate_rejectsOutside30PercentOfAnchor() {
        // anchor = 60000 / 75 = 800 ms -> gate 560..1040
        val r = IbiArtifactFilter.filter(seqOf(800, 550, 810, 1050, 790), 5, 75)
        assertEquals(listOf(800, 810, 790), r.cleanedIbis)
    }

    @Test
    fun hrGate_isClampedTo350And1500() {
        // anchor = 60000 / 200 = 300 ms -> 210..390 clamped to 350..390
        val r = IbiArtifactFilter.filter(seqOf(340, 360, 370, 380), 4, 200)
        assertEquals(listOf(360, 370, 380), r.cleanedIbis)
        // anchor = 60000 / 35 = 1714 ms -> 1200..2228 clamped to 1200..1500
        val r2 = IbiArtifactFilter.filter(seqOf(1450, 1490, 1550, 1480), 4, 35)
        assertEquals(listOf(1450, 1490, 1480), r2.cleanedIbis)
    }

    @Test
    fun medianFilter_rejectsBeatsMoreThan20PercentFromLocalMedian() {
        // 1000 passes the HR gate (anchor 800 -> up to 1040) but is +25% vs local median 800
        val r = IbiArtifactFilter.filter(seqOf(800, 790, 810, 1000, 805, 795, 800), 7, 75, tolerance = 0.20)
        assertFalse(r.cleanedIbis.contains(1000))
        assertEquals(6, r.validIbiCount)
    }

    @Test
    fun medianFilter_toleranceSettingControlsWhatIsKept() {
        // 1020 is +27.5% vs local median 800: removed at 20% and 25%, kept at 30%
        val ibis = seqOf(800, 790, 810, 1020, 805, 795, 800)
        assertFalse(IbiArtifactFilter.filter(ibis, 7, 75, tolerance = 0.20).cleanedIbis.contains(1020))
        assertFalse(IbiArtifactFilter.filter(ibis, 7, 75, tolerance = 0.25).cleanedIbis.contains(1020))
        assertTrue(IbiArtifactFilter.filter(ibis, 7, 75, tolerance = 0.30).cleanedIbis.contains(1020))
    }

    @Test
    fun defaultTolerance_is25Percent() {
        assertEquals(0.25, IbiArtifactFilter.DEFAULT_MEDIAN_TOLERANCE, 1e-9)
    }

    @Test
    fun rmssd_clipCapsLargeSuccessiveDifferences() {
        val pairs = listOf(800 to 1000, 1000 to 800) // differences of 200 ms
        assertEquals(200f, IbiArtifactFilter.rmssd(pairs), 0.001f)
        assertEquals(150f, IbiArtifactFilter.rmssd(pairs, clipMs = 150.0), 0.001f)
        assertEquals(200f, IbiArtifactFilter.rmssd(pairs, clipMs = 250.0), 0.001f)
    }

    @Test
    fun rmssd_neverBridgesARemovedArtifact() {
        // 1000 is removed; 810 -> 805 are NOT originally consecutive and must not form a pair
        val r = IbiArtifactFilter.filter(seqOf(800, 790, 810, 1000, 805, 795, 800), 7, 75, tolerance = 0.20)
        val expectedPairs = listOf(800 to 790, 790 to 810, 805 to 795, 795 to 800)
        assertEquals(expectedPairs, r.consecutivePairs)
        val diffs = listOf(-10.0, 20.0, -10.0, 5.0)
        val expected = sqrt(diffs.sumOf { it * it } / diffs.size).toFloat()
        assertEquals(expected, IbiArtifactFilter.rmssd(r.consecutivePairs), 0.001f)
    }

    @Test
    fun rmssd_respectsSourceRejectedBeatGaps() {
        // seq 2 was rejected at the sensor (ibiStatus != 0): 790 (seq1) and 810 (seq3) are not adjacent
        val raw = listOf(RawIbi(0, 800), RawIbi(1, 790), RawIbi(3, 810), RawIbi(4, 805))
        val r = IbiArtifactFilter.filter(raw, totalBeatCount = 5, sensorHrAvg = 75)
        assertEquals(listOf(800 to 790, 810 to 805), r.consecutivePairs)
        assertEquals(0.2f, r.artifactRatio, 0.0001f)
    }

    @Test
    fun qualityGate_flagsTooFewValidIbis() {
        val ibis = cleanSeries(99)
        val r = IbiArtifactFilter.filter(seqOf(*ibis.toIntArray()), 99, 75)
        assertEquals(99, r.validIbiCount)
        assertTrue(r.isLowQuality)
    }

    @Test
    fun qualityGate_flagsHighArtifactRatio() {
        // 150 clean beats, but the sensor reported 210 beats in total -> ratio 60/210 = 0.286
        val ibis = cleanSeries(150)
        val r = IbiArtifactFilter.filter(seqOf(*ibis.toIntArray()), 210, 75)
        assertTrue(r.artifactRatio > 0.25f)
        assertTrue(r.isLowQuality)
    }

    @Test
    fun qualityGate_passesCleanSession() {
        val ibis = cleanSeries(200)
        val r = IbiArtifactFilter.filter(seqOf(*ibis.toIntArray()), 200, 75)
        assertEquals(200, r.validIbiCount)
        assertEquals(0f, r.artifactRatio, 0.0001f)
        assertFalse(r.isLowQuality)
    }

    @Test
    fun meanIbi_isFromCleanedIbisAndConsistentWithHr() {
        val ibis = cleanSeries(180).toMutableList()
        ibis[50] = 400; ibis[120] = 1400 // artifacts that would skew a raw mean
        val r = IbiArtifactFilter.filter(seqOf(*ibis.toIntArray()), 180, 75)
        val expectedMean = r.cleanedIbis.average().roundToInt()
        assertEquals(expectedMean, r.meanIbiMs)
        assertEquals((60000.0 / r.meanIbiMs).roundToInt(), r.consistentHrAvg)
        // heartRateAvg derived this way round-trips to meanIbi within rounding
        assertTrue(abs(60000.0 / r.consistentHrAvg - r.meanIbiMs) < 12)
    }

    @Test
    fun emptyInput_isLowQuality() {
        val r = IbiArtifactFilter.filter(emptyList(), 0, 70)
        assertEquals(0, r.validIbiCount)
        assertTrue(r.isLowQuality)
    }

    @Test
    fun breathingRate_findsRsaFrequencyNotLowestBin() {
        // 15 breaths/min (0.25 Hz) RSA on a 75 bpm tachogram, plus slow drift that fooled the old estimator
        val ibis = mutableListOf<Int>()
        var t = 0.0
        while (t < 180.0) {
            val v = 800 + 40 * sin(2 * PI * 0.25 * t) + 60 * sin(2 * PI * 0.02 * t)
            ibis.add(v.roundToInt())
            t += v / 1000.0
        }
        val beats = ibis.mapIndexed { i, v -> RawIbi(i, v) }
        val rate = HrvSpectrum.breathingRate(beats, beats)
        assertEquals(15f, rate, 1.0f)
    }
}
