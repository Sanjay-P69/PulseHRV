package com.pulsehrv.app.mobile.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors

// Settings → Measurement section: how often the watch reads, the beat filter, the morning reading,
// and which device starts automatic readings.

@Composable
internal fun AutoReadingIntervalCard() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("pulse_prefs", android.content.Context.MODE_PRIVATE) }
    var intervalMode by remember { mutableStateOf(prefs.getString("auto_interval_mode", "1H") ?: "1H") }
    val intervals = listOf(
        "30M" to "30 Min (Heavy)",
        "1H" to "1 Hour (Rec.)",
        "2H" to "2 Hours (Saver)",
        "NIGHT" to "Night Only"
    )
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Auto-Reading Interval",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = HealthColors.titleColor
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = when (intervalMode) {
                    "30M" -> "Every 30 min • Heavy on Watch battery"
                    "2H" -> "Every 2 hours • Extended Watch battery"
                    "NIGHT" -> "11:00 PM – 6:00 AM only • Max battery"
                    else -> "Top of every hour • Balanced battery"
                },
                style = MaterialTheme.typography.bodySmall,
                color = HealthColors.subtitleColor,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                intervals.forEach { (key, label) ->
                    val selected = intervalMode == key
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Color(0xFF1F6F5B) else HealthColors.innerSurface)
                            .border(1.dp, if (selected) HealthColors.teal else HealthColors.cardBorder, RoundedCornerShape(10.dp))
                            .clickable {
                                intervalMode = key
                                prefs.edit().putString("auto_interval_mode", key).apply()
                                com.google.android.gms.wearable.Wearable.getNodeClient(context).connectedNodes
                                    .addOnSuccessListener { nodes ->
                                        nodes.forEach { node ->
                                            com.google.android.gms.wearable.Wearable.getMessageClient(context)
                                                .sendMessage(node.id, "/set_auto_interval", key.toByteArray())
                                        }
                                    }
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else HealthColors.subtitleColor
                        )
                    }
                }
            }
        }
    }
}

// BEAT FILTER (advanced): artifact tolerance and successive-difference cap, sent to the watch
@Composable
internal fun BeatFilterCard() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("pulse_prefs", android.content.Context.MODE_PRIVATE) }
    var tolerance by remember { mutableStateOf(prefs.getInt("beat_filter_tolerance_pct", 25)) }
    var cap by remember { mutableStateOf(prefs.getInt("beat_filter_cap_ms", 0)) }
    fun push(t: Int, c: Int) {
        tolerance = t; cap = c
        prefs.edit().putInt("beat_filter_tolerance_pct", t).putInt("beat_filter_cap_ms", c).apply()
        com.google.android.gms.wearable.Wearable.getNodeClient(context).connectedNodes
            .addOnSuccessListener { nodes ->
                nodes.forEach { node ->
                    com.google.android.gms.wearable.Wearable.getMessageClient(context)
                        .sendMessage(node.id, "/set_beat_filter", "$t|$c".toByteArray())
                }
            }
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Beat filter (advanced)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = HealthColors.titleColor)
            Text("Filter tolerance", color = HealthColors.bodyColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            BeatFilterChipRow(listOf(20 to "20%", 25 to "25% (default)", 30 to "30%"), tolerance) { push(it, cap) }
            Text("Higher keeps more natural beat-to-beat swings; lower removes more noise.", color = HealthColors.subtitleColor, fontSize = 12.sp)
            Text("Beat-difference cap", color = HealthColors.bodyColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            BeatFilterChipRow(listOf(150 to "150 ms", 250 to "250 ms", 0 to "Off (default)"), cap) { push(tolerance, it) }
            Text("A cap limits how much one big beat jump can raise RMSSD; Off counts every jump that passed the filter.", color = HealthColors.subtitleColor, fontSize = 12.sp)
        }
    }
}

@Composable
private fun BeatFilterChipRow(options: List<Pair<Int, String>>, selected: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (v, label) ->
            val sel = v == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (sel) Color(0xFF1F6F5B) else HealthColors.innerSurface)
                    .border(1.dp, if (sel) HealthColors.teal else HealthColors.cardBorder, RoundedCornerShape(10.dp))
                    .clickable { onPick(v) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(label, fontSize = 12.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                    color = if (sel) Color.White else HealthColors.subtitleColor)
            }
        }
    }
}

