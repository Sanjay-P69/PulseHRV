package com.pulsehrv.app.mobile.pranayama

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** One finished (or stopped) breathing session. */
data class PracticeRecord(
    val practiceId: String,
    val completedCycles: Int,
    val durationSec: Int,
    val baseInhaleSec: Double,
    val mudraUsed: String?,
    val timestamp: Long,
    val completed: Boolean
)

/**
 * Keeps practice history and the per-practice "uninterrupted completions" count in a small
 * preferences file (JSON), like the app's other settings. Readings stay in Room untouched, so no
 * database migration is needed. Kept on the phone only.
 */
class PracticeStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("pranayama_prefs", Context.MODE_PRIVATE)

    fun completions(practiceId: String): Int = prefs.getInt("done_$practiceId", 0)

    fun autoIncrease(): Boolean = prefs.getBoolean("auto_increase", false)
    fun setAutoIncrease(on: Boolean) = prefs.edit().putBoolean("auto_increase", on).apply()

    fun save(r: PracticeRecord) {
        val arr = JSONArray(prefs.getString("history", "[]"))
        arr.put(JSONObject().apply {
            put("practiceId", r.practiceId); put("cycles", r.completedCycles); put("durationSec", r.durationSec)
            put("base", r.baseInhaleSec); put("mudra", r.mudraUsed ?: ""); put("ts", r.timestamp); put("completed", r.completed)
        })
        // Keep the newest 500 sessions; that is over a year of daily practice.
        val trimmed = if (arr.length() > 500) JSONArray((arr.length() - 500 until arr.length()).map { arr.get(it) }) else arr
        val e = prefs.edit().putString("history", trimmed.toString())
        if (r.completed) e.putInt("done_${r.practiceId}", completions(r.practiceId) + 1)
        e.apply()
    }

    fun history(): List<PracticeRecord> {
        val arr = JSONArray(prefs.getString("history", "[]"))
        return (0 until arr.length()).map { k ->
            val o = arr.getJSONObject(k)
            PracticeRecord(o.getString("practiceId"), o.getInt("cycles"), o.getInt("durationSec"), o.getDouble("base"),
                o.getString("mudra").ifEmpty { null }, o.getLong("ts"), o.getBoolean("completed"))
        }
    }
}
