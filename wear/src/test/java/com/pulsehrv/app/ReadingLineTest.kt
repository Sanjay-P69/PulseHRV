package com.pulsehrv.app

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingLineTest {
    @Test fun pointsStartAfterThirtySecondsAndComeEveryFewSeconds() {
        var l = ReadingLine.add(emptyList(), 1_000, 40f, 29)
        assertEquals(emptyList<Pair<Long, Int>>(), l)
        l = ReadingLine.add(l, 31_000, 40.6f, 30)
        l = ReadingLine.add(l, 32_000, 45f, 31)
        l = ReadingLine.add(l, 35_000, 45f, 34)
        l = ReadingLine.add(l, 40_000, 0f, 39)
        assertEquals(listOf(31_000L to 40, 35_000L to 45), l)
    }

    @Test fun aReadingJustAskedForShowsAsRunningUntilTheServiceSaysSo() {
        val idle = ServiceSnapshot()
        val shown = startingSnapshot(idle, 1_000L to 300, 2_000)
        assertEquals(true, shown.isMeasuring)
        assertEquals(300, shown.beatTarget)
        assertEquals(idle, startingSnapshot(idle, null, 2_000))
        assertEquals(idle, startingSnapshot(idle, 1_000L to 0, 1_000 + STARTING_MS))
    }
}
