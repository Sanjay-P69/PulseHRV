package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.strap.NightPlan
import com.pulsehrv.app.mobile.strap.EcgFrame
import org.junit.Assert.*
import org.junit.Test

class ReadingContextTest {
    private val h = 3_600_000L

    @Test fun ecgSamplesAreSigned() {
        val v = ByteArray(16); v[10] = 0xE8.toByte(); v[11] = 0x03; v[13] = 0x18; v[14] = 0xFC.toByte(); v[15] = 0xFF.toByte()
        assertArrayEquals(intArrayOf(1000, -1000), EcgFrame.parse(v))
        assertNull(EcgFrame.parse(ByteArray(5)))
    }

    @Test fun aQuietLinkIsRemadeAndAHeartOnlyDeviceIsKnown() {
        val w = com.pulsehrv.app.mobile.strap.StrapWatch
        assertFalse(w.stale(100_000, 90_000, 0))
        assertTrue(w.stale(100_000, 60_000, 50_000))
        assertTrue(w.heartOnly(40_000, 1_000, 0))
        assertFalse(w.heartOnly(40_000, 1_000, 5_000))
        assertFalse(w.heartOnly(40_000, 0, 0))
    }

    @Test fun aRecordingFromTheStrapStandsForTheLivePieces() {
        val m = com.pulsehrv.app.mobile.strap.StrapMemory
        assertEquals(1_700_000_000_000L, m.startOf(m.idFor(1_700_000_000_123L)))
        assertEquals(1_700_000_000_000L, m.startOf("/PHRV1700000000/SAMPLES.BPB"))
        assertNull(m.startOf("/20261230/E/101010/SAMPLES.BPB"))
        assertEquals(listOf(0, 1, 2), m.beats(listOf(900, 900, 900)).second)
        val evening = com.pulsehrv.app.mobile.strap.NightPlan.nextStart(0)
        assertEquals("Night", m.kindFor(evening, evening + 7 * h))
        assertEquals("Memory", m.kindFor(evening, evening + h))
        assertEquals("Memory", m.kindFor(evening - 12 * h, evening - 9 * h))
        fun night(from: Long, to: Long, memory: Boolean) = com.pulsehrv.app.mobile.strap.StrapSession(from, to, "Night", emptyList(), memory = memory)
        val live = night(0, h, false); val later = night(3 * h, 4 * h, false); val whole = night(0, 2 * h, true)
        assertEquals(listOf(later, whole), com.pulsehrv.app.mobile.strap.preferMemory(listOf(live, later, whole)))
    }

    @Test fun nightEndsInTheMorningOrWhenTheStrapComesOff() {
        val start = NightPlan.nextStart(0)
        assertFalse(NightPlan.over(start, start + h, start + h))
        // Put on late is still waited for; given up at 2 am only with no beat at all.
        assertFalse(NightPlan.over(start, 0, start + 3 * h))
        assertTrue(NightPlan.over(start, 0, start + 5 * h))
        // A silence in the night is waited out; in the morning it ends the recording.
        assertFalse(NightPlan.over(start, start + h, start + 4 * h))
        assertTrue(NightPlan.over(start, start + h, start + 8 * h))
        // Started by hand in the afternoon: an hour of silence ends it.
        val day = start - 7 * h
        assertTrue(NightPlan.over(day, day + h / 6, day + 2 * h))
        assertTrue(NightPlan.over(start, start + 12 * h, start + 12 * h))
    }
}
