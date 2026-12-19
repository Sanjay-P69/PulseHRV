package com.pulsehrv.app.mobile

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Heart rate from the watch while a breathing practice runs. Only the number is sent: no reading starts, nothing is saved.
 * The watch stops by itself when it has not been asked again for [WATCH_STOPS_AFTER_MS] (see LiveHeartService in :wear).
 */
object LiveHeart {
    data class Beat(val bpm: Int, val at: Long)

    const val ASK_EVERY_MS = 25_000L
    const val WATCH_STOPS_AFTER_MS = 70_000L
    private const val FRESH_MS = 10_000L

    private val _beat = MutableStateFlow<Beat?>(null)
    val beat: StateFlow<Beat?> = _beat.asStateFlow()

    fun received(text: String, now: Long = System.currentTimeMillis()) { text.toIntOrNull()?.takeIf { it in 30..230 }?.let { _beat.value = Beat(it, now) } }

    /** The number to show: the newest one, for ten seconds. */
    fun fresh(b: Beat?, now: Long): Int? = b?.takeIf { now - it.at < FRESH_MS }?.bpm

    fun ask(context: Context) = send(context, "/pulse_command_live_hr_start")
    fun stop(context: Context) { _beat.value = null; send(context, "/pulse_command_live_hr_stop") }

    private fun send(context: Context, path: String) {
        val app = context.applicationContext
        try {
            Wearable.getNodeClient(app).connectedNodes.addOnSuccessListener { nodes -> nodes.forEach { Wearable.getMessageClient(app).sendMessage(it.id, path, byteArrayOf()) } }
        } catch (e: Exception) {
            Log.w("LiveHeart", "Could not reach the watch: ${e.message}")
        }
    }
}
