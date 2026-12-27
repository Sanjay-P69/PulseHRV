package com.pulsehrv.app.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailyLogTest {
    private val d = "2026-12-26"

    @Test fun measuredValuesJoinAnswersWithoutErasingThem() {
        val log = DailyData().put(DayEntry(d, feel = 3)).fill(DayEntry(d, sleepScore = 80)).fill(DayEntry(d, morningHrv = 45))
        assertEquals(DayEntry(d, feel = 3, sleepScore = 80, morningHrv = 45), log.day(d))
    }

    @Test fun restoreKeepsThisPhonesAnswersAndEveryDay() {
        val here = DailyData().put(DayEntry(d, effort = 2))
        val old = DailyData().put(DayEntry("2026-12-20", feel = 1)).put(DayEntry(d, effort = 5, feel = 2))
        val merged = here.mergedWith(old, merge = true)
        assertEquals(listOf("2026-12-20", d), merged.days.map { it.date })
        assertEquals(DayEntry(d, feel = 2, effort = 2), merged.day(d))
        assertEquals(merged, DailyData.parse(merged.toJson()))
    }

    @Test fun aDamagedRecordIsNotAnEmptyOne() {
        assertNull(DailyData.parse("{\"days\":[{\"date\""))
        assertEquals(DailyData(), DailyData.parse(DailyData().toJson()))
    }

    @Test fun sharedWorkoutTimeCountsOnce() {
        val m = 60_000L
        assertEquals(40L, DailyData.exerciseMinutes(listOf(0L to 30 * m, 5 * m to 25 * m, 50 * m to 60 * m)))
    }

    @Test fun notesSurviveMeasuredValuesBackupAndOldRecords() {
        val log = DailyData().put(DayEntry(d, notes = listOf("Tea"), asleepLate = false)).fill(DayEntry(d, morningHrv = 45, ready = 1))
        assertEquals(DayEntry(d, morningHrv = 45, notes = listOf("Tea"), asleepLate = false, ready = 1), log.day(d))
        assertEquals(log, DailyData.parse(log.toJson()))
        assertNull(DailyData.parse("{\"days\":[{\"date\":\"$d\",\"feel\":2}]}")!!.day(d).notes)
    }

    @Test fun ownNotesAreRememberedAndNotDoubled() {
        val log = DailyData().put(DayEntry("2026-12-20", notes = listOf("Tea", "Wedding"))).put(DayEntry(d, notes = listOf("Curd at night")))
        assertEquals(listOf("Curd at night", "Wedding"), DayNotes.own(log))
        assertEquals("Wedding", DayNotes.clean("  wedding ", DayNotes.own(log)))
        assertEquals("Late dinner", DayNotes.clean("LATE DINNER", DayNotes.presets))
        assertNull(DayNotes.clean("   ", emptyList()))
        assertEquals(emptyList<String>(), DayNotes.toggled(listOf("Tea"), "Tea"))
    }
}
