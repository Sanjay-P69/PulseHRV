package com.pulsehrv.app

import org.junit.Assert.assertEquals
import org.junit.Test

/** Batched sensor data: only points from the reading itself, each once. */
class IbiBatchWindowTest {
    private val start = 1_796_805_000_000L

    @Test fun dropsPointsFromBeforeTheReading() {
        val pts = listOf(start - 60_000, start - 1, start, start + 1000, start + 2000)
        var last = 0L
        val kept = pts.filter { SamsungIbiTracker.accept(it, start, last).also { ok -> if (ok) last = it } }
        assertEquals(listOf(start, start + 1000, start + 2000), kept)
    }

    @Test fun dropsRepeatedBatch() {
        val pts = listOf(start + 1000, start + 2000, start + 1000, start + 2000, start + 3000)
        var last = 0L
        val kept = pts.filter { SamsungIbiTracker.accept(it, start, last).also { ok -> if (ok) last = it } }
        assertEquals(listOf(start + 1000, start + 2000, start + 3000), kept)
    }

    @Test fun keepsPointsWithUnknownClock() =
        assertEquals(true, SamsungIbiTracker.accept(12345L, start, 0L))
}
