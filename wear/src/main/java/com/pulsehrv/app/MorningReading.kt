package com.pulsehrv.app

import android.content.Context
import java.time.LocalDate
import java.time.LocalTime

/**
 * Optional daily 3-minute reading on waking. Runs once a day inside a time window
 * (default 06:00–09:00): on the first wrist-on in the window, or at the first
 * scheduled auto reading in the window if the watch was already on the wrist.
 * Settings arrive from the phone on /set_morning as "enabled|startHour|endHour".
 */
object MorningReading {
    const val TRIGGER = "MORNING"
    const val DURATION_SEC = 180 // as long as every other reading, so SDNN can be compared (was 120 until 19 Dec 2026)
    private const val PREFS = "pulse_prefs"
    private const val KEY_ENABLED = "morning_enabled"
    private const val KEY_START = "morning_start_hour"
    private const val KEY_END = "morning_end_hour"
    private const val KEY_LAST = "morning_last_date"

    fun save(context: Context, payload: String) {
        val p = payload.split("|")
        val enabled = p.getOrNull(0) == "1"
        val start = p.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 23) ?: 6
        val end = p.getOrNull(2)?.toIntOrNull()?.coerceIn(1, 24) ?: 9
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, enabled).putInt(KEY_START, start).putInt(KEY_END, end).apply()
    }

    fun isOn(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    /** True when the morning reading is on, we are inside the window and today's has not run yet. */
    fun isDue(context: Context, now: LocalTime = LocalTime.now(), today: LocalDate = LocalDate.now()): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ENABLED, false)) return false
        if (prefs.getString(KEY_LAST, "") == today.toString()) return false
        return inWindow(now.hour, prefs.getInt(KEY_START, 6), prefs.getInt(KEY_END, 9))
    }

    fun markDone(context: Context, today: LocalDate = LocalDate.now()) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LAST, today.toString()).apply()
    }

    fun inWindow(hour: Int, start: Int, end: Int): Boolean = hour >= start && hour < end
}
