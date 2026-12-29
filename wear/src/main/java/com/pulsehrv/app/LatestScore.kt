package com.pulsehrv.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester

/** Latest Energy score, kept in prefs for the tile and complications (they run without the app open). */
object LatestScore {
    private const val PREFS = "pulse_prefs"

    data class Score(val energy: Int, val rmssd: Int, val timestamp: Long)
    data class Reading(val timestamp: Long, val rmssd: Int)

    /** How many past readings the watch lists. */
    const val KEPT = 20

    /** How many of them the Last readings screen shows. */
    const val SHOWN = 6

    /** A skipped reading leads the screen only until a reading has been taken after it. */
    fun skipOnTop(list: List<Reading>, skippedAt: Long): Boolean = list.none { it.timestamp > skippedAt }

    fun addReading(list: List<Reading>, r: Reading): List<Reading> =
        (listOf(r) + list.filter { it.timestamp != r.timestamp }).sortedByDescending { it.timestamp }.take(KEPT)

    fun encode(list: List<Reading>): String = list.joinToString(",") { "${it.timestamp}:${it.rmssd}" }

    fun decode(text: String?): List<Reading> = text.orEmpty().split(",").mapNotNull {
        val (ts, ms) = it.split(":").takeIf { p -> p.size == 2 } ?: return@mapNotNull null
        Reading(ts.toLongOrNull() ?: return@mapNotNull null, ms.toIntOrNull() ?: return@mapNotNull null)
    }

    /** Newest first. Before the list existed only the latest was kept, so that one stands in. */
    fun recent(context: Context): List<Reading> =
        decode(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("recent_readings", null))
            .ifEmpty { listOfNotNull(load(context)?.let { Reading(it.timestamp, it.rmssd) }) }

    fun save(context: Context, energy: Int, rmssd: Int, timestamp: Long) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val week = WeekEnergy.add(WeekEnergy.decode(prefs.getString("energy_week", null)), timestamp, energy)
        val recent = addReading(recent(context), Reading(timestamp, rmssd))
        prefs.edit().putString("recent_readings", encode(recent))
            .putInt("latest_energy", energy).putInt("latest_rmssd", rmssd).putLong("latest_ts", timestamp)
            .putString("energy_week", WeekEnergy.encode(week)).apply()
        try {
            TileService.getUpdater(context).requestUpdate(EnergyTileService::class.java)
            for (source in listOf(
                EnergyComplicationService::class.java, HrvComplicationService::class.java, StateComplicationService::class.java
            )) {
                ComplicationDataSourceUpdateRequester.create(context, ComponentName(context, source)).requestUpdateAll()
            }
        } catch (_: Exception) {}
    }

    fun load(context: Context): Score? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ts = p.getLong("latest_ts", 0L)
        return if (ts == 0L) null else Score(p.getInt("latest_energy", 0), p.getInt("latest_rmssd", 0), ts)
    }

    /** Last 7 days of Energy (oldest first, null = no reading that day) for the tile strip. */
    fun week(context: Context, now: Long = System.currentTimeMillis()): List<Int?> =
        WeekEnergy.days(WeekEnergy.decode(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("energy_week", null)), now)

    fun startReadingIntent(context: Context) = Intent(context, WearMainActivity::class.java).apply {
        putExtra(WearMainActivity.EXTRA_START_READING, true)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
