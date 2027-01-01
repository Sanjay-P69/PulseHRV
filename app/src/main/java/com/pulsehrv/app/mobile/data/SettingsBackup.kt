package com.pulsehrv.app.mobile.data

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject

/** The user's choices, to and from JSON, for the backup. Each value keeps its type's name, because the store is strict about types. */
object SettingsBackup {
    /** Not here: what describes this install only ("received", "reading_notice") and the Drive sign-in ("pulse_drive_prefs"). */
    val FILES = listOf("pulse_prefs", "pranayama_prefs", "practice_pages", "today_prefs", "graph_lines", "bottom_bar", "today_layout")

    /** What is going on in this install right now, and the breathing log, which the backup holds and merges on its own. */
    private val LEFT_OUT = setOf(
        "strap_night_until", "strap_memory_since", "strap_memory_night", "strap_exercise_finished", "auto_sync_enabled",
        "data_v2", "history"
    )

    fun export(context: Context): String {
        val all = JsonObject()
        for (name in FILES) {
            val values = JsonObject()
            for ((key, value) in prefs(context, name).all) if (key !in LEFT_OUT) entry(value)?.let { values.add(key, it) }
            if (values.size() > 0) all.add(name, values)
        }
        return all.toString()
    }

    /** With [merge], a choice already made on this phone stays. A value that can't be read is left out; the rest still comes back. */
    fun import(context: Context, json: String, merge: Boolean = false) {
        val all = runCatching { Gson().fromJson(json, JsonObject::class.java) }.getOrNull() ?: return
        for (name in FILES) {
            val values = all.get(name)?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val store = prefs(context, name)
            val edit = store.edit()
            for ((key, saved) in values.entrySet()) {
                if (key in LEFT_OUT || merge && store.contains(key)) continue
                runCatching { edit.put(key, saved.asJsonObject) }
            }
            edit.apply()
        }
    }

    private fun prefs(context: Context, name: String) = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)

    private fun entry(value: Any?): JsonObject? {
        val type = when (value) {
            is Boolean -> "Boolean"; is Int -> "Int"; is Long -> "Long"; is Float -> "Float"; is String -> "String"; is Set<*> -> "Set"
            else -> return null
        }
        return JsonObject().apply {
            addProperty("type", type)
            if (value is Set<*>) add("value", JsonArray().apply { value.forEach { add(it.toString()) } }) else addProperty("value", value.toString())
        }
    }

    private fun SharedPreferences.Editor.put(key: String, saved: JsonObject) {
        val value = saved.get("value")
        when (saved.get("type").asString) {
            "Boolean" -> putBoolean(key, value.asString.toBooleanStrict())
            "Int" -> putInt(key, value.asString.toInt())
            "Long" -> putLong(key, value.asString.toLong())
            "Float" -> putFloat(key, value.asString.toFloat())
            "String" -> putString(key, value.asString)
            "Set" -> putStringSet(key, value.asJsonArray.map { it.asString }.toSet())
        }
    }
}
