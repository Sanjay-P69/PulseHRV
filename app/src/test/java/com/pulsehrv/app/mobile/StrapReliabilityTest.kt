package com.pulsehrv.app.mobile

import com.pulsehrv.app.mobile.strap.LoggerImport
import com.pulsehrv.app.mobile.strap.NightPlan
import com.pulsehrv.app.mobile.strap.StrapDiary
import com.pulsehrv.app.mobile.strap.StrapMemory
import com.pulsehrv.app.mobile.strap.StrapSession
import com.pulsehrv.app.mobile.strap.StrapWatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class StrapReliabilityTest {
    private val utc = ZoneId.of("UTC")
    private fun at(text: String) = LocalDateTime.parse(text).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun loggerFileBecomesBeats() {
        val lines = sequenceOf("Phone timestamp;RR-interval [ms]") +
            (0 until 40).asSequence().map { "2026-12-31T22:44:%02d.000;1000".format(it) } +
            sequenceOf("junk", "2026-12-31T22:46:00.000;900")
        val p = LoggerImport.parse(lines, utc)!!
        assertEquals(41, p.beats.size)
        assertEquals(39, p.seconds[39])
        assertEquals(41, p.beats.last().seq) // one number skipped for the silence
    }

    @Test fun otherFilesAreRefused() {
        assertNull(LoggerImport.parse(sequenceOf("Phone timestamp;HR [bpm]", "2026-12-31T22:44:17.140;64"), utc))
    }

    @Test fun bunchedBeatsCountForTheMinutesTheyHappened() {
        // 120 one-second beats that all arrived at second 120.
        val s = StrapSession(0L, 120_000L, "Night", (0 until 120).map { listOf(it, 1000, 120) })
        assertEquals(2 to 2, s.captured(0L, 120_000L))
    }

    @Test fun beatsInTimeStayWhereTheyWere() {
        val s = StrapSession(0L, 60_000L, "Night", (0 until 60).map { listOf(it, 1000, it + 1) })
        assertEquals(1 to 1, s.captured(0L, 60_000L))
    }

    @Test fun silentStartIsToldAfterTenMinutes() {
        assertFalse(NightPlan.silentStart(0L, 0L, 9 * 60_000L))
        assertTrue(NightPlan.silentStart(0L, 0L, 10 * 60_000L))
        assertFalse(NightPlan.silentStart(0L, 5L, 20 * 60_000L))
    }

    @Test fun polarIsNeverLeftLongerThanAMinute() {
        assertFalse(StrapWatch.polarStale(60_000L, 0L, 0L))
        assertTrue(StrapWatch.polarStale(61_000L, 0L, 0L))
    }

    @Test fun nightBackupIsCollectedOnlyInTheMorning() {
        val since = at("2027-01-01T22:00:00")
        assertFalse(StrapMemory.due(since, at("2027-01-02T03:00:00")))
        assertTrue(StrapMemory.due(since, at("2027-01-02T07:00:00")))
        assertFalse(StrapMemory.due(0L, at("2027-01-02T07:00:00")))
    }

    @Test fun diaryKeepsOnlyTheLastLines() {
        assertEquals(listOf("b", "c"), StrapDiary.added(listOf("a", "b"), "c", keep = 2))
    }
}
