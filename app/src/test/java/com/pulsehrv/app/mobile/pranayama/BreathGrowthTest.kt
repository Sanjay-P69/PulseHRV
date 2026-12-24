package com.pulsehrv.app.mobile.pranayama

import org.junit.Assert.assertEquals
import org.junit.Test

class BreathGrowthTest {
    private val box = PranayamaCatalog.byId("box")!!
    private fun ins(c: SessionConfig) = BreathTimeline.build(c).filter { it.type == BreathPhaseType.INHALE }.map { it.durationSec }

    @Test fun everyFiveBreathsFivePercentLonger_stoppingAtTwenty() {
        val s = ins(SessionConfig(box, cycles = 30, grow = true))
        assertEquals(listOf(4.0, 4.2, 4.4, 4.6, 4.8, 4.8), listOf(0, 5, 10, 15, 20, 29).map { s[it] })
    }

    @Test fun switchedOffNothingChanges() = assertEquals(setOf(4.0), ins(SessionConfig(box, cycles = 30)).toSet())

    @Test fun aHoldNeverGrowsPastFifteenSeconds() {
        assertEquals(15.0, BreathTimeline.grown(listOf(4.0, 14.0, 4.0, 0.0), 20)[1], 0.0)
        assertEquals(18.0, BreathTimeline.grown(listOf(4.0, 18.0, 4.0, 0.0), 20)[1], 0.0)
    }

    @Test fun onlyAHoldOverTwelveSecondsIsCautioned() {
        val c = SessionConfig(box, cycles = 1, parts = listOf(listOf(13.0, 12.0, 4.0, 12.5)))
        assertEquals(listOf(false, false, false, true), BreathTimeline.build(c).map(BreathTimeline::isLongHold))
    }

    @Test fun afterACallTheSameBreathStartsAgainFromItsInBreath() {
        val phases = BreathTimeline.build(SessionConfig(box, cycles = 3))
        assertEquals(16.0, BreathTimeline.breathStart(phases, 27.0), 0.0)
        assertEquals(0.0, BreathTimeline.breathStart(phases, -1.0), 0.0)
        val rested = BreathTimeline.build(SessionConfig(box, cycles = 3, restSec = 60))
        assertEquals(70.0, BreathTimeline.breathStart(rested, 70.0), 0.0)
    }

    @Test fun howLongPicksTheNearestWholeBreaths() {
        val c = SessionConfig(box, grow = true)
        val n = BreathTimeline.cyclesForDuration(c, 600.0)
        val off = { k: Int -> kotlin.math.abs(BreathTimeline.totalSec(c.copy(cycles = k)) - 600.0) }
        assertEquals(true, off(n) <= off(n - 1) && off(n) <= off(n + 1))
    }
}
