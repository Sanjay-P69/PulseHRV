package com.pulsehrv.app

import android.app.PendingIntent
import android.content.Context
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService

internal fun complicationText(text: String) = PlainComplicationText.Builder(text).build()

internal fun complicationIcon(context: Context, iconRes: Int) =
    MonochromaticImage.Builder(Icon.createWithResource(context, iconRes)).build()

/** Tap on any PulseHRV complication: open the app and start a reading. */
internal fun Context.measureTap(): PendingIntent = PendingIntent.getActivity(
    this, 0, LatestScore.startReadingIntent(this),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
)

/** The state's shape (circle, diamond, triangle), so it reads without colour. */
internal fun toneIcon(tone: WatchState.Tone) = when (tone) {
    WatchState.Tone.GOOD -> R.drawable.ic_cmp_state_good
    WatchState.Tone.MID -> R.drawable.ic_cmp_state_mid
    WatchState.Tone.LOW -> R.drawable.ic_cmp_state_low
}

/** Latest HRV (RMSSD) in ms. Plain number with its unit: the technical value gets no state colour. */
class HrvComplicationService : SuspendingComplicationDataSourceService() {
    override fun getPreviewData(type: ComplicationType) = build(type, 47)

    override suspend fun onComplicationRequest(request: ComplicationRequest) =
        build(request.complicationType, LatestScore.load(this)?.rmssd)

    private fun build(type: ComplicationType, rmssd: Int?): ComplicationData? {
        if (type != ComplicationType.SHORT_TEXT) return null
        val desc = if (rmssd != null) "HRV, RMSSD $rmssd milliseconds. Tap to measure" else "No HRV reading. Tap to measure"
        return ShortTextComplicationData.Builder(complicationText(rmssd?.toString() ?: "--"), complicationText(desc))
            .setTitle(complicationText("RMSSD ms")).setTapAction(measureTap()).build()
    }
}

/**
 * The state word ("Balanced") with its shape. As a ranged value it is the step on the four-step scale
 * (1 Strained … 4 Calm, 0 = no reading). The Ultra watch face colours the word from that step.
 */
class StateComplicationService : SuspendingComplicationDataSourceService() {
    override fun getPreviewData(type: ComplicationType) = build(type, 72)

    override suspend fun onComplicationRequest(request: ComplicationRequest) =
        build(request.complicationType, LatestScore.load(this)?.energy)

    private fun build(type: ComplicationType, energy: Int?): ComplicationData? {
        val state = energy?.let { WatchState.of(it) }
        val text = complicationText(state?.title ?: "--")
        val desc = complicationText(if (state != null) "State: ${state.title}. Tap to measure" else "No reading. Tap to measure")
        val icon = state?.let { complicationIcon(this, toneIcon(it.tone)) }
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text, desc)
                .setMonochromaticImage(icon).setTapAction(measureTap()).build()
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(
                value = (energy?.let { WatchState.step(it) } ?: 0).toFloat(), min = 0f,
                max = WatchState.STEPS.toFloat(), contentDescription = desc
            ).setText(text).setMonochromaticImage(icon).setTapAction(measureTap()).build()
            else -> null
        }
    }
}
