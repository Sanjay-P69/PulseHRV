package com.pulsehrv.app.mobile.data

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment

/**
 * The watch and other phone code read these exact keys and messages, so they must not change.
 * Each test checks: what is saved, what is sent to the watch, and what the screen state shows.
 */
@RunWith(AndroidJUnit4::class)
class SettingsRepositoryTest {

    private val sent = mutableListOf<Pair<String, String>>()
    private lateinit var context: Context
    private lateinit var repo: SettingsRepository

    private val prefs get() = context.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE)

    @Before fun setUp() {
        context = RuntimeEnvironment.getApplication()
        prefs.edit().clear().commit()
        repo = SettingsRepository(context) { path, payload -> sent += path to String(payload) }
    }

    @Test fun defaults_matchWhatTheWatchAssumes() {
        assertEquals(WatchSettings("1H", 25, 0, false, 6, 9), repo.watchSettings.value)
        assertEquals(ProfileSettings(0, ""), repo.profile.value)
        assertEquals(emptyList<Pair<String, String>>(), sent)
    }

    @Test fun interval_saidAgainForAWatchThatMissedIt() {
        repo.setIntervalMode("OFF")
        sent.clear()
        repo.resendInterval()
        assertEquals(listOf("/set_auto_interval" to "OFF"), sent)
    }

    @Test fun interval_savedAndSent() {
        repo.setIntervalMode("2H")
        assertEquals("2H", prefs.getString("auto_interval_mode", null))
        assertEquals(listOf("/set_auto_interval" to "2H"), sent)
        assertEquals("2H", repo.watchSettings.value.intervalMode)
    }

    @Test fun beatFilter_savedAndSent() {
        repo.setBeatFilter(30, 150)
        assertEquals(30, prefs.getInt("beat_filter_tolerance_pct", -1))
        assertEquals(150, prefs.getInt("beat_filter_cap_ms", -1))
        assertEquals(listOf("/set_beat_filter" to "30|150"), sent)
    }

    @Test fun morning_savedAndSent() {
        repo.setMorning(true, 5, 8)
        assertEquals(true, prefs.getBoolean("morning_enabled", false))
        assertEquals(5, prefs.getInt("morning_start_hour", -1))
        assertEquals(8, prefs.getInt("morning_end_hour", -1))
        assertEquals(listOf("/set_morning" to "1|5|8"), sent)
    }

    @Test fun silentNight_savedAndSent() {
        assertEquals("on until switched off", true, repo.watchSettings.value.silentNight)
        repo.setSilentNight(false)
        assertEquals(false, prefs.getBoolean("silent_night", true))
        assertEquals("/set_silent_night", sent.single().first)
        assertEquals(false, repo.watchSettings.value.silentNight)
    }

    @Test fun chartsMorningOnly_savedOnThePhoneOnly() {
        repo.setChartsMorningOnly(false)
        assertEquals(false, repo.watchSettings.value.chartsMorningOnly)
        repo.reload()
        assertEquals(false, repo.watchSettings.value.chartsMorningOnly)
        assertEquals(emptyList<Pair<String, String>>(), sent)
    }

    @Test fun profile_savedButNotSentToWatch() {
        repo.setAge(58); repo.setSex("M")
        assertEquals(58, prefs.getInt("profile_age", 0))
        assertEquals("M", prefs.getString("profile_sex", null))
        assertEquals(emptyList<Pair<String, String>>(), sent)
    }

    @Test fun reload_picksUpValuesSavedElsewhere() {
        prefs.edit().putString("auto_interval_mode", "NIGHT").putInt("profile_age", 40).commit()
        repo.reload()
        assertEquals("NIGHT", repo.watchSettings.value.intervalMode)
        assertEquals(40, repo.profile.value.age)
    }

    @Test fun morningWindow_rules() {
        val s = WatchSettings(morningStartHour = 6, morningEndHour = 9)
        assertEquals(5 to 9, s.morningStartEarlier())
        assertEquals(7 to 9, s.morningStartLater())
        assertEquals(6 to 8, s.morningEndEarlier())
        assertEquals(6 to 10, s.morningEndLater())
        // Never before midnight, never past 24:00, never shorter than one hour
        assertNull(WatchSettings(morningStartHour = 0, morningEndHour = 9).morningStartEarlier())
        assertNull(WatchSettings(morningStartHour = 6, morningEndHour = 24).morningEndLater())
        val oneHour = WatchSettings(morningStartHour = 6, morningEndHour = 7)
        assertNull(oneHour.morningStartLater())
        assertNull(oneHour.morningEndEarlier())
    }
}
