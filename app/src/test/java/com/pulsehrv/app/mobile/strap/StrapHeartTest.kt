package com.pulsehrv.app.mobile.strap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StrapHeartTest {
    private val start = 1_000_000_000L
    /** Steady 100 beats a minute for [minutes], with a missed beat now and then. */
    private fun recording(minutes: Int): StrapSession {
        var ms = 0
        val beats = (0 until minutes * 100).map { i -> val v = if (i % 50 == 7) 1200 else 600; ms += v; listOf(i, v, ms / 1000) }
        return StrapSession(start, start + ms, "Memory", beats)
    }

    @Test fun aMemoryRecordingCountsAsTheExercise() {
        val span = start to start + 5 * 60_000L
        val found = StrapHeart.forWorkouts(emptyList(), listOf(recording(6)), listOf(span)).single()
        assertTrue(found.samples.size > 250)
        // The doubled gaps are thrown out, so they do not drag the heart rate down.
        assertTrue(found.samples.all { it[1] == 100 })
    }

    @Test fun anExerciseRecordedAsSuchIsKept() {
        val mine = StrapExercise(start, start + 300_000L, (0..299).map { listOf(it, 120) })
        assertEquals(listOf(mine), StrapHeart.forWorkouts(listOf(mine), listOf(recording(6)), listOf(start to start + 300_000L)))
    }

    @Test fun aRecordingAtAnotherTimeIsLeftOut() {
        assertTrue(StrapHeart.forWorkouts(emptyList(), listOf(recording(6)), listOf(start + 3_600_000L to start + 3_900_000L)).isEmpty())
    }

    @Test fun aSuddenFalseDropIsLeftOut() {
        val samples = (0..120).map { listOf(it, if (it in 60..63) 46 else 135) }
        assertEquals(List(117) { 135 }, StrapHeart.steady(samples).map { it[1] })
    }

    @Test fun aRealFallInHeartRateIsKept() {
        val samples = (0..180).map { listOf(it, 160 - it / 3) }
        assertEquals(samples, StrapHeart.steady(samples))
    }

    @Test fun recordingsOfTheSameTimeGiveOneFigureASecond() {
        val first = listOf(1_000L to 60, 2_000L to 61)
        assertEquals(listOf(1_000L to 60, 2_000L to 61, 3_000L to 72), StrapHeart.joined(listOf(first, listOf(2_000L to 90, 3_000L to 72))))
    }
}
