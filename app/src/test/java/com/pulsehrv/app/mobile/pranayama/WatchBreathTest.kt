package com.pulsehrv.app.mobile.pranayama

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchBreathTest {
    @Test fun theLineRisesHoldsAndFalls() {
        val phases = BreathTimeline.build(SessionConfig(PranayamaCatalog.byId("box")!!))
        val said = (0..3).map { WatchBreath.message(phases, it, 1.0)!!.split('|') }
        assertEquals(listOf("Inhale", "Hold", "Exhale", "Hold"), said.map { it[0] })
        assertEquals(listOf("0" to "1", "1" to "1", "1" to "0", "0" to "0"), said.map { it[4] to it[5] })
        assertEquals("0", said[1][3])
        assertEquals("0", said[1][6])
        assertTrue(WatchBreath.message(phases, phases.size, 1.0) == null)
    }
}