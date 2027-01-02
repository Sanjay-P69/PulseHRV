package com.pulsehrv.app.mobile.ui.today

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.insights.HourAverages
import com.pulsehrv.app.mobile.insights.TodayLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val tabular = TextStyle(fontFeatureSettings = "tnum")
private const val FIRST = 5
private fun tableKey(on: List<String>, against: String?) = if (on.isEmpty()) "HRV in ms. Averages are switched off in Settings." else
    "HRV in ms. ${on.joinToString()}: your average around that time.\n▲ higher · ● about the same · ▼ lower than your $against average"

/** Readings newest first: now against the chosen averages for the same time of day. Tap opens a reading. */
@Composable
internal fun ReadingTable(
    readings: List<MeasurementSession>, b: ReadingInsights.Baseline, usual: HourAverages, onOpen: (MeasurementSession) -> Unit,
    afterWorkout: Set<String> = emptySet(), during: Set<String> = emptySet(), picked: Set<String>? = null,
    /** True keeps the key to the columns behind a mark by "Time" instead of under the table. */ keyBehindMark: Boolean = false,
    onPick: (Set<String>) -> Unit = {},
    /** Strap recordings' HRV, also points on the graphs: listed, never opened, counted or deleted. */
    recordings: List<MeasurementSession> = emptyList()
) {
    if (readings.isEmpty() && recordings.isEmpty()) {
        Text("No readings yet.", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(vertical = Space.m))
        return
    }
    var all by rememberSaveable { mutableStateOf(false) }
    // Only the averages chosen in Settings; the arrows compare with the week when it is one of them.
    val chosen = com.pulsehrv.app.mobile.ui.common.shownAverages()
    val on = listOf("3d", "7d", "30d").filter { it in chosen }
    val against = if ("7d" in on) "7d" else on.firstOrNull()
    val key = tableKey(on, when (against) { "3d" -> "3-day"; "30d" -> "30-day"; else -> "7-day" })
    val note = com.pulsehrv.app.mobile.ui.common.rememberReadingNote()
    val rows = (readings + recordings).distinctBy { it.id }.sortedByDescending { it.timestamp }
    val only = recordings.mapTo(HashSet()) { it.id }
    val more = rows.size - FIRST
    val beside = com.pulsehrv.app.mobile.ui.common.rememberWatchBeside()
    val shown = if (all || more <= 0 || picked != null) rows else rows.take(FIRST)
    Column {
        Cells(Modifier.padding(bottom = 6.dp), leading = if (picked == null) null else ({ Spacer(Modifier.width(48.dp)) }),
            first = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Head("Time", TextAlign.Start)
                    if (keyBehindMark) Mark("How to read the table") { MarkLine(key) }
                }
            }, now = { Head("Now") }, averages = on.map { name -> @Composable { Head(name) } })
        shown.forEach { s ->
            HorizontalDivider(color = HealthColors.divider)
            val poor = s.isLowQuality
            val st = ReadingInsights.state(s, b)
            val recording = s.id in only
            val plain = poor || recording || s.id in during
            val a = usual.at(s.timestamp)
            val value = s.rmssdStandard.roundToInt()
            fun of(name: String) = when (name) { "3d" -> a.d3; "7d" -> a.d7; else -> a.d30 }
            val base = against?.let(::of)
            val days = when (against) { "3d" -> "3 day"; "30d" -> "30 day"; else -> "7 day" }
            val (mark, markColor, said) = when {
                plain || base == null -> Triple("", HealthColors.subtitleColor, "")
                value - base > TodayLayout.SAME_MS -> Triple("▲", HealthColors.teal, "higher than the $days figure")
                base - value > TodayLayout.SAME_MS -> Triple("▼", HealthColors.moderate, "lower than the $days figure")
                else -> Triple("●", HealthColors.subtitleColor, "about the same as the $days figure")
            }
            val word = when { recording -> "Breathing or exercise recording"; poor -> "Not clear"; s.id in during -> "During breathing"; else -> st.title }
            val extra = if (poor) null else note(s)?.short ?: "After workout".takeIf { s.id in afterWorkout }
            val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(s.timestamp))
            val watch = beside[s.id]
            val device = com.pulsehrv.app.mobile.ui.common.sourceWord(s)
            Cells(
                Modifier.clickable(enabled = !recording) { if (picked == null) onOpen(s) else onPick(if (s.id in picked) picked - s.id else picked + s.id) }.heightIn(min = 56.dp).padding(vertical = 6.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "$time, $device, $word, ${if (poor) "no value" else "$value milliseconds"} $said. ${watch?.let { "Watch at the same time ${it.rmssdStandard.roundToInt()}. " }.orEmpty()}${on.joinToString { "${it.dropLast(1)} days ${of(it) ?: "none"}" }}" },
                leading = if (picked == null) null else ({ if (recording) Spacer(Modifier.width(48.dp)) else Checkbox(checked = s.id in picked, onCheckedChange = null, modifier = Modifier.width(48.dp)) }),
                first = {
                    Column {
                        Text(time, color = HealthColors.titleColor, fontSize = TypeScale.body, style = tabular, maxLines = 1)
                        com.pulsehrv.app.mobile.ui.common.SourceStamp(s)
                        Text(listOfNotNull(word, extra).joinToString(" · "), color = if (plain) HealthColors.subtitleColor else stateColor(st), fontSize = TypeScale.caption, lineHeight = 17.sp)
                    }
                },
                now = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        Text(mark, color = markColor, fontSize = 12.sp, modifier = Modifier.padding(end = 4.dp))
                        Text(if (poor) "–" else "$value", color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold, style = tabular, maxLines = 1)
                    }
                },
                // A recording is not a resting reading, so it is not set against the averages.
                averages = on.map { name -> @Composable { Figure(if (recording) null else of(name)) } }
            )
            // The watch at the same moment: shown, with no averages of its own.
            if (watch != null) Cells(Modifier.clearAndSetSemantics {}.padding(bottom = 6.dp).clickable { if (picked == null) onOpen(s) }, leading = if (picked == null) null else ({ Spacer(Modifier.width(48.dp)) }),
                first = { com.pulsehrv.app.mobile.ui.common.WatchBeside("Watch") },
                now = { Text("${watch.rmssdStandard.roundToInt()}", color = HealthColors.subtitleColor, fontSize = TypeScale.title, style = tabular, maxLines = 1) },
                averages = on.map { @Composable {} })
        }
        HorizontalDivider(color = HealthColors.divider)
        if (more > 0 && picked == null) TextButton(onClick = { all = !all }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(if (all) "Show less" else "Show $more more", color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
        }
        if (!keyBehindMark) Text(key,
            color = HealthColors.subtitleColor, fontSize = TypeScale.caption, lineHeight = 18.sp, modifier = Modifier.padding(top = Space.s))
    }
}

@Composable
private fun Cells(modifier: Modifier, leading: (@Composable () -> Unit)?, first: @Composable () -> Unit, now: @Composable () -> Unit, averages: List<@Composable () -> Unit>) =
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        leading?.invoke()
        Box(Modifier.weight(2.2f)) { first() }
        Box(Modifier.weight(1.3f), contentAlignment = Alignment.CenterEnd) { now() }
        averages.forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { it() } }
    }

@Composable
private fun Head(text: String, align: TextAlign = TextAlign.End) =
    Text(text, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, lineHeight = 16.sp, textAlign = align, modifier = Modifier.fillMaxWidth())

@Composable
private fun Figure(v: Int?) = Text(v?.toString() ?: "–", color = HealthColors.subtitleColor, fontSize = TypeScale.body, style = tabular, maxLines = 1)
