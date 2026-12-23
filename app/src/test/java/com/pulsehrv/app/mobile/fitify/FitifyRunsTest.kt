package com.pulsehrv.app.mobile.fitify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class FitifyRunsTest {
    private val today = LocalDate.of(2026, 12, 22)
    private fun at(day: Int, hour: Int, minute: Int = 0) =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun run(outcome: String?, weeksFailed: Int = 0) =
        FitifyRun(started = at(21, 23), ended = outcome?.let { at(22, 1) }, lastSaved = at(22, 0, 30), outcome = outcome, weeks = 17, workouts = 259, exercises = 195, weeksFailed = weeksFailed)

    @Test fun saysHowFarBackAndHowMuchOfTheWay() {
        assertEquals("Read back to August 2026, about 8 % of 2023 to today.", FitifyRuns.progressLine("2026-08-26", emptyList(), today))
    }

    @Test fun saysNothingBeforeTheFirstLongImport() {
        assertNull(FitifyRuns.progressLine(null, emptyList(), today))
    }

    @Test fun saysWhenEverythingIsIn() {
        val line = FitifyRuns.progressLine("2024-10-25", listOf(run(FitifyRun.FINISHED)), today)
        assertEquals("All of your Fitify record since 2023 is in.", line)
    }

    @Test fun aFinishedRunWithMissedWeeksIsNotEverything() {
        val line = FitifyRuns.progressLine("2026-08-26", listOf(run(FitifyRun.FINISHED, weeksFailed = 2)), today)
        assertEquals("Read back to August 2026, about 8 % of 2023 to today.", line)
    }

    @Test fun aRunThatWasCutOffSaysSo() {
        val (title, detail) = FitifyRuns.describe(run(null), running = false)
        assertTrue(title, title.contains("21 Dec") && title.contains("11:00 pm"))
        assertTrue(detail, detail.startsWith("Cut off: Android or the phone stopped it. Last saved 22 Dec, 12:30 am."))
        assertTrue(detail, detail.contains("17 weeks, 259 workouts, 195 exercises"))
    }

    @Test fun aRunStillGoingSaysSo() {
        assertTrue(FitifyRuns.describe(run(null), running = true).second.startsWith("Running now."))
    }

    @Test fun aStoppedRunGivesTheReason() {
        val r = run(FitifyRun.STOPPED).copy(why = "You tapped Stop.")
        val detail = FitifyRuns.describe(r, running = false).second
        assertTrue(detail, detail.startsWith("You tapped Stop. Ended 22 Dec, 1:00 am."))
    }

    @Test fun oneOfSomethingIsNotPlural() {
        val detail = FitifyRuns.describe(FitifyRun(started = at(22, 9), weeks = 1, workouts = 1, exercises = 2), running = true).second
        assertTrue(detail, detail.endsWith("1 week, 1 workout, 2 exercises read."))
    }

    @Test fun theLogSurvivesSavingAndKeepsTheNewestThirty() {
        var runs = emptyList<FitifyRun>()
        for (i in 1..35) runs = FitifyRuns.put(runs, FitifyRun(started = i.toLong()))
        runs = FitifyRuns.put(runs, FitifyRun(started = 35, weeks = 3))
        val back = FitifyRuns.fromJson(FitifyRuns.toJson(runs))
        assertEquals(30, back.size)
        assertEquals(35L, back.first().started)
        assertEquals(3, back.first().weeks)
        assertEquals(6L, back.last().started)
    }

    @Test fun aBrokenLogReadsAsEmpty() {
        assertEquals(emptyList<FitifyRun>(), FitifyRuns.fromJson("{not json"))
        assertEquals(emptyList<FitifyRun>(), FitifyRuns.fromJson(null))
    }
}
