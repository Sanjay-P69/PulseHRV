package com.pulsehrv.app.mobile.ui.pranayama

import com.pulsehrv.app.mobile.pranayama.BreathTimeline
import com.pulsehrv.app.mobile.pranayama.PranayamaCatalog
import com.pulsehrv.app.mobile.pranayama.SessionConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class BreathWaveTest {

    @Test fun lineStaysFlatUntilTheFirstBreathStarts() {
        val phases = BreathTimeline.build(SessionConfig(PranayamaCatalog.byId("calm_six")!!, 5.0, 3))
        val corners = lineCorners(phases, -6.0, 8.0)
        assertEquals(listOf(-6.0, 0.0, phases[0].endSec), corners.take(3))
        assertEquals(8.0, corners.last(), 0.0)
        assertEquals(0.0, heightAt(phases, 0.0), 0.0)
    }
}