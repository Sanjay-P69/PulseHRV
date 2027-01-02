package com.pulsehrv.app.mobile.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** When data last reached this phone from each place, for the line at the bottom of Today. */
object Received {
    const val WATCH = "Watch"
    const val STRAP = "Strap"
    const val SAMSUNG = "Samsung Health"
    const val OTHER = "Health Connect"
    const val FITIFY = "Fitify"

    /** Goes up with every note, so an open screen reads again. */
    val changes = MutableStateFlow(0)

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("received", Context.MODE_PRIVATE)

    fun note(c: Context, source: String, at: Long = System.currentTimeMillis()) {
        prefs(c).edit().putLong(source, at).apply()
        changes.value++
    }

    /** For places that are read again and again: only counts when [marker] (the newest record) has moved on. */
    fun noteIfNewer(c: Context, source: String, marker: Long, at: Long = System.currentTimeMillis()) {
        if (marker <= prefs(c).getLong("$source.marker", 0L)) return
        prefs(c).edit().putLong("$source.marker", marker).apply()
        note(c, source, at)
    }

    fun all(c: Context): Map<String, Long> = listOf(WATCH, STRAP, SAMSUNG, OTHER, FITIFY).mapNotNull { s -> prefs(c).getLong(s, 0L).takeIf { it > 0L }?.let { s to it } }.toMap()

    /** "Updated: Watch 7:42 PM · Strap 6:52 PM", newest first, today only; null when nothing came today. */
    fun line(times: Map<String, Long>, now: Long, locale: Locale = Locale.getDefault()): String? {
        val start = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        val format = SimpleDateFormat("h:mm a", locale)
        val today = times.entries.filter { it.value >= start }.sortedByDescending { it.value }
            .map { (if (it.key == SAMSUNG) OTHER else it.key) to it.value }.distinctBy { it.first }
        return if (today.isEmpty()) null else "Updated: " + today.joinToString(" · ") { "${it.first} ${format.format(Date(it.second))}" }
    }
}
