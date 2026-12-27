package com.pulsehrv.app.mobile

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Heart rate, and HRV when asked for, from the watch while a breathing practice runs. No reading starts on either side.
 * The watch stops by itself when it has not been asked again for [WATCH_STOPS_AFTER_MS] (see LiveHeartService in :wear).
 */
object LiveHeart {
    data class Beat(val bpm: Int, val at: Long)

    const val ASK_EVERY_MS = 25_000L
    const val WATCH_STOPS_AFTER_MS = 70_000L
    private const val FRESH_MS = 10_000L

    private val _beat = MutableStateFlow<Beat?>(null)
    val beat: StateFlow<Beat?> = _beat.asStateFlow()

    private val _hrv = MutableStateFlow<Beat?>(null)
    /** RMSSD of the last minute in ms (held in [Beat.bpm]). */
    val hrv: StateFlow<Beat?> = _hrv.asStateFlow()
    fun receivedHrv(text: String, now: Long = System.currentTimeMillis()) { text.toIntOrNull()?.takeIf { it in 1..300 }?.let { _hrv.value = Beat(it, now) } }

    fun received(text: String, now: Long = System.currentTimeMillis()) { text.toIntOrNull()?.takeIf { it in 30..230 }?.let { _beat.value = Beat(it, now) } }

    /** The number to show: the newest one, for ten seconds. */
    fun fresh(b: Beat?, now: Long): Int? = b?.takeIf { now - it.at < FRESH_MS }?.bpm

    fun ask(context: Context, withHrv: Boolean = false) = send(context, "/pulse_command_live_hr_start", if (withHrv) "hrv".toByteArray() else byteArrayOf())
    fun stop(context: Context) { _beat.value = null; _hrv.value = null; send(context, "/pulse_command_live_hr_stop") }

    /** The strap's heart and HRV, for the watch's breathing screen. */
    fun strap(context: Context, bpm: Int, rmssd: Int?) = send(context, "/pulse_strap_live", "$bpm|${rmssd ?: 0}".toByteArray())

    private fun send(context: Context, path: String, data: ByteArray = byteArrayOf()) {
        val app = context.applicationContext
        try {
            Wearable.getNodeClient(app).connectedNodes.addOnSuccessListener { nodes -> nodes.forEach { Wearable.getMessageClient(app).sendMessage(it.id, path, data) } }
        } catch (e: Exception) {
            Log.w("LiveHeart", "Could not reach the watch: ${e.message}")
        }
    }
}
