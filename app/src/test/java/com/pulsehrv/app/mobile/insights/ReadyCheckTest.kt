package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.PersonalNormal.Range
import com.pulsehrv.app.mobile.insights.ReadyCheck.Input
import com.pulsehrv.app.mobile.insights.ReadyCheck.Level
import com.pulsehrv.app.mobile.workout.DayEffort
import com.pulsehrv.app.mobile.workout.Effort
import org.junit.Assert.*
import org.junit.Test

class ReadyCheckTest {
    private fun effort(n: Int) = DayEffort.Points(Effort.Result(listOf(n, 0, 0, 0, 0)))
    private val fine = Input(20, 41f, Range(36f, 44f, 20), 430, 425, effort(62), Range(45f, 80f, 10))
    private fun level(i: Input) = (ReadyCheck.of(i) as Ready.Verdict).level

    @Test fun startsAfterFourteenMornings() {
        assertEquals(Ready.Learning(13), ReadyCheck.of(fine.copy(mornings = 13)))
        assertTrue(ReadyCheck.of(fine.copy(mornings = 14)) is Ready.Verdict)
        assertEquals(Ready.NoReading, ReadyCheck.of(fine.copy(hrv = null)))
    }

    @Test fun hardOnlyWhenEveryCheckIsKnownAndFine() {
        assertEquals(Level.HARD, level(fine))
        assertEquals(Level.HARD, level(fine.copy(yesterday = DayEffort.Rest)))
        assertEquals(Level.HARD, level(fine.copy(yesterday = null))) // workouts switched off
        assertEquals(Level.NORMAL, level(fine.copy(yesterday = DayEffort.Unknown)))
        assertEquals(Level.NORMAL, level(fine.copy(usualEffort = null)))
        assertEquals(Level.NORMAL, level(fine.copy(asleepMin = null)))
        assertEquals(Level.NORMAL, level(fine.copy(usualAsleepMin = null)))
    }

    @Test fun oneCheckOffIsNormalTwoAreEasy() {
        assertEquals(Level.NORMAL, level(fine.copy(asleepMin = 391))) // 34 min short, the approved drawing
        assertEquals(Level.HARD, level(fine.copy(asleepMin = 395))) // 30 min is not more than 30
        assertEquals(Level.NORMAL, level(fine.copy(yesterday = effort(95))))
        assertEquals(Level.EASY, level(fine.copy(asleepMin = 300, yesterday = effort(95))))
    }

    @Test fun lowHrvIsEasyAndFarAboveIsNotHard() {
        assertEquals(Level.EASY, level(fine.copy(hrv = 35.4f)))
        assertEquals(Level.HARD, level(fine.copy(hrv = 35.6f))) // shown as 36, which is inside
        assertEquals(Level.HARD, level(fine.copy(hrv = 50f)))
        assertEquals(Level.NORMAL, level(fine.copy(hrv = 53f)))
    }

    @Test fun unwellIsEasyAndSaysTheHrvIsGood() {
        val v = ReadyCheck.of(fine.copy(unwell = true)) as Ready.Verdict
        assertEquals(Level.EASY, v.level)
        assertEquals("Your HRV is good, 41 ms, but you feel unwell.", v.reason)
        assertTrue(v.tip.startsWith("Keep your workout easy today."))
        assertFalse((ReadyCheck.of(fine.copy(unwell = true, hrv = 27f)) as Ready.Verdict).reason.contains("good"))
    }
}
