package com.pulsehrv.app.mobile.strap

import org.junit.Assert.assertEquals
import org.junit.Test

class StrapBeatsTest {
    @Test fun figuresFromSteadyBeats() {
        val s = StrapSession(0, 60_000, "Reading", (0 until 60).map { listOf(it, if (it % 2 == 0) 980 else 1020) })
        val f = s.figures()!!
        assertEquals(60, f.average)
        assertEquals(40, f.rmssd)
        assertEquals(0, f.unusablePct)
        assertEquals("seconds,interval_ms,beat\n0.98,980,0\n2.0,1020,1", StrapSession(0, 0, "x", listOf(listOf(0, 980), listOf(1, 1020))).csv())
    }
}
