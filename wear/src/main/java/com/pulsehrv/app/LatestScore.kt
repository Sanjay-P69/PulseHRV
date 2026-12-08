package com.pulsehrv.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester

/** Latest Energy score, kept in prefs for the tile and complication (they run without the app open). */
object LatestScore {
    private const val PREFS = "pulse_prefs"

    data class Score(val energy: Int, val rmssd: Int, val timestamp: Long)

    fun save(context: Context, energy: Int, rmssd: Int, timestamp: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("latest_energy", energy).putInt("latest_rmssd", rmssd).putLong("latest_ts", timestamp).apply()
        try {
            TileService.getUpdater(context).requestUpdate(EnergyTileService::class.java)
            ComplicationDataSourceUpdateRequester.create(context, ComponentName(context, EnergyComplicationService::class.java))
                .requestUpdateAll()
        } catch (_: Exception) {}
    }

    fun load(context: Context): Score? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ts = p.getLong("latest_ts", 0L)
        return if (ts == 0L) null else Score(p.getInt("latest_energy", 0), p.getInt("latest_rmssd", 0), ts)
    }

    fun startReadingIntent(context: Context) = Intent(context, WearMainActivity::class.java).apply {
        putExtra(WearMainActivity.EXTRA_START_READING, true)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
