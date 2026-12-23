package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.fitify.FitifyExercise
import com.pulsehrv.app.mobile.fitify.FitifySet
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeartTimelineTest {
    private val min = 60_000L

    @Test fun samplesAreAveragedInFiveMinuteSteps() {
        val lines = HeartTimeline.lines(listOf(0L to 60, min to 70, 6 * min to 80), stepMs = 5 * min)
        assertEquals(1, lines.size)
        assertEquals(listOf(65, 80), lines[0].map { it.second })
    }

    @Test fun aLongSilenceBreaksTheLine() {
        val lines = HeartTimeline.lines(listOf(0L to 60, 5 * min to 62, 60 * min to 90), stepMs = 5 * min, gapMs = 20 * min)
        assertEquals(listOf(2, 1), lines.map { it.size })
    }

    @Test fun heartRateAtAMomentOnlyWhenOneWasMeasuredNearIt() {
        val samples = listOf(0L to 60, 10 * min to 90)
        assertEquals(90, HeartTimeline.at(samples, 9 * min))
        assertNull(HeartTimeline.at(samples, 40 * min))
        assertNull(HeartTimeline.at(emptyList(), 0))
    }

    @Test fun exercisesShareTheWorkoutsTimeByTheirLength() {
        val w = FitifyWorkout(1_000_000L, "Strength", 10, 50, listOf(
            FitifyExercise("Plank", listOf(FitifySet(30, true))),
            FitifyExercise("Squats", listOf(FitifySet(10, false), FitifySet(10, false), FitifySet(10, false)))
        ), 2)
        val spans = HeartTimeline.exercises(listOf(w))
        assertEquals(listOf("Plank", "Squats", "Squats", "Squats"), spans.map { it.name })
        assertEquals(w.start, spans.first().from)
        assertEquals(w.start + 10 * min, spans.last().to)
        assertEquals(spans[0].to, spans[1].from)
        assertTrue(spans.drop(1).sumOf { it.to - it.from } > 2 * (spans[0].to - spans[0].from))
    }

    @Test fun setsRepeatRoundByRoundBetweenTheWarmUpAndTheStretch() {
        fun reps(n: Int) = List(n) { FitifySet(10, false) }
        val w = FitifyWorkout(0L, "A", 16, 0, listOf(
            FitifyExercise("March", reps(1)), FitifyExercise("Squats", reps(3)),
            FitifyExercise("Bridges", reps(2)), FitifyExercise("Stretch", reps(1))
        ), 4)
        val spans = HeartTimeline.exercises(listOf(w))
        assertEquals(listOf("March", "Squats", "Bridges", "Squats", "Bridges", "Squats", "Stretch"), spans.map { it.name })
        assertEquals(listOf(1, 2, 3, 2, 3, 2, 4), spans.map { it.number })
        assertEquals("Squats · Round 2 of 3", spans[3].title)
        assertEquals("10 reps", spans[3].summary)
        assertEquals("March", spans[0].title)
        assertEquals(16 * min, spans.last().to)
    }

    @Test fun tabataDoesAllSetsOfOneExerciseBackToBack() {
        fun reps(n: Int) = List(n) { FitifySet(20, true) }
        val w = FitifyWorkout(0L, "Tabata", 10, 0, listOf(
            FitifyExercise("Climbers", reps(4)), FitifyExercise("Push-Ups", reps(4))
        ), 2)
        val spans = HeartTimeline.exercises(listOf(w))
        assertEquals(List(4) { "Climbers" } + List(4) { "Push-Ups" }, spans.map { it.name })
        assertEquals("Climbers · Set 2 of 4", spans[1].title)
    }

    @Test fun anExerciseWithoutSetsStillGetsTime() {
        val w = FitifyWorkout(0L, "A", 4, 0, listOf(FitifyExercise("X", setsRead = false), FitifyExercise("Y", listOf(FitifySet(45, true)))), 2)
        val spans = HeartTimeline.exercises(listOf(w))
        assertEquals(2 * min, spans[0].to - spans[0].from)
    }

    @Test fun workoutsFarApartAreSeparateBlocks() {
        fun w(start: Long) = FitifyWorkout(start, "w", 10, 0, emptyList(), 0)
        assertEquals(listOf(2, 1), HeartTimeline.blocks(listOf(w(600 * min), w(0), w(15 * min))).map { it.size })
    }
}
