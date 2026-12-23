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

class PracticeEffectsTest {
    private val min = 60_000L
    private fun reading(ts: Long, rmssd: Float) = com.pulsehrv.app.mobile.MeasurementSession(timestamp = ts, rmssdStandard = rmssd, stressBaevsky = 50)

    @Test fun pairsBeforeAndAfterAndNeedsThree() {
        val recs = (0 until 3).map { k -> PracticeRecord("calm_six", 30, 300, 5.0, null, k * 1000 * min, true) }
        val readings = recs.flatMap { listOf(reading(it.timestamp - 10 * min, 30f), reading(it.endTs + 5 * min, 36f)) }
        val e = PracticeEffects.effects(recs, readings).single()
        assertEquals(3, e.pairs)
        assertEquals(6f, e.avgRmssdChangeMs, 0.01f)
        assertTrue(PracticeEffects.effects(recs.take(2), readings).isEmpty())
    }

    @Test fun asksForAReadingOnlyAfterBreathingAlone() {
        val r = PracticeRecord("calm_six", 60, 600, 5.0, null, 100 * min, true)
        assertTrue(!PracticeEffects.hrvTaken(r, false, listOf(reading(r.timestamp - min, 30f))))
        assertTrue(PracticeEffects.hrvTaken(r, true, emptyList()))
        assertTrue(PracticeEffects.hrvTaken(r.copy(hrvLine = listOf(listOf(30, 20))), false, emptyList()))
        assertTrue(PracticeEffects.hrvTaken(r, false, listOf(reading(r.endTs + 2 * min, 30f))))
    }

    @Test fun streakCountsBackFromTodayOrYesterday() {
        val t = java.time.LocalDate.of(2026, 12, 17)
        assertEquals(3, PracticeEffects.streak(setOf(t, t.minusDays(1), t.minusDays(2), t.minusDays(4)), t))
        assertEquals(2, PracticeEffects.streak(setOf(t.minusDays(1), t.minusDays(2)), t))
        assertEquals(0, PracticeEffects.streak(emptySet(), t))
    }
}
