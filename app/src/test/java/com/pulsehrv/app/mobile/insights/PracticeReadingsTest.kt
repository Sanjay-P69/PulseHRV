package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class PracticeReadingsTest {
    private val start = 10_000_000_000L
    private val practice = PracticeRecord("calm_six", 60, 600, 5.0, null, start, true)
    private val end = practice.endTs

    private fun reading(ended: Long, rmssd: Float = 58f) = MeasurementSession(id = "$ended", timestamp = ended, durationSeconds = 180, rmssdStandard = rmssd)

    @Test fun readingAlongsideCountsAsDuringButBeforeAndAfterDoNot() {
        assertTrue(PracticeReadings.isDuring(reading(start + 200_000), listOf(practice)))
        assertTrue(PracticeReadings.isDuring(reading(end + 60_000), listOf(practice)))     // started 2 min before the end
        assertFalse(PracticeReadings.isDuring(reading(start), listOf(practice)))           // taken just before
        assertFalse(PracticeReadings.isDuring(reading(end + 190_000), listOf(practice)))   // the check right after
    }

    @Test fun hrvIsTheReadingAlongsideElseTheMiddleOfTheLiveLine() {
        val live = practice.copy(hrvLine = listOf(listOf(30, 40), listOf(34, 60), listOf(38, 50)))
        assertEquals(50, PracticeReadings.hrvDuring(live, emptyList()))
        assertEquals(58, PracticeReadings.hrvDuring(live, listOf(reading(start + 200_000))))
        assertNull(PracticeReadings.hrvDuring(practice, emptyList()))
    }

    @Test fun nightGraphIsTenToSixAndStretchesForSleepOutsideIt() {
        fun at(day: Int, hour: Int) = Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, day, hour, 0) }.timeInMillis
        assertEquals(at(22, 22) to at(23, 6), NightWindow.of(at(22, 23), at(23, 5)))
        assertEquals(at(22, 21) to at(23, 7), NightWindow.of(at(22, 21), at(23, 7)))
        assertEquals(listOf(at(22, 22), at(23, 0), at(23, 2), at(23, 4), at(23, 6)), NightWindow.ticks(at(22, 21) + 30 * 60_000L, at(23, 7) + 30 * 60_000L))
    }
}
