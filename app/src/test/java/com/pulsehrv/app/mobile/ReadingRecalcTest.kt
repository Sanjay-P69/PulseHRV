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
        assertEquals(70, new.energyWelltory) // +40 ms RMSSD x 0.5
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
}
