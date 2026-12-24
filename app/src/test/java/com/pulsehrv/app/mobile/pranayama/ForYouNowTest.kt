package com.pulsehrv.app.mobile.pranayama

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

class ForYouNowTest {
    private fun id(n: ForYouNow.Now) = ForYouNow.pick(n).practiceId

    @Test fun careComesFirstAndNeverHoldsTheBreath() {
        for (hour in 0..23) for (n in listOf(ForYouNow.Now(hour, highStress = true, minutesSinceExercise = 10), ForYouNow.Now(hour, highPressure = true))) {
            val p = PranayamaCatalog.byId(id(n))!!
            assertFalse(p.id, p.hasLongHold || p.avoidHighStress)
        }
    }

    @Test fun thenExerciseThenLowReadingThenTimeOfDay() {
        assertEquals("long_out", id(ForYouNow.Now(9, minutesSinceExercise = 40, lowHrv = true)))
        assertEquals("long_out", id(ForYouNow.Now(9, lowHrv = true)))
        assertEquals("bright_morning", id(ForYouNow.Now(6)))
        assertEquals("calm_six", id(ForYouNow.Now(9)))
        assertEquals("anulom_vilom", id(ForYouNow.Now(13)))
        assertEquals("box", id(ForYouNow.Now(16)))
        assertEquals("calm_six", id(ForYouNow.Now(16, sunday = true)))
        assertEquals("ujjayi", id(ForYouNow.Now(18)))
        assertEquals("four_seven_eight", id(ForYouNow.Now(22)))
    }

    @Test fun whatWasJustDoneIsNotOfferedAgain() {
        assertEquals("anulom_vilom", id(ForYouNow.Now(9, lastPracticeId = "calm_six")))
    }

    @Test fun everyPickExists() {
        for (hour in 0..23) for (last in listOf(null, "calm_six", "long_out", "four_seven_eight")) assertNotNull(PranayamaCatalog.byId(id(ForYouNow.Now(hour, lastPracticeId = last))))
    }
}