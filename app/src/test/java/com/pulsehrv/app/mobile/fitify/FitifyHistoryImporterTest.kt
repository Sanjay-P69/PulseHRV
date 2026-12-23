package com.pulsehrv.app.mobile.fitify

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Waits pass at once, so a whole year takes seconds. */
@OptIn(kotlinx.coroutines.InternalCoroutinesApi::class)
private object SkippedWaits : kotlinx.coroutines.CoroutineDispatcher(), kotlinx.coroutines.Delay {
    private val one = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it).apply { isDaemon = true } }
    override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { one.execute(block) }
    override fun scheduleResumeAfterDelay(timeMillis: Long, continuation: kotlinx.coroutines.CancellableContinuation<Unit>) {
        one.execute { with(this@SkippedWaits as kotlinx.coroutines.CoroutineDispatcher) { with(continuation) { resumeUndispatched(Unit) } } }
    }
}

/** The long import against a pretend Fitify with a chart of weeks and long exercise histories. */
class FitifyHistoryImporterTest {
    private val today = LocalDate.of(2026, 12, 20)
    private val until = LocalDate.of(2026, 1, 1)

    private data class Done(val day: LocalDate, val time: String, val name: String, val exercises: Map<String, Int>)

    /** [weeksKept]: how far back the chart can go. [resets]: the chart jumps to this week after Back. */
    private class WeeklyFitify(val done: List<Done>, val today: LocalDate, val resets: Boolean = false, val weeksKept: Int = 500) : FitifyScreen {
        private val stack = ArrayDeque<Pair<String, String>>()
        private var week = 0
        private var listPage = 0
        private var page = 0
        private var histPage = 0
        var historyOpens = 0
        var swipes = 0
        var breakOnOpen: String? = null
        private val now get() = stack.lastOrNull()
        private fun end(k: Int) = today.minusDays(7L * k)
        private fun range(k: Int): String {
            val f = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH); val a = end(k).minusDays(6); val b = end(k)
            return if (a.month == b.month) "${a.format(f)} - ${b.dayOfMonth}" else "${a.format(f)} - ${b.format(f)}"
        }
        private val inWeek get() = done.filter { !it.day.isAfter(end(week)) && it.day.isAfter(end(week + 1)) }.sortedByDescending { "${it.day}${it.time}" }
        private fun date(d: Done) = d.day.format(DateTimeFormatter.ofPattern("dd/MM/yy")) + ", " + d.time + " am"
        private val open get() = done.first { date(it) == stack.first { s -> s.first == "workout" }.second }
        private fun visible() = open.exercises.keys.toList().drop(page * 2).take(3)
        private fun blocks(name: String) = done.filter { name in it.exercises }.sortedByDescending { "${it.day}${it.time}" }.map { d ->
            val n = d.exercises.getValue(name)
            listOf(d.day.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)) + " · 2 rounds · Workout", "$n ×", "Max Reps", "${n * 2} ×", "Total Reps", "$n ×", "$n ×", d.name)
        }

        override fun texts(): List<String> = when (now?.first) {
            "stats" -> listOf("Stats", "Workouts", if (week == 0) "Last 7 days" else range(week)) + (if (inWeek.isEmpty()) listOf("No data") else listOf("Total", "${inWeek.size}")) + listOf("Steps", "Last 7 days")
            "list" -> listOf(range(week)) + inWeek.drop(listPage * 2).take(3).flatMap { listOf(date(it), it.name, "20 minutes • 100 calories") }
            "workout" -> listOf(open.name, "EXERCISES", "${open.exercises.size}") + visible()
            "instructions" -> listOf("Instructions", now!!.second)
            // Three whole blocks and a cut one at a time
            "history" -> listOf(now!!.second) + blocks(now!!.second).drop(histPage * 3).let { b -> b.take(3).flatten() + (b.getOrNull(3)?.take(4) ?: emptyList()) } + FitifyParser.HISTORY_TITLE
            else -> emptyList()
        }
        override fun textsById(id: String) = when (now?.first to id) {
            "workout" to "txtWorkout" -> listOf(open.name)
            "workout" to "txtExerciseName" -> visible()
            "instructions" to "txtExerciseName" -> listOf(now!!.second)
            else -> emptyList()
        }
        override fun hasId(id: String) = now?.first == "instructions" && (id == "txtExerciseCategory" || id == "exerciseHistoryCard")
        override fun tap(text: String, id: String?): Boolean {
            when (now?.first) {
                "stats" -> { listPage = 0; stack.addLast("list" to "") }
                "list" -> { page = 0; if (text == breakOnOpen) { breakOnOpen = null; stack.clear() } else stack.addLast("workout" to text) }
                "workout" -> stack.addLast("instructions" to text)
            }
            return true
        }
        override fun tapId(id: String): Boolean { histPage = 0; historyOpens++; stack.addLast("history" to now!!.second); return true }
        override fun scroll(forward: Boolean): Boolean = when (now?.first) {
            "list" -> (listPage + if (forward) 1 else -1).let { if (it >= 0 && it * 2 < inWeek.size) { listPage = it; true } else false }
            "workout" -> if (forward && (page + 1) * 2 < open.exercises.size) { page++; true } else false
            "history" -> if (forward && (histPage + 1) * 3 < blocks(now!!.second).size) { histPage++; true } else false
            else -> false
        }
        override fun reveal(text: String) = false
        override fun back() { if (stack.removeLast().first == "list" && resets) week = 0 }
        override fun openStats() { stack.clear(); week = 0; stack.addLast("stats" to "") }
        override fun olderWeek(): Boolean { swipes++; if (week < weeksKept) week++; return true }
        override suspend fun muscles() = Muscles(false, mapOf("Chest" to 2))
    }

    /** Two workouts on every third day of the year; "Total Body" looks like one of Fitify's labels. */
    private val year = (0L until 350L step 3).flatMap { d ->
        val day = today.minusDays(d); val n = (d % 40).toInt() + 1
        listOf(
            Done(day, "8:10", "Warm Up", mapOf("Crunches" to n)),
            Done(day, "8:20", "Total Body", mapOf("Crunches" to n + 1, "Squats" to n + 2, "Plank" to n + 3, if (d % 2 == 0L) "Lunges" to n else "Dips" to n))
        )
    }.filter { it.day.isBefore(LocalDate.of(2026, 8, 1)) || it.day.isAfter(LocalDate.of(2026, 8, 25)) } // a holiday

    private class Memory { var data = FitifyData(); var progress = FitifyProgress(); var saves = 0 }

    private fun import(f: FitifyScreen, m: Memory = Memory(), on: LocalDate = today, goOn: () -> Boolean = { true }): Pair<FitifyHistoryImporter.Result, Memory> {
        val r = runBlocking(SkippedWaits) {
            FitifyHistoryImporter(f, true, on, until, goOn, {}) { w, mu, p ->
                m.data = m.data.withAll(w).let { it.copy(muscles = it.muscles + mu) }
                m.progress = FitifyProgress.fromJson(p.toJson()); m.saves++
            }.run(m.data.workouts, m.progress)
        }
        return r to m
    }

    private fun check(m: Memory, expected: List<Done> = year) {
        assertEquals(expected.size, m.data.workouts.size)
        val byKey = expected.associateBy { it.day.toString() + it.name }
        for (w in m.data.workouts) {
            val day = java.time.Instant.ofEpochMilli(w.start).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            val d = byKey.getValue(day.toString() + w.name)
            assertEquals(d.exercises, w.exercises.associate { it.name to it.sets.first().amount })
            assertTrue(w.exercises.all { it.setsRead && it.sets.size == 2 })
        }
    }

    @Test fun readsEveryWeekOfTheYearAndEachExerciseOnce() {
        val f = WeeklyFitify(year, today)
        val (r, m) = import(f)
        check(m)
        assertTrue(r.finished); assertEquals(0, r.weeksFailed)
        assertEquals(5, f.historyOpens)
        assertEquals(setOf("Crunches", "Squats", "Plank", "Lunges", "Dips"), m.data.muscles.keys)
        assertTrue("one swipe per week", f.swipes <= 51)
    }

    @Test fun worksWhenTheChartJumpsBackToThisWeek() { check(import(WeeklyFitify(year, today, resets = true)).second) }

    @Test fun goesOnAfterABreakWithoutReadingTwice() {
        var looks = 0
        val f = WeeklyFitify(year, today)
        val (first, m) = import(f, goOn = { ++looks < 60 })
        assertFalse(first.finished)
        assertTrue(m.data.workouts.isNotEmpty() && m.data.workouts.size < year.size)
        val (second, _) = import(f, m)
        check(m)
        assertEquals(year.size, first.workouts + second.workouts)
        assertEquals(5, f.historyOpens)
    }

    @Test fun aNewWorkoutAfterTheBreakGetsItsSets() {
        var looks = 0
        val (_, m) = import(WeeklyFitify(year, today), goOn = { ++looks < 8 })
        val next = today.plusDays(1)
        val more = year + Done(next, "7:00", "Total Body", mapOf("Crunches" to 33))
        val (r, _) = import(WeeklyFitify(more, next), m, on = next)
        assertTrue(r.finished)
        check(m, more)
    }

    @Test fun aProblemInOneWeekIsTriedAgain() {
        val f = WeeklyFitify(year, today).apply { breakOnOpen = "08/12/26, 8:20 am" }
        val (r, m) = import(f)
        assertEquals(0, r.weeksFailed)
        check(m)
    }

    @Test fun stopsWhereFitifysRecordBegins() {
        val kept = year.filter { it.day.isAfter(today.minusDays(70)) }
        val (r, m) = import(WeeklyFitify(kept, today, weeksKept = 9))
        assertTrue(r.finished); assertEquals(0, r.weeksFailed)
        check(m, kept)
    }

    @Test fun saysWhenTheSwipeDoesNotWork() {
        val e = assertThrows(FitifyImportException::class.java) { import(WeeklyFitify(year, today, weeksKept = 0)) }
        assertTrue(e.message!!, e.message!!.contains("swipe"))
    }

    @Test fun yearsAreWorkedOutFromTheOrder() {
        fun e(d: Int, m: Int, y: Int? = null) = HistoryEntry(d, m - 1, "A", listOf(FitifySet(1, false)), y)
        val days = FitifyHistoryImporter.dated(listOf(e(20, 12), e(1, 2), e(29, 12), e(3, 1), e(30, 11, 2024), e(1, 1)), today).map { it.day }
        assertEquals(listOf("2026-12-20", "2026-02-01", "2025-12-29", "2025-01-03", "2024-11-30", "2024-01-01"), days)
    }

    @Test fun weekTitles() {
        assertEquals(Triple(20, 11, null), FitifyParser.rangeEnd("Dec 14 - 20"))
        assertEquals(Triple(6, 11, null), FitifyParser.rangeEnd("Nov 30 - Dec 6"))
        assertEquals(Triple(5, 0, 2025), FitifyParser.rangeEnd("Dec 30, 2024 - Jan 5, 2025"))
        assertEquals(Triple(20, 11, 2025), FitifyParser.rangeEnd("14 – 20 Dec 2025"))
        assertEquals(Triple(6, 11, null), FitifyParser.rangeEnd("30 Nov - 6 Dec"))
        assertNull(FitifyParser.rangeEnd("Last 7 days"))
    }
}
