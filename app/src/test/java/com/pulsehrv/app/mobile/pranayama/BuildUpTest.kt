package com.pulsehrv.app.mobile.pranayama

import org.junit.Assert.assertEquals
import org.junit.Test

class BuildUpTest {
    @Test fun stepsAfterThreeFullSessions() {
        var b = BuildUp(on = true)
        repeat(2) { b = b.afterSession(listOf(4.0, 0.0, 8.0, 0.0)) }
        assertEquals(0, b.steps)
        b = b.afterSession(listOf(4.0, 0.0, 8.0, 0.0))
        assertEquals(1, b.steps)
        assertEquals(listOf(4.1, 0.0, 8.2, 0.0), b.apply(listOf(4.0, 0.0, 8.0, 0.0)))
    }

    @Test fun neverPassesTheChosenTop() {
        val b = BuildUp(on = true, steps = 50, maxInSec = 6)
        assertEquals(listOf(6.0, 2.0, 12.0, 0.0), b.apply(listOf(4.0, 2.0, 8.0, 0.0)))
        assertEquals(b, b.afterSession(listOf(6.0, 2.0, 12.0, 0.0)))
    }

    @Test fun offChangesNothing() {
        val secs = listOf(4.0, 0.0, 8.0, 0.0)
        assertEquals(secs, BuildUp(on = false, steps = 5).apply(secs))
    }

    @Test fun aLongOutBreathPracticeBuildsInTheSession() {
        val p = PranayamaCatalog.byId("long_out")!!
        val c = SessionConfig(p, build = BuildUp(on = true, steps = 2))
        assertEquals(4.2, BreathTimeline.build(c).first().durationSec, 0.001)
    }

    @Test fun theOutBreathHasACeiling() {
        assertEquals(listOf(5.3, 0.0, 16.0, 0.0), BuildUp(on = true, steps = 50).apply(listOf(4.0, 0.0, 12.0, 0.0)))
    }

    @Test fun practicesWithHoldsOrAFixedPaceDoNotBuild() {
        listOf("box", "four_seven_eight", "calm_six").forEach { id ->
            PranayamaCatalog.byId(id)?.let { assertEquals(id, false, SessionConfig(it).canBuildUp) }
        }
    }
}
