package com.pulsehrv.app.mobile

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LookForWatchTest {
    private val now = 1_000_000L

    @Test fun looksAtOnceWhenTheAppOpens() = assertTrue(TelemetryRepository.shouldLookForWatch(connected = false, switchedOff = false, now = now, lastLookMs = 0))
    @Test fun notTooOften() {
        assertFalse(TelemetryRepository.shouldLookForWatch(false, false, now, now - 4_000))
        assertTrue(TelemetryRepository.shouldLookForWatch(false, false, now, now - 12_000))
    }
    @Test fun notWhenConnectedOrSwitchedOffOnTheWatch() {
        assertFalse(TelemetryRepository.shouldLookForWatch(true, false, now, 0))
        assertFalse(TelemetryRepository.shouldLookForWatch(false, true, now, 0))
    }
}
