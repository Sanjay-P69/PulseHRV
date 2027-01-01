package com.pulsehrv.app.mobile

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Light or dark: as the phone is set, or held to one of the two whatever the phone says. */
object ThemeChoice {
    const val PHONE = "PHONE"
    const val LIGHT = "LIGHT"
    const val DARK = "DARK"

    private var chosen by mutableStateOf<String?>(null)
    private fun prefs(c: Context) = c.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE)

    fun read(c: Context): String = chosen ?: (prefs(c).getString("theme", PHONE) ?: PHONE)
    fun save(c: Context, value: String) { prefs(c).edit().putString("theme", value).apply(); chosen = value }
    fun reload(c: Context) { chosen = prefs(c).getString("theme", PHONE) }
    fun dark(choice: String, phoneDark: Boolean) = when (choice) { LIGHT -> false; DARK -> true; else -> phoneDark }
}