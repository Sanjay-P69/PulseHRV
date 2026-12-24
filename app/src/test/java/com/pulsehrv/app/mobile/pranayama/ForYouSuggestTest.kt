package com.pulsehrv.app.mobile.pranayama

import java.util.Calendar
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Today prompt and the notifications use this pick. */
class ForYouSuggestTest {
    private fun at(hour: Int) = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 23, hour, 0, 0) }.timeInMillis

    @Test
    fun highBloodPressureNeverGetsABreathHoldAtAnyHour() {
        for (hour in 0..23) {
            val now = at(hour)
            val r = ForYouNow.suggest(now, emptyList(), emptyList(), Triple(now - 1000, 150, 95))
            assertFalse("$hour: ${r.practice.id}", r.practice.hasLongHold)
            assertTrue("$hour: ${r.practice.id}", r.practice.id in setOf("long_out", "calm_six", "bhramari"))
            assertTrue(r.reason.startsWith("Your last blood pressure was high"))
        }
    }

    private val holdFree = setOf("long_out", "calm_six", "bhramari")

    @Test
    fun aLowReadingFromTheMorningStillGetsNoHoldAtNight() {
        val r = ForYouNow.suggest(at(20), emptyList(), emptyList(), lowReading = true)
        assertTrue(r.practice.id, r.practice.id in holdFree)
    }

    @Test
    fun withBloodPressureUnknownNothingHoldsTheBreath() {
        for (hour in 0..23) {
            val r = ForYouNow.suggest(at(hour), emptyList(), emptyList(), noHoldOnly = true)
            assertTrue("$hour: ${r.practice.id}", r.practice.id in holdFree)
        }
    }
}
