package com.pulsehrv.app.mobile.pranayama

import java.util.Calendar
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Today prompt and the notifications use this pick. */
class ForYouSuggestTest {
    private fun at(hour: Int) = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 23, hour, 0, 0) }.timeInMillis

    /** The app does not know the blood pressure, so it never offers a hold by itself. */
    @Test
    fun nothingSuggestedHoldsTheBreathAtAnyHour() {
        for (hour in 0..23) for (low in listOf(false, true)) {
            val p = ForYouNow.suggest(at(hour), emptyList(), emptyList(), lowReading = low).practice
            assertTrue("$hour: ${p.id}", p.stages.all { it.ratio[1] == 0.0 && it.ratio[3] == 0.0 } && !p.hasLongHold)
        }
    }

    @Test
    fun aLowReadingFromTheMorningStillGetsTheCalmestAtNight() {
        val r = ForYouNow.suggest(at(20), emptyList(), emptyList(), lowReading = true)
        assertTrue(r.practice.id, r.practice.id in setOf("long_out", "calm_six", "bhramari"))
    }
}