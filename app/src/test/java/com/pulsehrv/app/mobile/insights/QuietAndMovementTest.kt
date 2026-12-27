package com.pulsehrv.app.mobile.insights

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuietAndMovementTest {
    private val min = 60_000L
    /** Every 5 minutes, except between [a] and [b]. */
    private fun samples(to: Long, a: Long, b: Long) = (0..to / 5).map { it * 5 }.filter { it <= a || it >= b }.map { it * min to 70 }

    @Test fun `a gap takes the watch's reason, else says there is no data`() {
        val s = samples(600, 300, 375)
        assertEquals(listOf(QuietTimes.Quiet(300 * min, 375 * min, QuietTimes.Why.CHARGING)), QuietTimes.of(s, listOf(363 * min to "CHARGING"), 0, 600 * min, live = false))
        assertEquals(QuietTimes.Why.OFF_WRIST, QuietTimes.of(s, listOf(363 * min to "OFF_BODY"), 0, 600 * min, false).single().why)
        assertEquals(QuietTimes.Why.UNKNOWN, QuietTimes.of(s, listOf(120 * min to "CHARGING", 363 * min to "BUSY"), 0, 600 * min, false).single().why)
    }

    @Test fun `the last stretch of today is not called missing unless the watch said why`() {
        val s = samples(300, 1000, 0)
        assertTrue(QuietTimes.of(s, emptyList(), 0, 500 * min, live = true).isEmpty())
        assertEquals(QuietTimes.Why.CHARGING, QuietTimes.of(s, listOf(363 * min to "CHARGING"), 0, 500 * min, live = true).single().why)
        assertEquals(QuietTimes.Why.UNKNOWN, QuietTimes.of(s, emptyList(), 0, 500 * min, live = false).single().why)
    }

    @Test fun `walks are ten-minute slices with enough steps, joined`() {
        fun slice(i: Int, steps: Long) = Movement.Slice(i * 10 * min, (i + 1) * 10 * min, steps)
        val w = Movement.walks(listOf(slice(0, 40), slice(1, 900), slice(2, 1000), slice(3, 499), slice(5, 500)))
        assertEquals(listOf(Movement.Slice(10 * min, 30 * min, 1900), slice(5, 500)), w)
    }

    @Test fun `steps and floors in words, nothing when nothing was shared`() {
        assertEquals("6,420 steps, 8 floors", Movement.Day(6420, 8).text)
        assertEquals("1 floor", Movement.Day(null, 1).text)
        assertNull(Movement.Day(0, null).text)
    }
}
