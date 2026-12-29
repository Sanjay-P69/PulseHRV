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
private const val TABLE_KEY = "HRV in ms. 3d, 7d, 30d: your average around that time.\n▲ higher · ● about the same · ▼ lower than your 7-day average"

/** Readings newest first: now against the 3, 7 and 30-day figures for the same time of day. Tap opens a reading. */
@Composable
internal fun ReadingTable(
    readings: List<MeasurementSession>, b: ReadingInsights.Baseline, usual: HourAverages, onOpen: (MeasurementSession) -> Unit,
    afterWorkout: Set<String> = emptySet(), during: Set<String> = emptySet(), picked: Set<String>? = null,
    /** True keeps the key to the columns behind a mark by "Time" instead of under the table. */ keyBehindMark: Boolean = false,
    onPick: (Set<String>) -> Unit = {}
) {
    if (readings.isEmpty()) {
        Text("No readings yet.", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(vertical = Space.m))
        return
    }
    var all by rememberSaveable { mutableStateOf(false) }
    val note = com.pulsehrv.app.mobile.ui.common.rememberReadingNote()
    val more = readings.size - FIRST
    val beside = com.pulsehrv.app.mobile.ui.common.rememberWatchBeside()
    val shown = if (all || more <= 0 || picked != null) readings else readings.take(FIRST)
    Column {
        Cells(Modifier.padding(bottom = 6.dp), leading = if (picked == null) null else ({ Spacer(Modifier.width(48.dp)) }),
            first = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Head("Time", TextAlign.Start)
                    if (keyBehindMark) Mark("How to read the table") { MarkLine(TABLE_KEY) }
                }
            }, now = { Head("Now") }, d3 = { Head("3d") }, d7 = { Head("7d") }, d30 = { Head("30d") })
        shown.forEach { s ->
            HorizontalDivider(color = HealthColors.divider)
            val poor = s.isLowQuality
            val st = ReadingInsights.state(s, b)
            val plain = poor || s.id in during
            val a = usual.at(s.timestamp)
            val value = s.rmssdStandard.roundToInt()
            val (mark, markColor, said) = when {
                plain || a.d7 == null -> Triple("", HealthColors.subtitleColor, "")
                value - a.d7 > TodayLayout.SAME_MS -> Triple("▲", HealthColors.teal, "higher than the 7 day figure")
                a.d7 - value > TodayLayout.SAME_MS -> Triple("▼", HealthColors.moderate, "lower than the 7 day figure")
                else -> Triple("●", HealthColors.subtitleColor, "about the same as the 7 day figure")
            }
            val word = when { poor -> "Not clear"; s.id in during -> "During breathing"; else -> st.title }
            val extra = if (poor) null else note(s)?.short ?: "After workout".takeIf { s.id in afterWorkout }
            val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(s.timestamp))
            val watch = beside[s.id]
            val device = com.pulsehrv.app.mobile.ui.common.sourceWord(s)
            Cells(
                Modifier.clickable { if (picked == null) onOpen(s) else onPick(if (s.id in picked) picked - s.id else picked + s.id) }.heightIn(min = 56.dp).padding(vertical = 6.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "$time, $device, $word, ${if (poor) "no value" else "$value milliseconds"} $said. ${watch?.let { "Watch at the same time ${it.rmssdStandard.roundToInt()}. " }.orEmpty()}3 days ${a.d3 ?: "none"}, 7 days ${a.d7 ?: "none"}, 30 days ${a.d30 ?: "none"}." },
                leading = if (picked == null) null else ({ Checkbox(checked = s.id in picked, onCheckedChange = null, modifier = Modifier.width(48.dp)) }),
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
                d3 = { Figure(a.d3) }, d7 = { Figure(a.d7) }, d30 = { Figure(a.d30) }
            )
            // The watch at the same moment: shown, with no averages of its own.
            if (watch != null) Cells(Modifier.clearAndSetSemantics {}.padding(bottom = 6.dp).clickable { if (picked == null) onOpen(s) }, leading = if (picked == null) null else ({ Spacer(Modifier.width(48.dp)) }),
                first = { com.pulsehrv.app.mobile.ui.common.WatchBeside("Watch") },
                now = { Text("${watch.rmssdStandard.roundToInt()}", color = HealthColors.subtitleColor, fontSize = TypeScale.title, style = tabular, maxLines = 1) },
                d3 = {}, d7 = {}, d30 = {})
        }
        HorizontalDivider(color = HealthColors.divider)
        if (more > 0 && picked == null) TextButton(onClick = { all = !all }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(if (all) "Show less" else "Show $more more", color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
        }
        if (!keyBehindMark) Text(TABLE_KEY,
            color = HealthColors.subtitleColor, fontSize = TypeScale.caption, lineHeight = 18.sp, modifier = Modifier.padding(top = Space.s))
    }
}

@Composable
private fun Cells(modifier: Modifier, leading: (@Composable () -> Unit)?, first: @Composable () -> Unit, now: @Composable () -> Unit, d3: @Composable () -> Unit, d7: @Composable () -> Unit, d30: @Composable () -> Unit) =
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        leading?.invoke()
        Box(Modifier.weight(2.2f)) { first() }
        Box(Modifier.weight(1.3f), contentAlignment = Alignment.CenterEnd) { now() }
        listOf(d3, d7, d30).forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { it() } }
    }

@Composable
private fun Head(text: String, align: TextAlign = TextAlign.End) =
    Text(text, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, lineHeight = 16.sp, textAlign = align, modifier = Modifier.fillMaxWidth())

@Composable
private fun Figure(v: Int?) = Text(v?.toString() ?: "–", color = HealthColors.subtitleColor, fontSize = TypeScale.body, style = tabular, maxLines = 1)
