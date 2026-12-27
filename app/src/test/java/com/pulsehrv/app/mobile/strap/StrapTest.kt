package com.pulsehrv.app.mobile.strap

import com.pulsehrv.app.mobile.MeasurementSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StrapTest {
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private fun watch(id: String, t: Long, rmssd: Float = 30f) = MeasurementSession(id = id, timestamp = t, rmssdStandard = rmssd)
    private fun strap(id: String, t: Long, weak: Boolean = false) =
        MeasurementSession(id = id, timestamp = t, rmssdStandard = 40f, sensorSource = StrapPairs.SOURCE, isLowQuality = weak)

    @Test fun readsHeartRateAndBeatIntervals() {
        // flags: contact supported and detected, R-R present; 60 bpm; 1024 and 512 ticks.
        assertEquals(HeartRatePacket(60, listOf(1000, 500), true), HeartRatePacket.parse(bytes(0x16, 60, 0, 4, 0, 2)))
        assertEquals(false, HeartRatePacket.parse(bytes(0x04, 60))!!.contact)
        assertNull(HeartRatePacket.parse(bytes(0x00)))
    }

    @Test fun onlyTheStrapCountsForTheSameMoment() {
        val all = listOf(strap("p", 180_000), watch("w", 185_000), watch("later", 600_000))
        assertEquals(listOf("p", "later"), StrapPairs.counted(all).map { it.id })
        assertEquals("w", StrapPairs.watchFor(all[0], all)!!.id)
        assertEquals(StrapPairs.Difference(1, 10), StrapPairs.difference(all))
    }

    @Test fun aWeakStrapReadingReplacesNothing() {
        val all = listOf(strap("p", 0, weak = true), watch("w", 0))
        assertEquals(2, StrapPairs.counted(all).size)
    }

    @Test fun aReadingIsStampedAtItsEndAndKeepsGaps() {
        val (s, b) = StrapReading.session("p", 0, 180, listOf(com.pulsehrv.app.RawIbi(0, 1000), com.pulsehrv.app.RawIbi(2, 1000)), false)
        assertEquals(180_000, s.timestamp)
        assertEquals(3, b.totalBeats)
    }
}
