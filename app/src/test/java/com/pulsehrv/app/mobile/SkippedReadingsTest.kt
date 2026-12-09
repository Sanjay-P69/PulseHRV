package com.pulsehrv.app.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class SkippedReadingsTest {
    @Test fun parsesWatchLogSortedAndSkipsJunk() {
        val s = SkippedReadings.parse("2000|OFF_BODY;bad;1000|CHARGING;3000|")
        assertEquals(listOf(1000L, 2000L, 3000L), s.map { it.timestamp })
        assertEquals("CHARGING", s[0].reason)
        assertEquals("UNKNOWN", s[2].reason)
    }

    @Test fun rangeIsHalfOpen() {
        val s = SkippedReadings.parse("1000|A;2000|B;3000|C")
        assertEquals(listOf("A", "B"), SkippedReadings.inRange(s, 1000, 3000).map { it.reason })
    }

    @Test fun emptyLogIsEmpty() = assertEquals(0, SkippedReadings.parse("").size)
}
