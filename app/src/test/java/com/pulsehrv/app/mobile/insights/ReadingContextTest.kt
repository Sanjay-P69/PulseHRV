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
