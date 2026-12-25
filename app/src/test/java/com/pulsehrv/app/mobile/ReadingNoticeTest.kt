package com.pulsehrv.app.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadingNoticeTest {
    private val now = 1_000_000_000L
    private val auto = MeasurementSession(timestamp = now - 60_000L, triggerType = "HOURLY_SCHEDULED", rmssdStandard = 47.4f, heartRateAvg = 62, stressBaevsky = 25, energyWelltory = 70)

    @Test fun automaticReadingGetsABriefCard() {
        val c = ReadingNotice.card(auto, "Balanced", "3:00 PM", now, 0L)!!
        assertEquals("Auto reading · 3:00 PM", c.title)
        assertEquals("HRV 47 ms · Heart 62 bpm · Balanced", c.text)
    }

    @Test fun manualOldAndAlreadyPassedReadingsGetNone() {
        assertNull(ReadingNotice.card(auto.copy(triggerType = "MANUAL_180S"), "Balanced", "3:00 PM", now, 0L))
        assertNull(ReadingNotice.card(auto.copy(timestamp = now - 7 * 3600_000L), "Balanced", "3:00 PM", now, 0L))
        assertNull(ReadingNotice.card(auto, "Balanced", "3:00 PM", now, auto.timestamp))
    }

    @Test fun weakSignalSaysSo() {
        assertEquals("Signal was weak, so it is not counted.", ReadingNotice.card(auto.copy(isLowQuality = true), "Balanced", "3:00 PM", now, 0L)!!.text)
    }
}
