package com.pulsehrv.app.mobile

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Auto readings the watch skipped, with the reason (charging, not on wrist, low battery…),
 * so a gap in the readings is never a mystery. The watch sends its log as "ts|REASON;ts|REASON".
 */
object SkippedReadings {
    data class Skip(val timestamp: Long, val reason: String)

    private const val PREF = "skipped_auto_readings"
    private val _all = MutableStateFlow<List<Skip>>(emptyList())
    val all: StateFlow<List<Skip>> = _all

    fun parse(log: String): List<Skip> = log.split(';').mapNotNull { e ->
        val p = e.split('|')
        val ts = p.getOrNull(0)?.trim()?.toLongOrNull() ?: return@mapNotNull null
        Skip(ts, p.getOrNull(1)?.trim().orEmpty().ifEmpty { "UNKNOWN" })
    }.sortedBy { it.timestamp }

    fun describe(reason: String): String = when (reason) {
        "CHARGING" -> "watch charging"
        "OFF_BODY" -> "watch not on wrist (off-body sensor)"
        "LOW_BATTERY" -> "watch battery low"
        "BUSY" -> "another reading or exercise was running"
        "START_BLOCKED" -> "watch system did not allow the reading to start"
        else -> reason.lowercase()
    }

    fun load(context: Context) {
        _all.value = parse(context.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE).getString(PREF, "") ?: "")
    }

    fun save(context: Context, log: String) {
        context.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE).edit().putString(PREF, log).apply()
        _all.value = parse(log)
    }

    fun inRange(list: List<Skip>, from: Long, to: Long) = list.filter { it.timestamp in from until to }
}

/** "03:00 skipped: watch charging" lines for the selected day; nothing when no reading was skipped. */
@Composable
fun SkippedReadingsCard(skips: List<SkippedReadings.Skip>) {
    if (skips.isEmpty()) return
    val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Skipped auto readings", color = HealthColors.titleColor, fontWeight = FontWeight.Bold, fontSize = TypeScale.body)
        skips.forEach {
            Text("${fmt.format(Date(it.timestamp))} skipped: ${SkippedReadings.describe(it.reason)}",
                color = HealthColors.bodyColor, fontSize = TypeScale.caption)
        }
    }
}
