package com.pulsehrv.app.mobile.strap

import org.junit.Assert.*
import org.junit.Test

class StrapViewsTest {
    @Test fun aNightIsCutIntoFiveMinuteSteps() {
        // Ten minutes of one beat a second, then a short tail that is too small to use.
        val beats = (0 until 650).map { listOf(it, if (it % 2 == 0) 990 else 1010, it) }
        val w = StrapSession(1_000_000L, 1_650_000L, "Night", beats).windows()
        assertEquals(listOf(1_000_000L, 1_300_000L), w.map { it.time })
        assertEquals(60, w.first().heart)
        assertEquals(20, w.first().hrv)
    }

    @Test fun aCutOrJoinedNightKeepsTheClockTimes() {
        fun piece(start: Long, n: Int) = StrapSession(start, start + n * 1000L, "Night", (0 until n).map { listOf(it, 1000, it) })
        val cut = piece(0L, 1200).between(600_000L, 1_200_000L).windows()
        assertEquals(listOf(600_000L, 900_000L), cut.map { it.time })
        val joined = piece(0L, 300).joined(listOf(piece(3_600_000L, 300))).windows()
        assertEquals(listOf(0L, 3_600_000L), joined.map { it.time })
    }
}
