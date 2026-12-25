package com.pulsehrv.app.mobile.ui.insight

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ReadingTrends
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.fitify.FitifyStore
import com.pulsehrv.app.mobile.insights.DayStory
import com.pulsehrv.app.mobile.insights.SleepTrend
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import com.pulsehrv.app.mobile.ui.common.AppIcons
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** The four parts of a day, each its own colour and always with its word in the key. */
private val partColors @Composable get() = listOf(HealthColors.teal, HealthColors.accent, HealthColors.neutral, HealthColors.zones[3])
private val partNames = listOf("HRV", "Sleep", "Breathing", "Exercise")

/**
 * A week: each date in a ring of four quarters (HRV, sleep, breathing, exercise), a quarter lit when the day has it.
 * Below, the chosen day told in order. Tapping a date chooses it.
 */
@Composable
internal fun HistoryCalendar(state: InsightUiState, day: Long, now: Long, onDay: (Long) -> Unit, onOpen: (MeasurementSession) -> Unit, kind: HistoryKind = HistoryKind.ALL) {
    val context = LocalContext.current
    val practices by remember { PracticeStore(context).data }.collectAsState()
    val fitify by remember { FitifyStore(context).data }.collectAsState()
    val today = ReadingTrends.dayStart(now)
    val colors = partColors
    // Seven days in one row, in blocks counted back from today; the arrows move a week.
    val behind = ((today - day + 12 * 3_600_000L) / (24 * 3_600_000L)).toInt()
    val last = shift(today, -(behind / 7) * 7)
    Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onDay(shift(day, -7)) }, modifier = Modifier.size(width = 36.dp, height = 56.dp)) { Icon(AppIcons.back, "Earlier week") }
                (6 downTo 0).forEach { back ->
                    val d = shift(last, -back)
                    val cal = Calendar.getInstance().apply { timeInMillis = d }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(SimpleDateFormat("EEE", Locale.getDefault()).format(Date(d)).take(1), color = HealthColors.subtitleColor, fontSize = 14.sp)
                        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                            val p = remember(state, practices, fitify, d) { DayStory.parts(d, state.sessions, state.sleep, practices.history, fitify.workouts, state.workouts) }
                            DateRing(cal.get(Calendar.DAY_OF_MONTH), p, d == day, d > today, d == today, colors, if (d <= today) ({ onDay(d) }) else null)
                        }
                    }
                }
                IconButton(onClick = { onDay(minOf(shift(day, 7), today)) }, enabled = last < today, modifier = Modifier.size(width = 36.dp, height = 56.dp)) { Icon(AppIcons.next, "Later week") }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                partNames.forEachIndexed { i, n -> Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(10.dp).clip(CircleShape).background(colors[i])); Text(" $n", color = HealthColors.subtitleColor, fontSize = 14.sp) } }
            }
        }
    }
    val whole = remember(state, practices, fitify, day) {
        val t = SimpleDateFormat("h:mm a", Locale.getDefault())
        DayStory.of(day, state.sessions, state.baseline, state.sleep, practices.history, fitify.workouts, state.workouts) { t.format(Date(it)) }
    }
    val story = whole.filter { e -> when (kind) {
        HistoryKind.HRV -> e.kind == DayStory.Kind.HRV || e.kind == DayStory.Kind.SLEEP
        HistoryKind.BREATHING -> e.kind == DayStory.Kind.BREATHING
        HistoryKind.EXERCISE -> e.kind == DayStory.Kind.EXERCISE
        HistoryKind.SLEEP -> e.kind == DayStory.Kind.SLEEP
        // The night shown in the Sleep card below is not listed a second time.
        else -> e.kind != DayStory.Kind.SLEEP || e.time != SleepTrend.nightFor(state.sleep, day)?.start
    } }
    val breathed = practices.history.filter { it.completed && ReadingTrends.dayStart(it.timestamp) == day }.sumOf { it.durationSec }
    var all by remember(day, kind) { mutableStateOf(false) }
    val shown = if (all) story else com.pulsehrv.app.mobile.insights.DayCards.top(story)
    Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Column(Modifier.padding(16.dp)) {
            var pick by remember { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(day)), color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                TextButton(onClick = { pick = true }, modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 4.dp)) { Text("Pick date", color = HealthColors.teal, fontSize = TypeScale.body) }
            }
            if (pick) DayPickDialog(day, { it <= today }, onDay) { pick = false }
            if (kind == HistoryKind.BREATHING && breathed > 0) Text("Breathing: ${(breathed + 30) / 60} min", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(top = 4.dp))
            if (story.isEmpty() && (kind != HistoryKind.ALL || whole.isEmpty())) Text(if (kind == HistoryKind.ALL) "Nothing recorded on this day." else "No ${kind.label.let { if (it == "HRV") it else it.lowercase() }} on this day.", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(top = 8.dp))
            val time = SimpleDateFormat("h:mm a", Locale.getDefault())
            shown.forEach { e ->
                val c = colors[when (e.kind) { DayStory.Kind.HRV -> 0; DayStory.Kind.SLEEP -> 1; DayStory.Kind.BREATHING -> 2; DayStory.Kind.EXERCISE -> 3 }]
                Row(Modifier.fillMaxWidth().then(if (e.reading != null) Modifier.clickable { onOpen(e.reading) } else Modifier).padding(top = 10.dp), verticalAlignment = Alignment.Top) {
                    Text(time.format(Date(e.time)), color = HealthColors.subtitleColor, fontSize = 14.sp, style = TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.width(88.dp).padding(top = 8.dp), maxLines = 1, softWrap = false)
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(c), contentAlignment = Alignment.Center) {
                        Icon(icon(e.kind), null, tint = HealthColors.background, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(e.name, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                        Text(e.sub, color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp)
                    }
                    Text(e.value, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold, style = TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.padding(start = 8.dp, top = 4.dp))
                }
            }
            if (story.size > shown.size || all && story.size > 5) TextButton(onClick = { all = !all }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) {
                Text(if (all) "Show less" else "Show ${story.size - shown.size} more", color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
            }
        }
    }
}

