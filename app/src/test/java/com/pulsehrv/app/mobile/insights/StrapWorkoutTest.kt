package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.strap.StrapExercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StrapWorkoutTest {
    private val min = 60_000L
    private val workouts = listOf(FitifyWorkout(0L, "Warm Up", 2, 0, emptyList(), 0), FitifyWorkout(2 * min, "Strength", 3, 0, emptyList(), 0))

    /** 100 bpm through the warm-up, then 140, one figure a second for [seconds]. */
    private fun strap(seconds: Int) = StrapExercise(0L, seconds * 1000L, (0 until seconds).map { listOf(it, if (it < 120) 100 else 140) }, recovery = 30)

    @Test fun eachWorkoutGetsItsOwnHeartRate() {
        val s = StrapWorkout.of(workouts, listOf(strap(300)), listOf(min to 90, 3 * min to 130))!!
        assertEquals(listOf(100, 140), s.parts.map { it.average })
        assertEquals(5, s.heardMin); assertEquals(5, s.totalMin); assertTrue(s.mostlyStrap)
        assertEquals(124, s.average); assertEquals(30, s.recovery); assertEquals(110, s.watchAverage); assertEquals(130, s.watchHighest)
    }

    @Test fun aPartTheStrapMissedSaysSo() {
        val s = StrapWorkout.of(workouts, listOf(strap(120)), emptyList())!!
        assertNull(s.parts[1].average); assertEquals(false, s.mostlyStrap); assertNull(s.recovery); assertNull(s.watchAverage)
    }

    @Test fun nothingWithoutAStrap() = assertNull(StrapWorkout.of(workouts, emptyList(), emptyList()))
}