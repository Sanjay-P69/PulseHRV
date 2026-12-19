package com.pulsehrv.app

import android.content.Context
import java.time.LocalTime

/**
 * Silent night: from 10 PM to 6 AM automatic readings finish without the double buzz. They never wake the
 * screen or play a sound at any hour. On unless the phone says otherwise ("/set_silent_night", "1" or "0").
 * A reading the user starts by hand always buzzes, because they are waiting for it.
 */
object SilentNight {
    private const val PREFS = "pulse_prefs"
    private const val KEY = "silent_night"

    fun save(context: Context, payload: String) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, payload != "0").apply()

    fun quietNow(context: Context, trigger: String, now: LocalTime = LocalTime.now()): Boolean =
        isQuiet(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true), trigger, now.hour)

    fun isQuiet(on: Boolean, trigger: String, hour: Int): Boolean = on && trigger != "MANUAL_180S" && (hour >= 22 || hour < 6)
}
