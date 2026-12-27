package com.pulsehrv.app.mobile.strap

import org.junit.Assert.assertEquals
import org.junit.Test

class StrapExerciseTest {
    @Test fun theStrapTakesTheWatchsPlaceWhileItRecorded() {
        val mine = listOf(StrapExercise(30_000, 35_000, listOf(listOf(0, 120), listOf(5, 130))))
        val shared = listOf(5_000L to 70, 32_000L to 90, 60_000L to 80)
        assertEquals(listOf(5_000L to 70, 30_000L to 120, 35_000L to 130, 60_000L to 80), StrapExercise.overlay(shared, mine, 0, 90_000))
    }

    @Test fun savedAndReadBack() {
        val all = listOf(StrapExercise(1, 2, listOf(listOf(0, 100)), 20))
        assertEquals(all, StrapExercise.parse(StrapExercise.toJson(all)))
        assertEquals(null, StrapExercise.parse("{broken"))
    }

    @Test fun lostBeatsLeaveAGapInTheNumbers() {
        val b = BeatCollector()
        b.add(HeartRatePacket(60, listOf(1000), true), 1_000)
        b.add(HeartRatePacket(60, listOf(1000), true), 9_000)
        assertEquals(listOf(0, 2), b.all().map { it.seq })
    }
}
