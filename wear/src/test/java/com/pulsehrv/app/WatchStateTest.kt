package com.pulsehrv.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchStateTest {
    @Test fun energyBandsMatchTile() {
        assertEquals("Calm", WatchState.of(80).title)
        assertEquals("Balanced", WatchState.of(65).title)
        assertEquals("Busy", WatchState.of(45).title)
        assertEquals("Strained", WatchState.of(44).title)
    }

    @Test fun symbolsNotColourOnly() {
        assertEquals("●", WatchState.of(90).symbol)
        assertEquals("◆", WatchState.of(50).symbol)
        assertEquals("▲", WatchState.of(10).symbol)
    }

    @Test fun lastSkipNewestWithinDay() {
        val now = 100L * 3600_000L
        val log = "${now - 30 * 3600_000L}|CHARGING;${now - 3600_000L}|OFF_BODY;${now - 7200_000L}|BUSY"
        assertEquals(now - 3600_000L to "OFF_BODY", WatchState.lastSkip(log, now))
        assertNull(WatchState.lastSkip("${now - 30 * 3600_000L}|CHARGING", now))
    }
}
