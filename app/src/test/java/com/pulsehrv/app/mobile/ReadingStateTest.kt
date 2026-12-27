package com.pulsehrv.app.mobile

import com.pulsehrv.app.mobile.ReadingInsights.State
import org.junit.Assert.assertEquals
import org.junit.Test

/** The one rule behind the only four words: Recovered, Balanced, Busy, Strained. */
class ReadingStateTest {
    private val today = ReadingTrends.dayStart(1_797_500_000_000L)
    private val range = PersonalNormal.Range(40f, 60f, 20, 30)
    private val base = ReadingInsights.baseline(emptyList()).copy(normal = PersonalNormal.Ranges(range, range, mapOf(PersonalNormal.Kind.DAYTIME to range)))

    private fun state(rmssd: Float, stress: Int = 30) =
        ReadingInsights.state(MeasurementSession(timestamp = today + 14 * 3_600_000L, rmssdStandard = rmssd, stressBaevsky = stress), base)

    @Test fun onlyFourWords() = assertEquals(listOf("Recovered", "Balanced", "Busy", "Strained"), State.entries.map { it.title })
    @Test fun aboveRange_isRecovered() = assertEquals(State.RECOVERED, state(60.1f))
    @Test fun insideRange_isBalanced() { assertEquals(State.BALANCED, state(60f)); assertEquals(State.BALANCED, state(40f)) }
    @Test fun belowRange_isBusy() = assertEquals(State.BUSY, state(39f))
    @Test fun farBelowRange_isStrained() { assertEquals(State.STRAINED, state(30f)); assertEquals(State.BUSY, state(30.1f)) }
    @Test fun highStress_isBusy_andStrainedWhenAlsoBelow() {
        assertEquals(State.BUSY, state(50f, 65)); assertEquals(State.BUSY, state(70f, 65)); assertEquals(State.STRAINED, state(39f, 65))
        assertEquals(State.BALANCED, state(50f, 64))
    }

    @Test fun busyInsideTheRangeSaysItIsTheStress() {
        fun said(rmssd: Float, stress: Int) = ReadingInsights.sentence(MeasurementSession(timestamp = today + 14 * 3_600_000L, rmssdStandard = rmssd, stressBaevsky = stress), base)
        assertEquals("Your stress was high, 68%, though your HRV is fine. Take a short break when you can.", said(50f, 68))
        assertEquals(State.BUSY.sentence, said(39f, 30)); assertEquals(State.BALANCED.sentence, said(50f, 30))
    }

    @Test fun rangeIsNamedOnScreen() = assertEquals("Above your 30-day daytime normal, 40–60\u00A0ms",
        ReadingInsights.placeText(MeasurementSession(timestamp = today + 14 * 3_600_000L, rmssdStandard = 61f), base.copy(normal = base.normal!!.copy(byKind = mapOf(PersonalNormal.Kind.DAYTIME to range)))))

    @Test fun everyAdviceStartsWithTheSameSentenceTodayShows() = State.entries.forEach {
        assertEquals(true, ReadingInsights.recommendation(it).startsWith(it.advice)); assertEquals("${it.meaning} ${it.advice}", it.sentence)
    }
}
