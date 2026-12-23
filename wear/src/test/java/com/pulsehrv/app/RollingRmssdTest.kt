package com.pulsehrv.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RollingRmssdTest {
    /** Intervals that step by 20 ms each beat: RMSSD is 20. */
    private fun beats(n: Int, first: Int = 0) = (first until first + n).map { RawIbi(it, if (it % 2 == 0) 1000 else 1020) }

    @Test fun nothingUntilThereIsEnoughSignal() {
        assertNull(RollingRmssd.of(emptyList()))
        assertNull(RollingRmssd.of(beats(40)))
    }

    @Test fun rmssdOfASteadyMinute() {
        assertEquals(20, RollingRmssd.of(beats(60)))
    }

    @Test fun onlyTheNewestMinuteCounts() {
        val wild = (0 until 60).map { RawIbi(it, if (it % 2 == 0) 900 else 1100) }
        assertEquals(20, RollingRmssd.of(wild + beats(70, 60)))
    }
}
