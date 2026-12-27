package com.pulsehrv.app.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Test

class WatchScheduleTest {
    private val h = 3_600_000L

    @Test fun restartsOnlyAfterALongSilence() {
        assertEquals(listOf("30M", "1H"), WatchSchedule.restart("1H", 0, 3 * h))
        assertEquals(listOf("1H", "30M"), WatchSchedule.restart("30M", 0, 9 * h))
        assertEquals(emptyList<String>(), WatchSchedule.restart("1H", 0, 2 * h))
        assertEquals(emptyList<String>(), WatchSchedule.restart("OFF", 0, 9 * h))
        assertEquals(emptyList<String>(), WatchSchedule.restart("1H", null, 9 * h))
    }
}
