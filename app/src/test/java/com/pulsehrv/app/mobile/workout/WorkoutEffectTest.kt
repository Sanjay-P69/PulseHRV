package com.pulsehrv.app.mobile.workout

import com.pulsehrv.app.mobile.workout.WorkoutEffect.Drop
import com.pulsehrv.app.mobile.workout.WorkoutEffect.Reading
import org.junit.Assert.*
import org.junit.Test

class WorkoutEffectTest {
    private val m = 60_000L; private val h = 60 * m
    private fun r(at: Long, v: Int) = Reading(at - 3 * m, at, v)
    private val start = 10 * h + 35 * m; private val end = 11 * h + 2 * m

    @Test fun findsTheFirstReadingBackInTheUsual() {
        val e = WorkoutEffect.recovery(start, end, 22 * h, listOf(r(10 * h + 3 * m, 34), r(12 * h + 3 * m, 22), r(14 * h + 3 * m, 31), r(15 * h + 3 * m, 37)), 32, 42)!!
        assertEquals(34, e.before?.hrv); assertEquals(3, e.after.size)
        assertEquals(241, e.minutesToUsual)
    }

    @Test fun neverSaysBackWhenItWasNot() {
        val e = WorkoutEffect.recovery(start, end, 22 * h, listOf(r(12 * h, 22), r(13 * h, 25)), 32, 42)!!
        assertNull(e.backAt); assertNull(e.before)
    }

    @Test fun aReadingBegunDuringTheWorkoutOrAfterTheNextOneIsLeftOut() {
        assertNull(WorkoutEffect.recovery(start, end, 17 * h, listOf(r(end + m, 40), r(18 * h, 40)), 32, 42))
    }

    @Test fun pulseDropNeedsAHardEndAndTheMinuteAfter() {
        val s = (-15..80 step 5).map { end + it * 1000L to if (it <= 0) 148 else 148 - it * 24 / 60 }
        assertEquals(24, (WorkoutEffect.drop(s, end, 118) as Drop.Measured).beats)
        assertEquals(Drop.AlreadyLow, WorkoutEffect.drop(s, end, 150))
        assertEquals(Drop.NoData, WorkoutEffect.drop(s.filter { it.first <= end }, end, 118))
        assertEquals(Drop.NoData, WorkoutEffect.drop(emptyList(), end, 118))
    }
}
