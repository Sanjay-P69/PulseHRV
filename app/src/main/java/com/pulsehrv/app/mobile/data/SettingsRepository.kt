package com.pulsehrv.app.mobile.data

import android.content.Context
import com.google.android.gms.wearable.Wearable
import com.pulsehrv.app.mobile.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Settings the phone keeps and also sends to the watch. Defaults match what the watch assumes. */
data class WatchSettings(
    val intervalMode: String = "1H",
    val beatFilterTolerancePct: Int = 25,
    val beatFilterCapMs: Int = 0,
    val morningEnabled: Boolean = false,
    val morningStartHour: Int = 6,
    val morningEndHour: Int = 9,
    /** Where a reading's beats come from: "PULSE" = our beat finder (default), "SAMSUNG" = Samsung's beats. */
    val beatSource: String = "PULSE",
    /** Automatic readings from 10 PM to 6 AM make no sound, vibration or screen light. */
    val silentNight: Boolean = true,
    /** Week and Month in History use one morning reading a day. Phone only. */
    val chartsMorningOnly: Boolean = true
) {
    // Morning window rules: start ≥ 00:00, end ≤ 24:00, and the window is at least one hour long.
    // Each returns null when the step isn't allowed.
    fun morningStartEarlier(): Pair<Int, Int>? = if (morningStartHour > 0) (morningStartHour - 1) to morningEndHour else null
    fun morningStartLater(): Pair<Int, Int>? = if (morningStartHour + 1 < morningEndHour) (morningStartHour + 1) to morningEndHour else null
    fun morningEndEarlier(): Pair<Int, Int>? = if (morningEndHour - 1 > morningStartHour) morningStartHour to (morningEndHour - 1) else null
    fun morningEndLater(): Pair<Int, Int>? = if (morningEndHour < 24) morningStartHour to (morningEndHour + 1) else null
}

/** Age and sex for calorie estimates (Health Connect has neither). 0 / "" mean "not entered". */
data class ProfileSettings(val age: Int = 0, val sex: String = "")

/** Sends one message to every connected watch. Replaced by a fake in tests. */
fun interface WatchMessenger {
    fun send(path: String, payload: ByteArray)
}

/**
 * Owns the phone's settings store ("pulse_prefs") for the Settings screen, and sends watch settings
 * to the watch. Keys, defaults, message paths and payloads are the ones the watch and
 * [com.pulsehrv.app.mobile.ReadingRecalc] / [UserProfile] read; don't rename them.
 */
