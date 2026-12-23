package com.pulsehrv.app.mobile.fitify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/** Texts are copied from Fitify 1.139.0 on the owner's phone (18 Dec 2026). */
class FitifyParserTest {
    private val ist = TimeZone.getTimeZone("Asia/Kolkata")
    private fun reps(vararg n: Int) = n.map { FitifySet(it, seconds = false) }
    private fun secs(vararg n: Int) = n.map { FitifySet(it, seconds = true) }

    @Test fun readsTheWorkoutList() {
        val cards = FitifyParser.cards(
            listOf(
                "Dec 12 - 18", "17/12/26, 9:28 am", "Tabata", "20 minutes • 201 calories",
                "14/12/26, 9:14 am", "Strength Sets", "17 minutes • 153 calories",
                "13/12/26, 10:35 am", "Full Body Stretching" // its last line is off the screen
            ), zone = ist
        )
        assertEquals(listOf("Tabata", "Strength Sets"), cards.map { it.name })
        assertEquals(1797479880000L, cards[0].start) // 17 Dec 2026 09:28 IST
        assertEquals(17, cards[1].minutes)
        assertEquals(153, cards[1].calories)
    }

    @Test fun afternoonMidnightAndMonthFirstDates() {
        fun start(t: String, dayFirst: Boolean) = FitifyParser.cards(listOf(t, "A", "1 minute • 1 calorie"), dayFirst, ist).single().start
        assertEquals(start("17/12/26, 21:28", true), start("12/17/26, 9:28 PM", false))
        assertEquals(start("17/12/26, 0:05", true), start("17/12/26, 12:05 am", true))
        assertTrue(FitifyParser.cards(listOf("17/12/26, 9:28 am", "A", "1 minute • 1 calorie"), dayFirst = false, zone = ist).isEmpty())
    }

    @Test fun nonBreakingSpacesAreCleaned() = assertEquals("9:28 am", FitifyParser.clean("9:28\u202Fam\u00A0"))

    private val strength = listOf(
        "Crunches", "30 s", "Max Duration", "3:00", "Total Duration", "35", "25", "15", "Oct 2024", "1M", "All",
        "14 Dec · 1 round · Workout", "10 ×", "Max Reps", "10 ×", "Total Reps", "10 ×", "Strength", "10 ×", "Strength Sets",
        "12 Dec · 3 rounds · Workout", "10 ×", "Max Reps", "30 ×", "Total Reps", "12 ×", "Strength", "10 ×", "10 ×", "10 ×", "Strength Sets",
        "Exercise History"
    )

    @Test fun readsRepsPerRound() = assertEquals(
        listOf(HistoryEntry(14, 11, "Strength Sets", reps(10)), HistoryEntry(12, 11, "Strength Sets", reps(10, 10, 10))),
        FitifyParser.history(strength, "Strength Sets")
    )

    @Test fun readsSecondsAndASetStoppedEarly() = assertEquals(
        listOf(
            HistoryEntry(11, 9, "Insane Six Pack", secs(30)),
            HistoryEntry(3, 9, "Insane Six Pack", listOf(FitifySet(29, seconds = true, target = 30)))
        ),
        FitifyParser.history(
            listOf(
                "11 Oct · 1 round · Workout", "30 s", "Max Duration", "30 s", "Total Duration", "30 s", "Insane Six Pack",
                "3 Oct · 1 round · Workout", "29 s", "Max Duration", "29 s", "Total Duration", "29 s 30 s", "Insane Six Pack"
            ), "Insane Six Pack"
        )
    )

    /** The first screen really ends like this: three values, then the title. It must not become 3 sets. */
    @Test fun aBlockCutOffByTheScreenIsNotRead() {
        val cut = listOf("12 Dec · 3 rounds · Workout", "10 ×", "30 ×", "12 ×", "Exercise History")
        assertTrue(FitifyParser.history(cut, "Strength Sets").isEmpty())
        val noSets = listOf("2 Nov · 1 round · Workout", "10 ×", "Max Reps", "10 ×", "Total Reps", "10 ×", "Strength", "Exercise History")
        assertTrue(FitifyParser.history(noSets, "Strength Sets").isEmpty())
        assertEquals(listOf(12 to 11), FitifyParser.historyDates(cut))
    }

    @Test fun missingRoundsAreNotRead() = assertTrue(
        FitifyParser.history(listOf("12 Dec · 3 rounds · Workout", "10 ×", "Max Reps", "10 ×", "10 ×", "Strength Sets"), "Strength Sets").isEmpty()
    )

    @Test fun workoutNameThatLooksLikeAStatLabel() = assertEquals(
        "Total Body", FitifyParser.history(listOf("1 Dec · 1 round · Workout", "20 s", "Max Duration", "20 s", "Total Body"), "Total Body").single().workout
    )

    @Test fun setTexts() {
        assertEquals(FitifySet(90, seconds = true), FitifyParser.set("1:30"))
        assertNull(FitifyParser.set("35"))
        assertNull(FitifyParser.set("Strength"))
        assertNull(FitifyParser.set("10 × 30 s"))
    }

    private fun workout(start: Long, vararg e: FitifyExercise) = FitifyWorkout(start, "Tabata", 20, 201, e.toList(), e.size)

    @Test fun storageRoundTripMergeAndBrokenFiles() {
        val a = FitifyData().with(workout(1, FitifyExercise("Crunches", reps(10, 10)))).with(workout(2, FitifyExercise("Plank", secs(30))))
        assertEquals(listOf(2L, 1L), a.workouts.map { it.start })
        assertEquals(a, FitifyData.fromJson(a.toJson()))
        assertEquals(a, a.with(a.workouts.first())) // importing again does not duplicate
        assertEquals(listOf(3L, 2L, 1L), a.mergedWith(FitifyData().with(workout(3)).with(workout(2)), merge = true).workouts.map { it.start })
        assertEquals(FitifyData(), FitifyData.fromJson("not json"))
        assertEquals(FitifyData(), FitifyData.fromJson("{}"))
    }

    @Test fun cardTexts() {
        assertEquals("3 sets · 10, 10, 8 reps", FitifyExercise("A", reps(10, 10, 8)).summary)
        assertEquals("30 s", FitifyExercise("A", secs(30)).summary)
        assertEquals("2 sets · 45 s, 1:30 min", FitifyExercise("A", secs(45, 90)).summary)
        assertEquals("sets not read", FitifyExercise("A", setsRead = false).summary)
        assertFalse(workout(1, FitifyExercise("A", setsRead = false)).complete)
    }
}
