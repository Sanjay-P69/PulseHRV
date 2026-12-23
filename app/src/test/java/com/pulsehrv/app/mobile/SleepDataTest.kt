package com.pulsehrv.app.mobile

import com.pulsehrv.app.mobile.HealthConnectRepository.Sleep
import org.junit.Assert.assertEquals
import org.junit.Test

class SleepDataTest {
    private val h = 3_600_000L
    private fun night(d: Int, hours: Int = 7, deep: Long = 60) = Sleep(d * 24 * h, d * 24 * h + hours * h, mapOf("Deep" to deep, "Awake" to 20L), 2)

    @Test fun oldNightsStay_whenHealthConnectNoLongerHasThem() {
        val d = SleepData(listOf(night(2), night(1))).with(listOf(night(40), night(39)))
        assertEquals(listOf(40L, 39L, 2L, 1L), d.nights.map { it.start / (24 * h) })
    }

    @Test fun aNightReadAgainIsReplaced_notDoubled() {
        val longer = night(5, 8, 75).copy(start = 5 * 24 * h - 600_000L) // Samsung Health corrected the start
        assertEquals(listOf(longer), SleepData(listOf(night(5))).with(listOf(longer)).nights)
        assertEquals(1, SleepData(listOf(night(5))).with(listOf(night(5))).nights.size)
    }

    @Test fun backupRoundTripAndMerge() {
        val a = SleepData(listOf(night(3), night(2)))
        assertEquals(a, SleepData.fromJson(a.toJson()))
        assertEquals(listOf(4L, 3L, 2L), a.mergedWith(SleepData(listOf(night(4), night(3, deep = 10))), merge = true).nights.map { it.start / (24 * h) })
        assertEquals("the phone's own night wins", 60L, a.mergedWith(SleepData(listOf(night(3, deep = 10))), merge = true).nights.first().stages["Deep"])
        assertEquals(1, a.mergedWith(SleepData(listOf(night(9))), merge = false).nights.size)
        assertEquals(SleepData(), SleepData.fromJson("{}")); assertEquals(SleepData(), SleepData.fromJson(null))
    }
}
