package com.pulsehrv.app

import android.app.PendingIntent
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService

/** Complication: latest Energy score (short text or ring); tap starts a reading. */
class EnergyComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? = build(type, 72)

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? =
        build(request.complicationType, LatestScore.load(this)?.energy)

    private fun build(type: ComplicationType, energy: Int?): ComplicationData? {
        val text = PlainComplicationText.Builder(energy?.toString() ?: "--").build()
        val desc = PlainComplicationText.Builder(if (energy != null) "Energy $energy. Tap to measure" else "No reading. Tap to measure").build()
        val tap = PendingIntent.getActivity(
            this, 0, LatestScore.startReadingIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text, desc)
                .setTitle(PlainComplicationText.Builder("Energy").build())
                .setTapAction(tap).build()
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(
                value = (energy ?: 0).toFloat(), min = 0f, max = 100f, contentDescription = desc
            ).setText(text).setTapAction(tap).build()
            else -> null
        }
    }
}
