package com.pulsehrv.app

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Blood oxygen (SpO2 %) from Samsung Health, via the phone: Samsung Health writes it to Health Connect,
 * and the PulseHRV phone app reads it when the watch asks. The watch asks on each complication update
 * (every 15 min) and shows the last value received, or "--" once that is too old.
 */
class Spo2ComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType) = build(type, 97f)

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        askPhone(this)
        return build(request.complicationType, load(this)?.takeIf { it.isFresh(System.currentTimeMillis()) }?.percent)
    }

    private fun build(type: ComplicationType, pct: Float?): ComplicationData? {
        val value = pct?.let { "%.0f%%".format(it) }
        val text = complicationText(value ?: "--")
        val desc = complicationText(if (value != null) "Blood oxygen $value" else "No recent blood oxygen reading")
        val icon = complicationIcon(this, R.drawable.ic_cmp_spo2)
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text, desc)
                .setTitle(complicationText("SpO2")).setMonochromaticImage(icon).build()
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(
                value = (pct ?: MIN_PCT).coerceIn(MIN_PCT, 100f), min = MIN_PCT, max = 100f, contentDescription = desc
            ).setText(text).setTitle(complicationText("SpO2")).setMonochromaticImage(icon).build()
            else -> null
        }
    }

    companion object {
        const val REPLY_PATH = "/pulse_command_spo2"
        private const val REQUEST_PATH = "/pulse_spo2_request"
        private const val TAG = "Spo2Complication"
        private const val PREFS = "pulse_prefs"
        private const val MIN_PCT = 80f

        private fun load(context: Context): Spo2Reading? {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return Spo2Reading(p.getFloat("spo2_pct", 0f), p.getLong("spo2_ts", 0L)).takeIf { it.timestamp > 0L }
        }

        /** The phone's answer. "none" keeps the last value, which disappears by itself when it gets too old. */
        fun store(context: Context, payload: String) {
            val reading = Spo2Reading.parse(payload) ?: return
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putFloat("spo2_pct", reading.percent).putLong("spo2_ts", reading.timestamp).apply()
            runCatching {
                ComplicationDataSourceUpdateRequester.create(
                    context, ComponentName(context, Spo2ComplicationService::class.java)
                ).requestUpdateAll()
            }
        }

        /** At most one request per 10 min, so the update caused by the reply doesn't ask again. */
        private suspend fun askPhone(context: Context) = withContext(Dispatchers.IO) {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            if (now - p.getLong("spo2_asked", 0L) in 0 until 10 * 60_000L) return@withContext
            p.edit().putLong("spo2_asked", now).apply()
            try {
                val nodes = Tasks.await(Wearable.getNodeClient(context).connectedNodes, 3, TimeUnit.SECONDS)
                for (n in nodes) Wearable.getMessageClient(context).sendMessage(n.id, REQUEST_PATH, ByteArray(0))
            } catch (e: Exception) {
                Log.w(TAG, "Could not ask the phone for blood oxygen: ${e.message}")
            }
        }
    }
}