class SettingsRepository(
    context: Context,
    private val watch: WatchMessenger = wearableMessenger(context)
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _watchSettings = MutableStateFlow(readWatchSettings())
    val watchSettings: StateFlow<WatchSettings> = _watchSettings.asStateFlow()

    private val _profile = MutableStateFlow(readProfile())
    val profile: StateFlow<ProfileSettings> = _profile.asStateFlow()

    /** Re-reads the store, e.g. when the Settings screen opens. */
    fun reload() {
        _watchSettings.value = readWatchSettings()
        _profile.value = readProfile()
    }

    fun setIntervalMode(mode: String) {
        _watchSettings.value = _watchSettings.value.copy(intervalMode = mode)
        prefs.edit().putString(KEY_INTERVAL, mode).apply()
        watch.send(PATH_INTERVAL, mode.toByteArray())
    }

    /** A watch out of reach misses a change, and it has no switch of its own now, so the phone says it again. */
    fun resendInterval() = watch.send(PATH_INTERVAL, _watchSettings.value.intervalMode.toByteArray())

    /** After a restore: the watch gets every setting it keeps. */
    fun resendAll() = _watchSettings.value.let { s ->
        resendInterval()
        setBeatFilter(s.beatFilterTolerancePct, s.beatFilterCapMs)
        setBeatSource(s.beatSource)
        setMorning(s.morningEnabled, s.morningStartHour, s.morningEndHour)
        setSilentNight(s.silentNight)
    }

    /** [lastHeard]: the newest automatic reading or "missed" entry from the watch. */
    fun restartIfSilent(lastHeard: Long?) =
        WatchSchedule.restart(_watchSettings.value.intervalMode, lastHeard, System.currentTimeMillis()).forEach { watch.send(PATH_INTERVAL, it.toByteArray()) }

    fun setBeatFilter(tolerancePct: Int, capMs: Int) {
        _watchSettings.value = _watchSettings.value.copy(beatFilterTolerancePct = tolerancePct, beatFilterCapMs = capMs)
        prefs.edit().putInt(KEY_TOLERANCE, tolerancePct).putInt(KEY_CAP, capMs).apply()
        watch.send(PATH_BEAT_FILTER, "$tolerancePct|$capMs".toByteArray())
    }

    fun setBeatSource(source: String) {
        _watchSettings.value = _watchSettings.value.copy(beatSource = source)
        prefs.edit().putString(KEY_BEAT_SOURCE, source).apply()
        watch.send(PATH_BEAT_SOURCE, source.toByteArray())
    }

    fun setMorning(enabled: Boolean, startHour: Int, endHour: Int) {
        _watchSettings.value = _watchSettings.value.copy(morningEnabled = enabled, morningStartHour = startHour, morningEndHour = endHour)
        prefs.edit().putBoolean(KEY_MORNING_ON, enabled).putInt(KEY_MORNING_START, startHour).putInt(KEY_MORNING_END, endHour).apply()
        watch.send(PATH_MORNING, "${if (enabled) 1 else 0}|$startHour|$endHour".toByteArray())
    }

    fun setSilentNight(on: Boolean) {
        _watchSettings.value = _watchSettings.value.copy(silentNight = on)
        prefs.edit().putBoolean(KEY_SILENT_NIGHT, on).apply()
        watch.send(PATH_SILENT_NIGHT, (if (on) "1" else "0").toByteArray())
    }

    fun setChartsMorningOnly(on: Boolean) {
        _watchSettings.value = _watchSettings.value.copy(chartsMorningOnly = on)
        prefs.edit().putBoolean(KEY_CHARTS_MORNING, on).apply()
    }

    fun setAge(age: Int) {
        _profile.value = _profile.value.copy(age = age)
        prefs.edit().putInt(UserProfile.PREF_AGE, age).apply()
    }

    fun setSex(sex: String) {
        _profile.value = _profile.value.copy(sex = sex)
        prefs.edit().putString(UserProfile.PREF_SEX, sex).apply()
    }

    private fun readWatchSettings() = WatchSettings(
        intervalMode = prefs.getString(KEY_INTERVAL, "1H") ?: "1H",
        beatFilterTolerancePct = prefs.getInt(KEY_TOLERANCE, 25),
        beatFilterCapMs = prefs.getInt(KEY_CAP, 0),
        morningEnabled = prefs.getBoolean(KEY_MORNING_ON, false),
        morningStartHour = prefs.getInt(KEY_MORNING_START, 6),
        morningEndHour = prefs.getInt(KEY_MORNING_END, 9),
        beatSource = prefs.getString(KEY_BEAT_SOURCE, "PULSE") ?: "PULSE",
        silentNight = prefs.getBoolean(KEY_SILENT_NIGHT, true),
        chartsMorningOnly = prefs.getBoolean(KEY_CHARTS_MORNING, true)
    )

    private fun readProfile() = ProfileSettings(
        age = prefs.getInt(UserProfile.PREF_AGE, 0),
        sex = prefs.getString(UserProfile.PREF_SEX, "") ?: ""
    )

    companion object {
        const val PREFS = "pulse_prefs"
        const val KEY_INTERVAL = "auto_interval_mode"
        const val KEY_TOLERANCE = "beat_filter_tolerance_pct"
        const val KEY_CAP = "beat_filter_cap_ms"
        const val KEY_MORNING_ON = "morning_enabled"
        const val KEY_MORNING_START = "morning_start_hour"
        const val KEY_MORNING_END = "morning_end_hour"
        const val KEY_SILENT_NIGHT = "silent_night"
        const val KEY_CHARTS_MORNING = "charts_morning_only"

        const val PATH_INTERVAL = "/set_auto_interval"
        const val PATH_BEAT_FILTER = "/set_beat_filter"
        const val PATH_MORNING = "/set_morning"
        const val PATH_SILENT_NIGHT = "/set_silent_night"
        const val KEY_BEAT_SOURCE = "beat_source"
        const val PATH_BEAT_SOURCE = "/set_beat_source"

        @Volatile private var instance: SettingsRepository? = null

        /** One shared instance for the app, so every screen sees the same settings. */
        fun get(context: Context): SettingsRepository =
            instance ?: synchronized(this) { instance ?: SettingsRepository(context.applicationContext).also { instance = it } }

        /** Fire-and-forget to each connected watch, as before (a watch out of range misses it; see CODE_REVIEW A7). */
        private fun wearableMessenger(context: Context): WatchMessenger {
            val app = context.applicationContext
            return WatchMessenger { path, payload ->
                Wearable.getNodeClient(app).connectedNodes.addOnSuccessListener { nodes ->
                    nodes.forEach { node -> Wearable.getMessageClient(app).sendMessage(node.id, path, payload) }
                }
            }
        }
    }
}
