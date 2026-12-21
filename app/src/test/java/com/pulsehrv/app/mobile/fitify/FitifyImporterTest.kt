package com.pulsehrv.app.mobile.fitify

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs the whole walk against a small pretend Fitify that behaves like the captured screens. */
class FitifyImporterTest {

    /** exercise name -> its history texts (without the title) */
    private class FakeFitify(val cards: List<List<String>>, val workouts: Map<String, List<String>>, val history: Map<String, List<String>>) : FitifyScreen {
        private val stack = ArrayDeque<Pair<String, String>>() // screen to argument
        private var page = 0
        var opens = true
        /** Looks during which the page just left can still be read after Back, as on the real phone. */
        var lag = 0
        private var left: Pair<String, String>? = null
        private var looks = 0
        private val top get() = stack.lastOrNull()
        private val now get() = if (looks > 0) left else top
        private fun <T> look(read: () -> T): T = read().also { if (looks > 0) looks-- }

        private fun visible(): List<String> = workouts.getValue(now!!.second).drop(page * 2).take(3)

        override fun texts(): List<String> = look { when (now?.first) {
            "stats" -> listOf("Workouts", "Stats")
            "list" -> listOf("Dec 12 - 18") + cards.flatten()
            "workout" -> listOf(now!!.second, "MINUTES", "17", "EXERCISES", "${workouts.getValue(now!!.second).size}") + visible()
            "instructions" -> listOf("Instructions", now!!.second)
            "history" -> listOf(now!!.second) + history.getValue(now!!.second) + FitifyParser.HISTORY_TITLE
            else -> emptyList()
        } }
        override fun textsById(id: String): List<String> = look { when (now?.first to id) {
            "workout" to "txtWorkout" -> listOf(now!!.second)
            "workout" to "txtExerciseName" -> visible()
            "instructions" to "txtExerciseName" -> listOf(now!!.second)
            else -> emptyList()
        } }
        override fun hasId(id: String) = look { now?.first == "instructions" && (id == "txtExerciseCategory" || (id == "exerciseHistoryCard" && now!!.second in history)) }
        override fun tap(text: String, id: String?): Boolean {
            when (now?.first) {
                "stats" -> stack.addLast("list" to "")
                "list" -> { page = 0; stack.addLast("workout" to cards.first { it[0] == text }[1]) }
                "workout" -> stack.addLast("instructions" to text)
            }
            return true
        }
        override fun tapId(id: String): Boolean { stack.addLast("history" to now!!.second); return true }
        override fun scroll(forward: Boolean): Boolean {
            if (now?.first != "workout" || !forward || (page + 1) * 2 >= workouts.getValue(now!!.second).size) return false
            page++; return true
        }
        override fun reveal(text: String) = false
        override fun back() { left = top; looks = lag; stack.removeLast() }
        override fun openStats() { if (opens) stack.addLast("stats" to "") }
    }

    private fun block(date: String, workout: String, vararg sets: String) =
        listOf("$date · ${sets.size} ${if (sets.size == 1) "round" else "rounds"} · Workout", sets[0], "Max Reps", sets[0], "Total Reps") + sets + workout

    private val cards = listOf(
        listOf("14/12/26, 9:14 am", "Strength Sets", "17 minutes • 153 calories"),
        listOf("14/12/26, 9:10 am", "Warm Up", "3 minutes • 18 calories"),
        listOf("12/12/26, 9:00 am", "Old One", "5 minutes • 20 calories")
    )
    private val fitify = FakeFitify(
        cards,
        mapOf("Strength Sets" to listOf("Crunches", "Step-Ups", "Sit-Ups", "Bird Dog", "Teaser"), "Warm Up" to listOf("Crunches")),
        mapOf(
            "Crunches" to block("14 Dec", "Strength Sets", "10 ×", "10 ×") + block("14 Dec", "Warm Up", "20 s") + block("12 Dec", "Old One", "5 ×"),
            "Step-Ups" to block("14 Dec", "Strength Sets", "12 ×") + block("12 Dec", "Old One", "5 ×"),
            "Sit-Ups" to block("13 Dec", "Other", "12 ×"),
            "Bird Dog" to block("14 Dec", "Strength Sets", "30 s")
        )
    )

    private fun import(f: FitifyScreen, known: List<FitifyWorkout> = emptyList()): List<FitifyWorkout> {
        val saved = mutableListOf<FitifyWorkout>()
        runBlocking { FitifyImporter(f, dayFirst = true, onProgress = { _, _, _ -> }).run(known) { saved += it } }
        return saved
    }

    @Test fun firstImportReadsTheLatestDayOldestFirst() {
        val saved = import(fitify)
        assertEquals(listOf("Warm Up", "Strength Sets"), saved.map { it.name })
        assertEquals(listOf(FitifySet(20, seconds = true)), saved[0].exercises.single().sets)
        val strength = saved[1]
        assertEquals(listOf("Crunches", "Step-Ups", "Sit-Ups", "Bird Dog", "Teaser"), strength.exercises.map { it.name })
        assertEquals(2, strength.exercises[0].sets.size)
        assertEquals(5, strength.expectedExercises)
        // Nothing for that day, or no history at all: say so instead of borrowing another day's sets.
        assertEquals(listOf("Sit-Ups", "Teaser"), strength.exercises.filter { !it.setsRead }.map { it.name })
    }

    /** 18 Dec 2026, on the owner's phone: 2 of 7 (Tabata) and 1 of 4 (Warm Up). The page just left was taken for the list. */
    @Test fun aSlowBackDoesNotEndTheWorkoutEarly() {
        for (slow in 1..9) {
            fitify.lag = slow
            val strength = import(fitify).last()
            assertEquals("lag $slow", listOf("Crunches", "Step-Ups", "Sit-Ups", "Bird Dog", "Teaser"), strength.exercises.map { it.name })
        }
    }

    @Test fun aWorkoutThatWasCutShortIsReadAgain() {
        val full = import(fitify)
        val cut = full.last().let { it.copy(exercises = it.exercises.take(2), tries = 0) }
        val again = import(fitify, known = listOf(full.first(), cut))
        assertEquals(listOf("Strength Sets"), again.map { it.name })
        assertEquals(5, again.single().exercises.size)
        assertTrue("not for ever", import(fitify, known = listOf(full.first(), cut.copy(tries = 3))).isEmpty())
    }

    @Test fun nextImportSkipsWhatIsAlreadyThere() {
        val first = import(fitify)
        assertTrue(import(fitify, known = first).isEmpty())
        assertEquals(listOf("Strength Sets"), import(fitify, known = first.take(1)).map { it.name })
    }

    @Test fun saysWhyWhenFitifyDoesNotOpen() {
        fitify.opens = false
        val e = assertThrows(FitifyImportException::class.java) { import(fitify) }
        assertTrue(e.message!!.contains("Stats"))
    }
}
