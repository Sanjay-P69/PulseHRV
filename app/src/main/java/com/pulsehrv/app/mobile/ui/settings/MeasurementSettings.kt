package com.pulsehrv.app.mobile.ui.settings

import androidx.compose.foundation.layout.heightIn
import com.pulsehrv.app.mobile.TypeScale

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors

// Settings → Measurement section: how often the watch reads, the beat filter, the morning reading,
// and which device starts automatic readings. These cards only draw; SettingsViewModel saves and sends to the watch.

@Composable
internal fun AutoReadingIntervalCard(intervalMode: String, onSelect: (String) -> Unit) {
    val intervals = listOf(
        "30M" to "30 min",
        "1H" to "1 hour",
        "2H" to "2 hours",
        "NIGHT" to "Night only"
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
            // Equal-width cells so no label is clipped: three intervals in a row, night-only below.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (rowItems in listOf(intervals.take(3), intervals.drop(3))) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowItems.forEach { (key, label) ->
                            val selected = intervalMode == key
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) HealthColors.selected else HealthColors.innerSurface)
                                    .border(1.dp, if (selected) HealthColors.teal else HealthColors.cardBorder, RoundedCornerShape(10.dp))
                                    .clickable { onSelect(key) }
                                    .padding(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = label,
                                    fontSize = TypeScale.caption,
                                    maxLines = 1,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else HealthColors.subtitleColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// HOW BEATS ARE FOUND: our own beat finder (default) or Samsung's beats, sent to the watch
@Composable
internal fun BeatSourceCard(source: String, onPick: (String) -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("How beats are found", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = HealthColors.titleColor)
            val options = listOf("PULSE" to "Our beat finder (default)", "SAMSUNG" to "Samsung's beats")
            BeatFilterChipRow(options.indices.map { it to options[it].second }, options.indexOfFirst { it.first == source }.coerceAtLeast(0)) { onPick(options[it].first) }
            Text("Our beat finder reads the raw pulse signal and matched Welltory closely in tests. " +
                "If its signal is poor on a reading, Samsung's beats are used for that reading. Applies to new readings.",
                color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
        }
    }
}

// BEAT FILTER (advanced): artifact tolerance and successive-difference cap, sent to the watch
@Composable
internal fun BeatFilterCard(tolerance: Int, cap: Int, onChange: (tolerancePct: Int, capMs: Int) -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Beat filter (advanced)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = HealthColors.titleColor)
            Text("Filter tolerance", color = HealthColors.bodyColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
            BeatFilterChipRow(listOf(20 to "20%", 25 to "25% (default)", 30 to "30%"), tolerance) { onChange(it, cap) }
            Text("Higher keeps more natural beat-to-beat swings; lower removes more noise.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            Text("Beat-difference cap", color = HealthColors.bodyColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
            BeatFilterChipRow(listOf(150 to "150 ms", 250 to "250 ms", 0 to "Off (default)"), cap) { onChange(tolerance, it) }
            Text("A cap limits how much one big beat jump can raise RMSSD; Off counts every jump that passed the filter.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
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
                    .background(if (sel) HealthColors.selected else HealthColors.innerSurface)
                    .border(1.dp, if (sel) HealthColors.teal else HealthColors.cardBorder, RoundedCornerShape(10.dp))
                    .clickable { onPick(v) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(label, fontSize = TypeScale.caption, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                    color = if (sel) Color.White else HealthColors.subtitleColor)
            }
        }
    }
}

// MORNING READING: optional 2-minute reading on waking, inside a time window
@Composable
internal fun MorningReadingCard(
    enabled: Boolean,
    start: Int,
    end: Int,
    onEnabledChange: (Boolean) -> Unit,
    onStartEarlier: () -> Unit,
    onStartLater: () -> Unit,
    onEndEarlier: () -> Unit,
    onEndLater: () -> Unit
) {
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
                        color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                }
                Switch(checked = enabled, onCheckedChange = onEnabledChange)
            }
            if (enabled) {
                Text("Window", color = HealthColors.bodyColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                HourStepper("From", start, onStartEarlier, onStartLater)
                HourStepper("To", end, onEndEarlier, onEndLater)
            }
        }
    }
}

@Composable
private fun HourStepper(label: String, value: Int, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.widthIn(min = 48.dp))
        TextButton(onClick = onMinus) { Text("−", fontSize = TypeScale.title) }
        Text("%02d:00".format(value), color = HealthColors.bodyColor, fontWeight = FontWeight.SemiBold)
        TextButton(onClick = onPlus) { Text("+", fontSize = TypeScale.title) }
    }
}

// HOURLY TRIGGER SOURCE (Mobile Slave-Watch vs Watch Standalone)
@Composable
internal fun AutoReadingTriggerCard(triggerSource: String, onSelect: (String) -> Unit) {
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
                            .background(if (selected) HealthColors.selected else HealthColors.innerSurface)
                            .border(1.dp, if (selected) HealthColors.teal else HealthColors.cardBorder, RoundedCornerShape(10.dp))
                            .clickable { onSelect(key) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = TypeScale.caption,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else HealthColors.subtitleColor
                        )
                    }
                }
            }
        }
    }
}
