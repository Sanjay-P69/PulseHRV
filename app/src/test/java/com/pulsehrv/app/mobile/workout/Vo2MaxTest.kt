package com.pulsehrv.app.mobile.workout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Vo2MaxTest {
    private val day = 86_400_000L
    private val now = 100 * day

    @Test fun estimateUsesMiddleMorningPulse() {
        // HRmax for 58 = 208 - 40.6 = 167.4; resting = middle of 58, 60, 70 = 60; 15.3 * 167.4 / 60 = 42.7
        val v = Vo2Max.estimate(58, listOf(now - day to 58, now - 2 * day to 70, now - 3 * day to 60), now)!!
        assertEquals(42.7, v.value, 0.05)
        assertEquals(60, v.restingBpm)
        assertFalse(v.measured)
    }

    @Test fun estimateNeedsThreeRecentMornings() {
        assertNull(Vo2Max.estimate(58, listOf(now - day to 58, now - 2 * day to 60), now))
        assertNull(Vo2Max.estimate(58, listOf(now - 40 * day to 58, now - 41 * day to 60, now - 42 * day to 61), now))
        assertNull(Vo2Max.estimate(58, listOf(now - day to 0, now - 2 * day to 0, now - 3 * day to 60), now))
    }

    @Test fun measuredValueWinsOverEstimate() {
        val m = Vo2Max.pick(Vo2Max(38.4, measured = true, date = now - 5 * day), Vo2Max.estimate(58, listOf(now - day to 58, now - 2 * day to 60, now - 3 * day to 62), now))!!
        assertTrue(m.measured); assertEquals(38.4, m.value, 0.001)
    }

    @Test fun ageMissingUsesForty() {
        // 208 - 28 = 180; 15.3 * 180 / 60 = 45.9
        assertEquals(45.9, Vo2Max.estimate(null, listOf(now - day to 60, now - 2 * day to 60, now - 3 * day to 60), now)!!.value, 0.05)
    }
}
