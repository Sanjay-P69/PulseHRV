package com.pulsehrv.app.mobile.insights

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseReportTest {
    private val today = 1_000L
    private fun has(show: Boolean = true, fitify: List<Long> = emptyList(), shared: List<Pair<String, Long>> = emptyList(), strap: List<Long> = emptyList()) =
        ExerciseReport.has(today, show, fitify, shared, setOf("chosen"), strap)

    @Test fun onlyWhatTheReportDrawsCounts() {
        assertFalse(has())
        assertFalse(has(shared = listOf("other" to 2_000L)))
        assertFalse(has(fitify = listOf(500L)))
        assertFalse(has(show = false, fitify = listOf(2_000L)))
        assertTrue(has(shared = listOf("chosen" to 2_000L)))
        assertTrue(has(fitify = listOf(2_000L)))
        assertTrue(has(show = false, strap = listOf(2_000L)))
    }
}
