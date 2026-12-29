package com.pulsehrv.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeMirrorTest {
    private val running = PracticeMirror.Practice("Calm", endMs = 100_000L, paused = false, pausedLeftSec = 0, heardMs = 0L)

    @Test fun aPracticeIsForgottenShortlyAfterItsTime() {
        assertFalse(PracticeMirror.over(running, 90_000L))
        assertFalse(PracticeMirror.over(running, 110_000L))
        assertTrue(PracticeMirror.over(running, 120_000L))
    }

    @Test fun aPausedOneIsKeptForHalfAnHour() {
        val paused = running.copy(paused = true)
        assertFalse(PracticeMirror.over(paused, 20 * 60_000L))
        assertTrue(PracticeMirror.over(paused, 31 * 60_000L))
    }
}