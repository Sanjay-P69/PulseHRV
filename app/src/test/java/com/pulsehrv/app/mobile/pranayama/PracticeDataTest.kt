package com.pulsehrv.app.mobile.pranayama

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeDataTest {
    private fun rec(ts: Long, done: Boolean = true) = PracticeRecord("box", 20, 320, 4.0, "Gyan Mudra", ts, done)

    @Test fun roundTripKeepsEverything() {
        val d = PracticeData().withRecord(rec(1)).withRecord(rec(2, done = false))
            .copy(settings = mapOf("box" to SavedSettings(4.5, 12, "L3", true, "gyan")), favourites = setOf("box"))
        val back = PracticeData.fromJson(d.toJson())
        assertEquals(d, back)
        assertEquals(1, back.completions["box"])
    }

    @Test fun oldOrBrokenJsonGivesDefaults() {
        assertEquals(PracticeData(), PracticeData.fromJson(null))
        assertEquals(PracticeData(), PracticeData.fromJson("not json"))
        assertTrue(PracticeData.fromJson("{}").history.isEmpty())
    }

    @Test fun mergeKeepsBothWithoutDuplicates() {
        val a = PracticeData().withRecord(rec(1)).withRecord(rec(2))
        val b = PracticeData().withRecord(rec(2)).withRecord(rec(3))
        val m = a.mergedWith(b, merge = true)
        assertEquals(listOf(1L, 2L, 3L), m.history.map { it.timestamp })
        assertEquals(2, m.completions["box"])
        assertEquals(b, a.mergedWith(b, merge = false))
    }
}
