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
    private val normal = Range(40f, 48f, 20)
    /** Above normal, week normal, slept and rested as usual. */
    private val fine = Input(20, 52f, normal, 44f, 430, 425, effort(62), Range(45f, 80f, 10), dayUsual = Range(27f, 47f, 90))
    private fun verdict(i: Input) = ReadyCheck.of(i) as Ready.Verdict
    private fun level(i: Input) = verdict(i).level

    @Test fun startsAfterFourteenNights() {
        assertEquals(Ready.Learning(13), ReadyCheck.of(fine.copy(nights = 13)))
        assertTrue(ReadyCheck.of(fine.copy(nights = 14)) is Ready.Verdict)
        assertEquals(Ready.NoReading("why"), ReadyCheck.of(fine.copy(hrv = null, missing = "why")))
    }

    @Test fun theApprovedTableRowByRow() {
        val below = 31f; val inside = 44f; val above = 52f
        listOf(below, inside, above, null).forEach { assertEquals(Level.EASY, level(fine.copy(hrv = below, week = it))) }
        assertEquals(Level.EASY, level(fine.copy(hrv = inside, week = below)))
        assertEquals(Level.NORMAL, level(fine.copy(hrv = inside, week = inside)))
        assertEquals(Level.NORMAL, level(fine.copy(hrv = inside, week = above)))
        assertEquals(Level.NORMAL, level(fine.copy(hrv = above, week = below)))
        assertEquals(Level.HARD, level(fine.copy(hrv = above, week = inside)))
        assertEquals(Level.HARD, level(fine.copy(hrv = above, week = above)))
        assertEquals(Level.NORMAL, level(fine.copy(week = null))) // under 3 nights this week
    }

    @Test fun shortSleepAHardDayOrAnUnknownIsNeverHard() {
        assertEquals(Level.HARD, level(fine.copy(yesterday = DayEffort.Rest)))
        assertEquals(Level.HARD, level(fine.copy(yesterday = null))) // workouts switched off
        assertEquals(Level.HARD, level(fine.copy(asleepMin = 395))) // 30 min is not more than 30
        listOf(fine.copy(asleepMin = 391), fine.copy(yesterday = effort(95)), fine.copy(yesterday = DayEffort.Unknown), fine.copy(usualEffort = null), fine.copy(asleepMin = null), fine.copy(usualAsleepMin = null))
            .forEach { assertEquals(Level.NORMAL, level(it)); assertEquals(Level.NORMAL, level(it.copy(day = 60f))) } // nor may the day lift it there
    }

    @Test fun theDayMovesItOneStepAndSaysSo() {
        val easy = fine.copy(hrv = 31f)
        val up = verdict(easy.copy(day = 50f))
        assertEquals(Level.NORMAL, up.level); assertEquals(Level.EASY, up.morning) // never Easy to Hard
        assertEquals("Moved up to Normal: your last 3 readings are above your usual.", up.reason)
        assertEquals(Level.EASY, level(easy.copy(day = 47f))) // inside the daytime normal
        assertEquals(Level.EASY, level(easy.copy(day = 20f)))
        assertEquals(Level.NORMAL, level(fine.copy(day = 20f)))
        assertEquals(Level.HARD, level(fine.copy(hrv = 44f, day = 50f)))
        assertEquals(Level.EASY, level(easy.copy(day = 50f, dayUsual = null)))
    }

    @Test fun unwellIsEasyWhateverTheNumbersSay() {
        val v = verdict(fine.copy(unwell = true, day = 60f))
        assertEquals(Level.EASY, v.level)
        assertEquals("Your night HRV is good, but you feel unwell.", v.reason)
        assertFalse(verdict(fine.copy(unwell = true, hrv = 27f)).reason.contains("good"))
    }

    @Test fun wordsAgreeWithTheRoundedFigures() {
        assertEquals(Level.EASY, level(fine.copy(hrv = 39.4f)))
        assertEquals(Level.NORMAL, level(fine.copy(hrv = 39.6f))) // shown as 40, which is inside
    }

    @Test fun everyTopicHasRulesAndEveryResearchLabelASource() {
        HowItWorks.Topic.entries.forEach { t ->
            assertTrue(t.rules.isNotEmpty())
            t.rules.filter { it.research }.forEach { assertTrue(it.text, it.link!!.startsWith("https://")) }
        }
        val mine = HowItWorks.mine(HowItWorks.Topic.ADVICE, ReadyCheck.of(fine.copy(readings = 7)), null)!!
        assertTrue(mine, mine.startsWith("Last night: 52 ms, from 7 good readings.") && "Your normal: 40 to 48 ms." in mine)
    }
}
