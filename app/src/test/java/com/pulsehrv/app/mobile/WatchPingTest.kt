package com.pulsehrv.app.mobile

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone used to wake the watch's reading service every 16 s all day (seen 21 Dec): now at most every 10 minutes. */
class WatchPingTest {
    @Test fun notMoreThanOnceInTenMinutes() {
        val t = 1_000_000_000L
        assertTrue(TelemetryRepository.shouldPingWatch(t, 0L))
        assertFalse(TelemetryRepository.shouldPingWatch(t + 16_000L, t))
        assertFalse(TelemetryRepository.shouldPingWatch(t + 9 * 60_000L, t))
        assertTrue(TelemetryRepository.shouldPingWatch(t + 10 * 60_000L, t))
    }
}
