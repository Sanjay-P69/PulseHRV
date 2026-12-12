package com.pulsehrv.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Spo2ReadingTest {
    @Test fun readsThePhonesAnswer() {
        assertEquals(Spo2Reading(97f, 1000L), Spo2Reading.parse("97.0;1000"))
    }

    @Test fun oddAnswersAreIgnored() {
        listOf("none", "", "97", "97;", "97;0", "abc;1000", "0;1000", "140;1000", "NaN;1000").forEach {
            assertNull(it, Spo2Reading.parse(it))
        }
    }

    @Test fun oldValuesAreNotFresh() {
        val now = 1_000L * 3600_000L
        assertTrue(Spo2Reading(97f, now - 35 * 3600_000L).isFresh(now))
        assertFalse(Spo2Reading(97f, now - 37 * 3600_000L).isFresh(now))
        assertFalse(Spo2Reading(97f, now + 3600_000L).isFresh(now))
    }
}
