package com.pulsehrv.app.mobile.ui.common

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** What the bottom bar does while a page is being read further down. */
internal object BarChoice {
    const val SHRINK = "shrink"
    const val HIDE = "hide"
    const val STAY = "stay"
    private const val PREFS = "bottom_bar"
    private var chosen by mutableStateOf<String?>(null)

    fun read(context: Context): String =
        chosen ?: context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("mode", SHRINK)!!

    fun reload(context: Context) { chosen = null; chosen = read(context) }

    fun save(context: Context, mode: String) {
        chosen = mode
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("mode", mode).apply()
    }
}
