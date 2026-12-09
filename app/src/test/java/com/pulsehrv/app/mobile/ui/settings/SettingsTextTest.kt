package com.pulsehrv.app.mobile.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.Locale

class SettingsTextTest {

    private fun at(day: Int, hour: Int, minute: Int) =
        Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, day, hour, minute, 0) }.timeInMillis

    @Test fun lastSynced_never() = assertEquals("Never synced", formatLastSynced(0L, at(9, 10, 0), Locale.US))

    @Test fun lastSynced_today() = assertEquals("Today, 9:41 AM", formatLastSynced(at(9, 9, 41), at(9, 18, 0), Locale.US))

    @Test fun lastSynced_earlierDay() = assertEquals("Dec 8, 9:41 PM", formatLastSynced(at(8, 21, 41), at(9, 8, 0), Locale.US))

    @Test fun ageInput_keepsUpToThreeDigits() {
        assertEquals("58", cleanAgeInput("5a8"))
        assertEquals("123", cleanAgeInput("12345"))
        assertEquals("", cleanAgeInput("abc"))
    }
}
