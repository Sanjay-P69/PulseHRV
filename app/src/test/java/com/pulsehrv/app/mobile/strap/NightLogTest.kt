package com.pulsehrv.app.mobile.strap

import org.junit.Assert.assertEquals
import org.junit.Test

class NightLogTest {
    private val m = 60_000L

    @Test fun eachHoleIsNamedByWhatWasHeardInIt() {
        val log = NightLog(0L)
        log.link(true)
        log.packet(1_000L, contact = true, hasBeats = true)
        log.link(false); log.link(true)
        log.packet(5 * m, true, true)
        log.packet(6 * m, contact = false, hasBeats = false)
        log.packet(9 * m, true, true)
        log.packet(14 * m, true, true)
        assertEquals(listOf(NightLog.BLUETOOTH, NightLog.SKIN, NightLog.SILENT), log.breaks(14 * m).map { it.why })
        assertEquals(4, log.breaks(17 * m).size)
    }

    @Test fun aStrapPutOnLateIsNotALostLink() {
        val log = NightLog(0L)
        log.link(false)
        log.link(true)
        log.packet(5 * m, true, true)
        assertEquals(listOf(NightLog.NOT_YET), log.breaks(5 * m).map { it.why })
    }

    @Test fun onlyMinutesWithEnoughBeatsCount() {
        val beats = (0 until 60).map { listOf(it, 1000, it) } + listOf(listOf(60, 1000, 200))
        val s = StrapSession(0L, 10 * m, "Night", beats)
        assertEquals(1 to 10, s.captured())
        assertEquals(1 to 20, s.captured(0L, 20 * m))
    }
}
