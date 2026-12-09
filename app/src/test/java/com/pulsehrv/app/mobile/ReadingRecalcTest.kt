package com.pulsehrv.app.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingRecalcTest {

    @Test
    fun parse_readsSeqMsPairsAndSkipsJunk() {
        val r = ReadingRecalc.parse("0:800,1:790,x,3:810,4:")
        assertEquals(listOf(0 to 800, 1 to 790, 3 to 810), r.map { it.seq to it.ibiMs })
    }

    @Test
    fun recalc_widerToleranceKeepsMoreBeats() {
        // 1020 is +27.5 % vs the local median: removed at 25 %, kept at 30 %
        val raw = listOf(800, 790, 810, 1020, 805, 795, 800).mapIndexed { i, v -> "$i:$v" }.joinToString(",")
        val ibis = SessionIbiEntity("s1", raw, 7, 75)
        val narrow = ReadingRecalc.filter(ibis, 0.25)
        val wide = ReadingRecalc.filter(ibis, 0.30)
        assertEquals(6, narrow.validIbiCount)
        assertEquals(7, wide.validIbiCount)
    }

    @Test
    fun recalc_updatesRmssdAndMovesEnergyWithIt() {
        val raw = (0 until 200).joinToString(",") { "$it:${if (it % 2 == 0) 800 else 860}" }
        val ibis = SessionIbiEntity("s1", raw, 200, 72)
        val old = MeasurementSession(id = "s1", rmssdStandard = 20f, energyWelltory = 50)
        val new = ReadingRecalc.recalc(old, ibis, 0.25, Double.MAX_VALUE)
        assertEquals(60f, new.rmssdStandard, 0.1f)
        // Beats alternating 800/860 are a 0.6 Hz rhythm outside the LF/HF bands
        val spectral = com.pulsehrv.app.HrvSpectrum.analyze(ReadingRecalc.filter(ibis, 0.25).cleaned, ReadingRecalc.parse(raw))
        assertEquals(com.pulsehrv.app.EnergyIndex.score(60f, spectral.totalPower), new.energyWelltory)
        assertEquals(com.pulsehrv.app.HrvMaths.VERSION, new.mathsVersion)
        val capped = ReadingRecalc.recalc(old, ibis, 0.25, 50.0)
        assertEquals(50f, capped.rmssdStandard, 0.1f)
    }

    @Test
    fun detrendedSdnn_isZeroForFlatSeries() {
        assertEquals(0f, ReadingRecalc.detrendedSdnn(List(20) { 800 }), 0.001f)
        assertTrue(ReadingRecalc.detrendedSdnn(List(20) { if (it % 2 == 0) 780 else 820 }) > 0f)
    }

    @Test
    fun sdnn_isPlainSdAndKeepsSlowDrift() {
        // Slow drift 700 -> 800 ms with no beat-to-beat change: standard SDNN must see it (~29 ms);
        // the old 7-beat detrended version reported ~0.
        assertEquals(29.3f, ReadingRecalc.detrendedSdnn(List(101) { 700 + it }), 0.2f)
        // Sample SD of 2,4,4,4,5,5,7,9 is 2.14
        assertEquals(2.1f, ReadingRecalc.detrendedSdnn(listOf(2, 4, 4, 4, 5, 5, 7, 9)), 0.05f)
    }

    @Test
    fun recalc_takesEnergyAndBreathingFromTheSpectrum() {
        // 15 breaths/min plus a 0.1 Hz wave, 200 beats
        var t = 0.0
        val raw = (0 until 200).joinToString(",") { i ->
            val v = (900 + 40 * kotlin.math.sin(2 * Math.PI * 0.25 * t) + 30 * kotlin.math.sin(2 * Math.PI * 0.1 * t + 1)).toInt()
            t += v / 1000.0
            "$i:$v"
        }
        val ibis = SessionIbiEntity("s1", raw, 200, 67)
        val old = MeasurementSession(id = "s1", rmssdStandard = 40f, energyWelltory = 50, breathingRateAvg = 6f)
        val new = ReadingRecalc.recalc(old, ibis, 0.25, Double.MAX_VALUE)
        val spectral = com.pulsehrv.app.HrvSpectrum.analyze(ReadingRecalc.filter(ibis, 0.25).cleaned, ReadingRecalc.parse(raw))
        assertTrue(spectral.totalPower > 1000f)
        assertEquals(com.pulsehrv.app.EnergyIndex.score(new.rmssdStandard, spectral.totalPower), new.energyWelltory)
        assertEquals(15f, new.breathingRateAvg, 0.3f)
        assertEquals(com.pulsehrv.app.HrvMaths.VERSION, new.mathsVersion)
        // Stress is recomputed too, with the shared robust index
        val si = com.pulsehrv.app.StressIndex.baevsky(ReadingRecalc.filter(ibis, 0.25).cleanedIbis).si
        assertEquals(si, new.baevskySi)
        assertEquals(com.pulsehrv.app.StressIndex.percent(si), new.stressBaevsky)
        // Merging keeps the user's tags and takes every computed value
        val merged = ReadingRecalc.mergeMetrics(old.copy(tags = "coffee"), new)
        assertEquals("coffee", merged.tags)
        assertEquals(new.copy(tags = "coffee"), merged)
    }
}
