package com.pulsehrv.app.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PersonalNormalTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 100 * day

    @Test fun needsSevenValues() {
        assertNull(PersonalNormal.range(List(6) { 40f }))
        assertNotNull(PersonalNormal.range(List(7) { 40f }))
    }

    @Test fun interquartileRange() {
        val r = PersonalNormal.range((1..9).map { it * 10f })!!   // 10..90
        assertEquals(30f, r.low, 0.01f)
        assertEquals(70f, r.high, 0.01f)
        assertEquals(9, r.count)
    }

    @Test fun oneOutlierDoesNotStretchTheBand() {
        val r = PersonalNormal.range(listOf(40f, 41f, 42f, 43f, 44f, 45f, 46f, 200f))!!
        assert(r.high < 50f)
    }

    @Test fun place() {
        val r = PersonalNormal.Range(30f, 50f, 10)
        assertEquals(PersonalNormal.Place.BELOW, r.place(29f))
        assertEquals(PersonalNormal.Place.WITHIN, r.place(30f))
        assertEquals(PersonalNormal.Place.WITHIN, r.place(50f))
        assertEquals(PersonalNormal.Place.ABOVE, r.place(51f))
    }

    @Test fun rangesSkipOldLowQualityAndExercise() {
        val good = (1..8).map { MeasurementSession(id = "g$it", timestamp = now - it * day, rmssdStandard = 40f, heartRateAvg = 60) }
        val old = (1..8).map { MeasurementSession(id = "o$it", timestamp = now - (40 + it) * day, rmssdStandard = 90f, heartRateAvg = 90) }
        val r = PersonalNormal.ranges(good + old, now)!!
        assertEquals(40f, r.rmssd.high, 0.01f)
        assertEquals(60f, r.hr.high, 0.01f)
    }

    @Test fun rangesNullWithTooFewReadings() =
        assertNull(PersonalNormal.ranges((1..3).map { MeasurementSession(id = "$it", timestamp = now - it * day, rmssdStandard = 40f, heartRateAvg = 60) }, now))
}
