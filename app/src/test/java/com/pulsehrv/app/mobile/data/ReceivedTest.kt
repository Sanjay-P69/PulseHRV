package com.pulsehrv.app.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.Locale

class ReceivedTest {
    private fun at(day: Int, hour: Int, minute: Int) = Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, day, hour, minute) }.timeInMillis

    @Test
    fun newestFirstAndTodayOnly() {
        val times = mapOf(Received.STRAP to at(29, 18, 52), Received.WATCH to at(29, 19, 42), Received.FITIFY to at(28, 23, 0))
        assertEquals("Updated: Watch 7:42 PM · Strap 6:52 PM", Received.line(times, at(29, 20, 0), Locale.US))
    }

    @Test
    fun nothingToday() {
        assertNull(Received.line(mapOf(Received.WATCH to at(28, 19, 0)), at(29, 8, 0), Locale.US))
        assertNull(Received.line(emptyMap(), at(29, 8, 0), Locale.US))
    }
}
