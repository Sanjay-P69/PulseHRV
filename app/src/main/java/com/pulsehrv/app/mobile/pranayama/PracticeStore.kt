package com.pulsehrv.app.mobile.pranayama

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Keeps the breathing tab's data ([PracticeData]) in a small preferences file, on the phone only,
 * and in the Drive backup through [exportJson] / [importJson]. One shared state so every screen
 * sees the same log.
 */
class PracticeStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("pranayama_prefs", Context.MODE_PRIVATE)

    val data: StateFlow<PracticeData> get() = shared(prefs)

    fun update(change: (PracticeData) -> PracticeData) {
        val flow = shared(prefs)
        val next = change(flow.value)
        flow.value = next
        prefs.edit().putString(KEY, next.toJson()).apply()
    }

    fun save(r: PracticeRecord) = update { it.withRecord(r) }
    fun completions(practiceId: String): Int = data.value.completions[practiceId] ?: 0
    fun settings(practiceId: String): SavedSettings? = data.value.settings[practiceId]
    fun remember(practiceId: String, s: SavedSettings) = update { it.copy(settings = it.settings + (practiceId to s)) }
    fun forget(practiceId: String) = update { it.copy(settings = it.settings - practiceId) }
    fun started(practiceId: String, at: Long = System.currentTimeMillis()) = update { it.copy(lastStarted = it.lastStarted + (practiceId to at)) }
    fun toggleFavourite(id: String) = update { d -> d.copy(favourites = if (id in d.favourites) d.favourites - id else d.favourites + id) }

    fun exportJson(): String = data.value.toJson()
    fun importJson(json: String, merge: Boolean) = update { it.mergedWith(PracticeData.fromJson(json), merge) }

    companion object {
        private const val KEY = "data_v2"
        @Volatile private var state: MutableStateFlow<PracticeData>? = null
        /** The data already loaded by any screen, for lines that only show the user's own length. */
        fun loaded(): PracticeData? = state?.value

        private fun shared(prefs: android.content.SharedPreferences): MutableStateFlow<PracticeData> =
            state ?: synchronized(this) {
                state ?: MutableStateFlow(PracticeData.fromJson(prefs.getString(KEY, null)).let { migrateOld(prefs, it) }).also { state = it }
            }

        /** The first trial build kept history and counts under old keys; carry them over once. */
        private fun migrateOld(prefs: android.content.SharedPreferences, d: PracticeData): PracticeData {
            if (prefs.contains(KEY) || !prefs.contains("history")) return d
            val arr = runCatching { org.json.JSONArray(prefs.getString("history", "[]")) }.getOrNull() ?: return d
            val old = (0 until arr.length()).mapNotNull { k ->
                runCatching {
                    val o = arr.getJSONObject(k)
                    PracticeRecord(o.getString("practiceId"), o.getInt("cycles"), o.getInt("durationSec"), o.getDouble("base"),
                        o.optString("mudra").ifEmpty { null }, o.getLong("ts"), o.getBoolean("completed"))
                }.getOrNull()
            }
            val counts = prefs.all.filterKeys { it.startsWith("done_") }.mapNotNull { (k, v) -> (v as? Int)?.let { k.removePrefix("done_") to it } }.toMap()
            val merged = d.copy(history = old, completions = counts)
            prefs.edit().putString(KEY, merged.toJson()).apply()
            return merged
        }
    }
}
