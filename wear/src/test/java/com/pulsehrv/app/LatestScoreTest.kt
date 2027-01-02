package com.pulsehrv.app

import org.junit.Assert.assertEquals
import org.junit.Test

class LatestScoreTest {
    @Test fun newestFirstAndCapped() {
        var list = emptyList<LatestScore.Reading>()
        for (i in 1..25) list = LatestScore.addReading(list, LatestScore.Reading(i.toLong(), 30 + i))
        assertEquals(LatestScore.KEPT, list.size)
        assertEquals(25L, list.first().timestamp)
    }

    @Test fun savedTextReadsBackAndJunkIsSkipped() {
        val list = listOf(LatestScore.Reading(5L, 42), LatestScore.Reading(3L, 38))
        assertEquals(list, LatestScore.decode(LatestScore.encode(list)))
        assertEquals(listOf(LatestScore.Reading(5L, 42)), LatestScore.decode("x,5:42,7:"))
    }

    @Test fun fullDetailsSurviveAndOldEntriesStillRead() {
        val list = listOf(LatestScore.Reading(9L, 42, 71, 64, 55, "MANUAL_180S"), LatestScore.Reading(3L, 38))
        assertEquals(list, LatestScore.decode(LatestScore.encode(list)))
    }
}