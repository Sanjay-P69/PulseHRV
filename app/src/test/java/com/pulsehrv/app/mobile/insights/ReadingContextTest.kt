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

    @Test fun nightEndsInTheMorningOrWhenTheStrapComesOff() {
        val start = NightPlan.nextStart(0)
        assertFalse(NightPlan.over(start, start + h, start + h))
        assertTrue(NightPlan.over(start, 0, start + 4 * h))
        assertTrue(NightPlan.over(start, start + h, start + 3 * h))
        assertTrue(NightPlan.over(start, start + 12 * h, start + 12 * h))
    }
}
