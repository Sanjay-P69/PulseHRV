package com.pulsehrv.app

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable

/**
 * Keeps the last 100 skipped auto readings ("ts|REASON") on the watch and syncs them to the phone
 * through the Data Layer, which delivers them whenever the phone is next reachable.
 */
object SkipLog {
    private const val PREF = "skip_log"
    private const val MAX = 100

    /** Adds one entry to [log] and keeps the newest [MAX]. Pure, for tests. */
    fun append(log: String, ts: Long, reason: String): String =
        (log.split(';').filter { it.isNotBlank() } + "$ts|$reason").takeLast(MAX).joinToString(";")

    fun record(context: Context, reason: String) {
        val prefs = context.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE)
        val log = append(prefs.getString(PREF, "") ?: "", System.currentTimeMillis(), reason)
        prefs.edit().putString(PREF, log).apply()
        Log.i("SkipLog", "Auto reading skipped: $reason")
        try {
            val req = PutDataMapRequest.create("/pulse_skips").apply { dataMap.putString("log", log) }
                .asPutDataRequest().setUrgent()
            Wearable.getDataClient(context).putDataItem(req)
        } catch (e: Exception) {
            Log.e("SkipLog", "Sync failed: ${e.message}")
        }
    }

    /** Stores a finished reading in the Data Layer; it reaches the phone even if the phone is away right now. */
    fun storeSession(context: Context, id: String, json: String) {
        try {
            val req = PutDataMapRequest.create("/pulse_session/$id").apply {
                dataMap.putString("json", json)
                dataMap.putLong("t", System.currentTimeMillis())
            }.asPutDataRequest().setUrgent()
            Wearable.getDataClient(context).putDataItem(req)
        } catch (e: Exception) {
            Log.e("SkipLog", "Store reading failed: ${e.message}")
        }
    }
}
