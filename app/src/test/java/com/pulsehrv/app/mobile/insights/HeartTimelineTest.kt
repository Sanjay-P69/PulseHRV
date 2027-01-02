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

    /** An hour of exercise sends a sample every second, and rest one every five minutes: the hour must not outweigh the day. */
    @Test fun theDaysAverageIsNotPulledUpByDenseExerciseSamples() {
        val rest = (0 until 11 * 12).map { it * 5 * min to 60 }
        val exercise = (0 until 3600).map { 11 * 60 * min + it * 1000L to 150 }
        assertEquals(68, HeartTimeline.average(rest + exercise))
        assertNull(HeartTimeline.average(emptyList()))
    }

    @Test fun theLineGoesThroughTheHighestAndLowestSamples() {
        val samples = listOf(0L to 60, min to 148, 2 * min to 48, 6 * min to 70)
        val values = HeartTimeline.withExtremes(HeartTimeline.lines(samples), samples).flatten().map { it.second }
        assertEquals(148, values.max())
        assertEquals(48, values.min())
    }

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

    @Test fun bandsFillTheWatchSessionWhenOneMatches() {
        val w = FitifyWorkout(10 * min, "Strength", 20, 0, listOf(FitifyExercise("Squats", listOf(FitifySet(10, false), FitifySet(10, false)))), 2)
        // The watch saw it start 2 minutes later and last 23 minutes.
        val spans = HeartTimeline.exercises(listOf(w), listOf(0L..1 * min, 12 * min..35 * min))
        assertEquals(12 * min, spans.first().from)
        assertEquals(35 * min, spans.last().to)
    }

    @Test fun withoutAMatchingSessionFitifysOwnTimeIsUsed() {
        val w = FitifyWorkout(100 * min, "A", 10, 0, listOf(FitifyExercise("X", listOf(FitifySet(30, true)))), 1)
        val spans = HeartTimeline.exercises(listOf(w), listOf(0L..20 * min))
        assertEquals(100 * min, spans.first().from)
        assertEquals(110 * min, spans.last().to)
    }

    @Test fun ofTwoOverlappingSessionsTheLargerOverlapWins() {
        val w = FitifyWorkout(0L, "A", 20, 0, emptyList(), 0)
        assertEquals(2 * min..21 * min, HeartTimeline.sessionFor(w, listOf(-5 * min..4 * min, 2 * min..21 * min)))
    }

    @Test fun oneWatchSessionOverWarmUpMainAndStretchStretchesNone() {
        fun w(start: Long, minutes: Int, name: String, exercise: String) = FitifyWorkout(start, name, minutes, 0, listOf(FitifyExercise(exercise, listOf(FitifySet(30, true)))), 1)
        val spans = HeartTimeline.exercises(listOf(w(0, 3, "Warm Up", "March"), w(3 * min, 26, "Strength", "Squats"), w(29 * min, 12, "Stretch", "Fold")), listOf(0L..43 * min))
        assertEquals(listOf(0L to 3 * min, 3 * min to 29 * min, 29 * min to 41 * min), spans.map { it.from to it.to })
    }

    @Test fun aLongSessionDoesNotStretchTheWarmUpWhenTheMainWorkoutHasItsOwn() {
        fun w(start: Long, minutes: Int, name: String) = FitifyWorkout(start, name, minutes, 0, listOf(FitifyExercise(name, listOf(FitifySet(30, true)))), 1)
        // The owner's 1 Jan morning: one session over everything, and another just over the Tabata.
        val spans = HeartTimeline.exercises(listOf(w(0, 3, "Warm Up"), w(4 * min, 19, "Tabata"), w(24 * min, 10, "Stretch")), listOf(0L..36 * min, 4 * min..23 * min))
        assertEquals(listOf(0L to 3 * min, 4 * min to 23 * min, 24 * min to 34 * min), spans.map { it.from to it.to })
    }

    @Test fun aRepSetCountsItsRest() {
        // 10 reps (30 s + 20 s rest) against a 50 s timed set: equal halves.
        val w = FitifyWorkout(0L, "A", 10, 0, listOf(FitifyExercise("Squats", listOf(FitifySet(10, false))), FitifyExercise("Plank", listOf(FitifySet(50, true)))), 2)
        val spans = HeartTimeline.exercises(listOf(w))
        assertEquals(5 * min, spans[0].to - spans[0].from)
    }
}