// MORNING READING: optional 2-minute reading on waking, inside a time window
@Composable
internal fun MorningReadingCard() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("pulse_prefs", android.content.Context.MODE_PRIVATE) }
    var enabled by remember { mutableStateOf(prefs.getBoolean("morning_enabled", false)) }
    var start by remember { mutableStateOf(prefs.getInt("morning_start_hour", 6)) }
    var end by remember { mutableStateOf(prefs.getInt("morning_end_hour", 9)) }
    fun push(e: Boolean, s: Int, en: Int) {
        enabled = e; start = s; end = en
        prefs.edit().putBoolean("morning_enabled", e).putInt("morning_start_hour", s).putInt("morning_end_hour", en).apply()
        com.google.android.gms.wearable.Wearable.getNodeClient(context).connectedNodes
            .addOnSuccessListener { nodes ->
                nodes.forEach { node ->
                    com.google.android.gms.wearable.Wearable.getMessageClient(context)
                        .sendMessage(node.id, "/set_morning", "${if (e) 1 else 0}|$s|$en".toByteArray())
                }
            }
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Morning reading", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = HealthColors.titleColor)
                    Text("A 2-minute reading the first time you put the watch on after waking. Once you have 3 or more, your baseline uses morning readings.",
                        color = HealthColors.subtitleColor, fontSize = 12.sp)
                }
                Switch(checked = enabled, onCheckedChange = { push(it, start, end) })
            }
            if (enabled) {
                Text("Window", color = HealthColors.bodyColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                HourStepper("From", start, { if (start > 0) push(enabled, start - 1, end) }, { if (start + 1 < end) push(enabled, start + 1, end) })
                HourStepper("To", end, { if (end - 1 > start) push(enabled, start, end - 1) }, { if (end < 24) push(enabled, start, end + 1) })
            }
        }
    }
}

@Composable
private fun HourStepper(label: String, value: Int, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = HealthColors.subtitleColor, fontSize = 13.sp, modifier = Modifier.width(48.dp))
        TextButton(onClick = onMinus) { Text("−", fontSize = 18.sp) }
        Text("%02d:00".format(value), color = HealthColors.bodyColor, fontWeight = FontWeight.SemiBold)
        TextButton(onClick = onPlus) { Text("+", fontSize = 18.sp) }
    }
}

// HOURLY TRIGGER SOURCE (Mobile Slave-Watch vs Watch Standalone)
@Composable
internal fun AutoReadingTriggerCard() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("pulse_prefs", android.content.Context.MODE_PRIVATE) }
    var triggerSource by remember { mutableStateOf(prefs.getString("hourly_trigger_source", "MOBILE") ?: "MOBILE") }
    val sendSourceToWatch = { src: String ->
        triggerSource = src
        prefs.edit().putString("hourly_trigger_source", src).apply()
        com.google.android.gms.wearable.Wearable.getNodeClient(context).connectedNodes
            .addOnSuccessListener { nodes ->
                nodes.forEach { node ->
                    com.google.android.gms.wearable.Wearable.getMessageClient(context)
                        .sendMessage(node.id, "/set_hourly_trigger_source", src.toByteArray())
                }
            }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Auto-Reading Trigger",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = HealthColors.titleColor
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (triggerSource == "MOBILE") "Mobile governs Watch (max Watch battery)" else "Watch triggers standalone (works offline)",
                style = MaterialTheme.typography.bodySmall,
                color = HealthColors.subtitleColor,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("MOBILE" to "Mobile (Max Battery)", "WATCH" to "Watch (Standalone)").forEach { (key, label) ->
                    val selected = triggerSource == key
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Color(0xFF1F6F5B) else HealthColors.innerSurface)
                            .border(1.dp, if (selected) HealthColors.teal else HealthColors.cardBorder, RoundedCornerShape(10.dp))
                            .clickable { sendSourceToWatch(key) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else HealthColors.subtitleColor
                        )
                    }
                }
            }
        }
    }
}
