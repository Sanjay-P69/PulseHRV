package com.pulsehrv.app.mobile

import com.pulsehrv.app.mobile.PersonalNormal.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Morning readings are judged by the morning normal, daytime by daytime, night by night. */
class MorningBaselineTest {
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val today = ReadingTrends.dayStart(1_797_500_000_000L)
    private val now = today + 20 * hour

    private fun s(daysAgo: Int, atHour: Int, rmssd: Float, trigger: String = "HOURLY_SCHEDULED") =
        MeasurementSession(id = "$daysAgo-$atHour", timestamp = today - daysAgo * day + atHour * hour, rmssdStandard = rmssd, heartRateAvg = 60, triggerType = trigger)

    private val history = (0..9).flatMap { listOf(s(it, 7, 50f + it % 3, "MORNING"), s(it, 14, 35f + it % 3), s(it, 2, 60f + it % 3)) }

    @Test fun eachTimeOfDayHasItsOwnRange() {
        val b = ReadingInsights.baseline(history, now)
        assertEquals(51f, b.referenceFor(s(0, 7, 50f, "MORNING")).range.mid, 0.01f)
        assertEquals(36f, b.referenceFor(s(0, 14, 50f)).range.mid, 0.01f)
        assertEquals(61f, b.referenceFor(s(0, 23, 50f)).range.mid, 0.01f)
        assertEquals("your daytime normal, 10 days so far", b.referenceFor(s(0, 14, 50f)).name)
        assertTrue(b.isPersonal)
    }

    @Test fun usualValuesComeFromDaytimeReadings() = assertEquals(36f, ReadingInsights.baseline(history, now).rmssd, 0.01f)

    @Test fun saysThirtyDaysOnlyWhenThereAreThirty() {
        val long = (0..29).map { s(it, 14, 40f) }
        assertEquals("your 30-day daytime normal", ReadingInsights.baseline(long, now).referenceFor(long[0]).name)
    }

    @Test fun fewMorningReadings_useTheRangeOfAllReadings() {
        val list = (0..8).map { s(it, 14, 40f) } + s(1, 7, 60f, "MORNING")
        assertEquals(PersonalNormal.ranges(list, now)!!.rmssd, ReadingInsights.baseline(list, now).referenceFor(list.last()).range)
    }

    @Test fun tooFewReadings_useTheTypicalAdultRange() {
        val b = ReadingInsights.baseline(listOf(s(0, 14, 40f)), now)
        assertFalse(b.isPersonal)
        assertEquals(PersonalNormal.TYPICAL, b.referenceFor(s(0, 14, 40f)).range)
        assertEquals("the typical adult range", b.referenceFor(s(0, 14, 40f)).name)
    }

    @Test fun kinds() {
        assertEquals(Kind.MORNING, PersonalNormal.kindOf(s(0, 5, 1f, "MORNING")))
        assertEquals(Kind.NIGHT, PersonalNormal.kindOf(s(0, 5, 1f)))
        assertEquals(Kind.DAYTIME, PersonalNormal.kindOf(s(0, 6, 1f)))
        assertEquals(Kind.DAYTIME, PersonalNormal.kindOf(s(0, 21, 1f)))
        assertEquals(Kind.NIGHT, PersonalNormal.kindOf(s(0, 22, 1f)))
    }
}
