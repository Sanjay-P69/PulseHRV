package com.pulsehrv.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class WeekEnergyTest {
    private val noon = Calendar.getInstance().apply { set(2026, 11, 11, 12, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    private val day = 24L * 60 * 60 * 1000

    @Test fun roundTrip() {
        val e = listOf(1L to 70, 2L to 55)
        assertEquals(e, WeekEnergy.decode(WeekEnergy.encode(e)))
    }

    @Test fun decodeIgnoresJunk() = assertEquals(listOf(5L to 60), WeekEnergy.decode("x,5:60,7:"))

    @Test fun addDropsOldEntries() {
        val e = WeekEnergy.add(listOf(noon - 10 * day to 50, noon - day to 60), noon, 70)
        assertEquals(listOf(noon - day to 60, noon to 70), e)
    }

    @Test fun daysLatestPerDayAndGaps() {
        val e = listOf(noon - 6 * day to 40, noon - 2 * day to 50, noon - 3600_000 to 65, noon to 72)
        assertEquals(listOf(40, null, null, null, 50, null, 72), WeekEnergy.days(e, noon))
    }
}
