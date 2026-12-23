package com.pulsehrv.app.mobile.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Remembers which below-normal reading's "next step" was already used or scrolled past on Today. */
interface NextStepStore {
    val handledLowId: StateFlow<String?>
    fun handled(readingId: String)
}

class PrefsNextStep(context: Context) : NextStepStore {
    private val prefs = context.applicationContext.getSharedPreferences("today_prefs", Context.MODE_PRIVATE)
    private val id = MutableStateFlow(prefs.getString(KEY, null))
    override val handledLowId: StateFlow<String?> get() = id
    override fun handled(readingId: String) {
        id.value = readingId
        prefs.edit().putString(KEY, readingId).apply()
    }
    private companion object { const val KEY = "handled_low_reading" }
}
