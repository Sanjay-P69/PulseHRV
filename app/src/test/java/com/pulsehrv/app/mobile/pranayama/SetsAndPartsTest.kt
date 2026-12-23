package com.pulsehrv.app.mobile.pranayama

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SetsAndPartsTest {
    private val stress = PranayamaCatalog.byId("stress_relief")!!
    private val morning = PranayamaCatalog.byId(PranayamaCatalog.MORNING)!!
    private val kriya = PranayamaCatalog.byId(PranayamaCatalog.SUDARSHAN_KRIYA)!!

    @Test fun stressRelief_pauseGrowsByOneUpToEight_25Breaths() {
        val c = SessionConfig(stress)
        assertEquals(25, c.cycles)
        val holds = (1..25).map { n -> BreathTimeline.build(c).filter { it.cycle == n && it.type == BreathPhaseType.HOLD_OUT }.sumOf { it.durationSec } }
        assertEquals(listOf(0.0, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 8.0, 8.0), holds.take(11))
        assertEquals(8.0, holds.last(), 1e-9)
        val own = BreathTimeline.build(c.copy(ramp = Ramp(2.0, 2.0, 6.0))).filter { it.type == BreathPhaseType.HOLD_OUT }.map { it.durationSec }
        assertEquals(listOf(2.0, 4.0, 6.0, 6.0), own.take(4))
    }

    @Test fun advanced_eachPartOnItsOwn_andBoxNamesFollowTheSeconds() {
        val c = SessionConfig(morning)
        val parts = (0 until morning.stages.size).map { c.secondsOf(it) }.toMutableList()
        val box9 = morning.stages.indexOfFirst { it.name == "Box 9" }
        parts[box9] = listOf(10.0, 10.0, 10.0, 10.0)
        val adv = c.copy(parts = parts)
        assertEquals("Box 10", adv.stages[box9].name)
        val first = BreathTimeline.build(adv).first { it.stageName == "Box 10" }
        assertEquals(10.0, first.durationSec, 1e-9)
    }

    @Test fun plusOneSet_addsTheWholeSetBeforeKriyasFinish() {
        val c = SessionConfig(kriya, cycles = kriya.cyclesPerPass * 2)
        val phases = BreathTimeline.build(c)
        val more = BreathTimeline.addSet(phases, kriya)
        val perSet = phases.filter { it.round == 1 && it.stageName != kriya.finish!!.name }
        assertEquals(phases.last().endSec + (perSet.last().endSec - perSet.first().startSec), more.last().endSec, 1e-6)
        assertEquals(kriya.finish!!.name, more.last().stageName)
        assertEquals(3, more.filter { it.stageName != kriya.finish!!.name }.maxOf { it.round })
        assertTrue("done part unchanged", more.take(10) == phases.take(10))
    }
}
