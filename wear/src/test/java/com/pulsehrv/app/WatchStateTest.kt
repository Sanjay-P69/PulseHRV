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

    /** The watch face colours the state word by this step, so it must change exactly where the word does. */
    @Test fun stepFollowsTheWord() {
        val words = mapOf(1 to "Strained", 2 to "Busy", 3 to "Balanced", 4 to "Calm")
        for (energy in 0..100) assertEquals(words[WatchState.step(energy)], WatchState.of(energy).title)
    }

    @Test fun symbolsNotColourOnly() {
        assertEquals("●", WatchState.of(90).symbol)
        assertEquals("◆", WatchState.of(50).symbol)
        assertEquals("▲", WatchState.of(10).symbol)
    }

    @Test fun wordsForIntervalAndSkips() {
        assertEquals("Every hour", WatchState.intervalTitle("1H"))
        assertEquals("Every 30 min", WatchState.intervalTitle("30M"))
        assertEquals("At night", WatchState.intervalTitle("NIGHT"))
        assertEquals("Watch was charging", WatchState.skipSentence("CHARGING"))
        assertEquals("Watch was busy", WatchState.skipSentence("BUSY"))
        assertEquals("Something", WatchState.skipSentence("SOMETHING"))
    }

    @Test fun lastSkipNewestWithinDay() {
        val now = 100L * 3600_000L
        val log = "${now - 30 * 3600_000L}|CHARGING;${now - 3600_000L}|OFF_BODY;${now - 7200_000L}|BUSY"
        assertEquals(now - 3600_000L to "OFF_BODY", WatchState.lastSkip(log, now))
        assertNull(WatchState.lastSkip("${now - 30 * 3600_000L}|CHARGING", now))
    }
}