private fun icon(k: DayStory.Kind): ImageVector = when (k) { DayStory.Kind.SLEEP -> AppIcons.moon; DayStory.Kind.HRV -> AppIcons.heart; DayStory.Kind.EXERCISE -> AppIcons.run; DayStory.Kind.BREATHING -> AppIcons.calm }

/** The start of the day [n] days from [day]. */
private fun shift(day: Long, n: Int) = ReadingTrends.dayStart(Calendar.getInstance().apply { timeInMillis = day; set(Calendar.HOUR_OF_DAY, 12); add(Calendar.DAY_OF_MONTH, n) }.timeInMillis)

@Composable
private fun DateRing(n: Int, p: DayStory.Parts, chosen: Boolean, future: Boolean, today: Boolean, colors: List<Color>, onClick: (() -> Unit)?) {
    val off = HealthColors.track; val sel = HealthColors.teal; val ink = HealthColors.titleColor
    val on = listOf(p.hrv, p.sleep, p.breathing, p.exercise)
    val words = partNames.filterIndexed { i, _ -> on[i] }.joinToString().ifEmpty { "nothing" }
    Box(Modifier.fillMaxSize().padding(2.dp).clip(CircleShape).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .semantics { contentDescription = "$n: $words"; selected = chosen }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 3.5.dp.toPx(); val r = size.minDimension / 2 - w
            if (chosen) drawCircle(sel, r - w)
            if (today) drawCircle(ink, r + w / 2, style = Stroke(2.dp.toPx()))
            // Days to come have no ring at all.
            if (!future) (0 until 4).forEach { q ->
                drawArc(if (on[q]) colors[q] else off, -90f + q * 90f + 6f, 78f, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = Stroke(w))
            }
        }
        Text("$n", color = if (chosen) HealthColors.onAccent else if (future) HealthColors.subtitleColor.copy(alpha = 0.55f) else HealthColors.titleColor, fontSize = 14.sp, fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal)
    }
}
