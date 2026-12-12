package com.pulsehrv.app.mobile

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/**
 * Blood oxygen for the watch face: the watch asks (/pulse_spo2_request) and the phone answers with the
 * newest value Samsung Health wrote to Health Connect ("percent;epochMillis", or "none").
 * The phone runs no background job of its own for this.
 */
object Spo2Bridge {
    private const val TAG = "Spo2Bridge"
    const val REQUEST_PATH = "/pulse_spo2_request"
    private const val REPLY_PATH = "/pulse_command_spo2"

    /** Blocks; call it from the Wear listener's background thread only. */
    fun answer(context: Context, nodeId: String) {
        val latest = runBlocking { withTimeoutOrNull(10_000L) { HealthConnectRepository.latestSpo2(context) } }
        val payload = latest?.let { "${it.percent};${it.time}" } ?: "none"
        try {
            Tasks.await(
                Wearable.getMessageClient(context).sendMessage(nodeId, REPLY_PATH, payload.toByteArray()),
                5, TimeUnit.SECONDS
            )
        } catch (e: Exception) {
            Log.w(TAG, "Blood oxygen reply to the watch failed: ${e.message}")
        }
    }
}
