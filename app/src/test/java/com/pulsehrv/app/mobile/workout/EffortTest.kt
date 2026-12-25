package com.pulsehrv.app.mobile.workout

import org.junit.Assert.*
import org.junit.Test

class EffortTest {
    private val m = 60_000L
    private val edges = listOf(84, 101, 118, 134, 151)
    private fun beats(from: Long, vararg perMinute: Int) = perMinute.mapIndexed { i, b -> from + i * m to b } + (from + perMinute.size * m to 60)

    @Test fun minutesTimesTheZoneNumberAddUp() {
        // The approved drawing: 6, 10, 8 and 3 minutes = 62.
        val s = beats(0, *(List(6) { 90 } + List(10) { 110 } + List(8) { 120 } + List(3) { 140 }).toIntArray())
        val e = Effort.of(s, listOf(0L to 27 * m), edges) as DayEffort.Points
        assertEquals(listOf(6, 10, 8, 3, 0), e.result.minutes)
        assertEquals(listOf(6, 20, 24, 12, 0), e.result.perZone)
        assertEquals(62, e.points)
    }

    @Test fun onlyTimeInsideTheWorkoutsCountsAndSharedTimeOnce() {
        val s = beats(0, *IntArray(60) { 110 })
        assertEquals(40, (Effort.of(s, listOf(0L to 15 * m, 10 * m to 20 * m), edges)).points)
    }

    @Test fun noWorkoutIsRestAndTooLittleHeartRateIsUnknown() {
        assertEquals(0, Effort.of(emptyList(), emptyList(), edges).points)
        assertEquals(DayEffort.Unknown, Effort.of(emptyList(), listOf(0L to 30 * m), edges))
        // A value every 10 minutes covers one minute in ten.
        assertEquals(DayEffort.Unknown, Effort.of((0..3).map { it * 10 * m to 120 }, listOf(0L to 30 * m), edges))
    }

    @Test fun wordsNeedSevenWorkoutDays() {
        val p = { n: Int -> DayEffort.Points(Effort.Result(listOf(n, 0, 0, 0, 0))) }
        assertNull(Effort.usual(List(6) { p(50) } + DayEffort.Rest + DayEffort.Unknown))
        val usual = Effort.usual(listOf(40, 45, 50, 60, 70, 80, 90).map(p))
        assertEquals("medium", Effort.word(62, usual)); assertEquals("high", Effort.word(95, usual)); assertEquals("light", Effort.word(20, usual))
        assertNull(Effort.word(62, null))
    }
}
