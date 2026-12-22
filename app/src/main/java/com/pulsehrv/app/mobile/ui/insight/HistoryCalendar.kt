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
 * A month: each date in a ring of four quarters (HRV, sleep, breathing, exercise), a quarter lit when the day has it.
 * Below, the chosen day told in order. Tapping a date chooses it.
 */
@Composable
internal fun HistoryCalendar(state: InsightUiState, day: Long, now: Long, onDay: (Long) -> Unit, onOpen: (MeasurementSession) -> Unit, kind: HistoryKind = HistoryKind.ALL) {
    val context = LocalContext.current
    val practices by remember { PracticeStore(context).data }.collectAsState()
    val fitify by remember { FitifyStore(context).data }.collectAsState()
    var month by remember(day) { mutableStateOf(Calendar.getInstance().apply { timeInMillis = day; set(Calendar.DAY_OF_MONTH, 1) }.timeInMillis) }
    val today = ReadingTrends.dayStart(now)
    val colors = partColors
    val title = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(month))
    Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = add(month, -1) }) { Icon(AppIcons.back, "Earlier month") }
                Text(title, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                IconButton(onClick = { month = add(month, 1) }, enabled = add(month, 1) <= today) { Icon(AppIcons.next, "Later month") }
            }
            val cal = Calendar.getInstance()
            val first = (Calendar.getInstance().apply { timeInMillis = month }.get(Calendar.DAY_OF_WEEK) - cal.firstDayOfWeek + 7) % 7
            val days = Calendar.getInstance().apply { timeInMillis = month }.getActualMaximum(Calendar.DAY_OF_MONTH)
            Row(Modifier.fillMaxWidth()) {
                (0 until 7).forEach { i ->
                    val c = Calendar.getInstance().apply { set(Calendar.DAY_OF_WEEK, (cal.firstDayOfWeek - 1 + i) % 7 + 1) }
                    Text(SimpleDateFormat("EEE", Locale.getDefault()).format(c.time).take(1), color = HealthColors.subtitleColor, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                }
            }
            (0 until (first + days + 6) / 7).forEach { w ->
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    (0 until 7).forEach { k ->
                        val n = w * 7 + k - first + 1
                        Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                            if (n in 1..days) {
                                val d = ReadingTrends.dayStart(Calendar.getInstance().apply { timeInMillis = month; set(Calendar.DAY_OF_MONTH, n); set(Calendar.HOUR_OF_DAY, 12) }.timeInMillis)
                                val p = remember(state, practices, fitify, d) { DayStory.parts(d, state.sessions, state.sleep, practices.history, fitify.workouts, state.workouts) }
                                DateRing(n, p, d == day, d > today, colors, if (d <= today) ({ onDay(d) }) else null)
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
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
        else -> true
    } }
    val breathed = practices.history.filter { it.completed && ReadingTrends.dayStart(it.timestamp) == day }.sumOf { it.durationSec }
    Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(day)), color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium)
            if (kind == HistoryKind.BREATHING && breathed > 0) Text("Breathing: ${(breathed + 30) / 60} min", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(top = 4.dp))
            if (story.isEmpty()) Text(if (kind == HistoryKind.ALL) "Nothing recorded on this day." else "No ${kind.label.let { if (it == "HRV") it else it.lowercase() }} on this day.", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(top = 8.dp))
            val time = SimpleDateFormat("h:mm a", Locale.getDefault())
            story.forEachIndexed { i, e ->
                val c = colors[when (e.kind) { DayStory.Kind.HRV -> 0; DayStory.Kind.SLEEP -> 1; DayStory.Kind.BREATHING -> 2; DayStory.Kind.EXERCISE -> 3 }]
                Row(Modifier.fillMaxWidth().then(if (e.reading != null) Modifier.clickable { onOpen(e.reading) } else Modifier).padding(top = 10.dp), verticalAlignment = Alignment.Top) {
                    Text(time.format(Date(e.time)), color = HealthColors.subtitleColor, fontSize = 14.sp, style = TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.width(76.dp).padding(top = 8.dp))
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(c), contentAlignment = Alignment.Center) {
                        Icon(icon(e.kind), null, tint = HealthColors.background, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(e.title, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                        Text(e.sub, color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp)
                    }
                }
            }
        }
    }
}

private fun icon(k: DayStory.Kind): ImageVector = when (k) { DayStory.Kind.SLEEP -> AppIcons.moon; DayStory.Kind.HRV -> AppIcons.heart; DayStory.Kind.EXERCISE -> AppIcons.run; DayStory.Kind.BREATHING -> AppIcons.calm }

private fun add(month: Long, n: Int) = Calendar.getInstance().apply { timeInMillis = month; add(Calendar.MONTH, n) }.timeInMillis

@Composable
private fun DateRing(n: Int, p: DayStory.Parts, chosen: Boolean, future: Boolean, colors: List<Color>, onClick: (() -> Unit)?) {
    val off = HealthColors.track; val sel = HealthColors.teal
    val on = listOf(p.hrv, p.sleep, p.breathing, p.exercise)
    val words = partNames.filterIndexed { i, _ -> on[i] }.joinToString().ifEmpty { "nothing" }
    Box(Modifier.fillMaxSize().padding(2.dp).clip(CircleShape).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .semantics { contentDescription = "$n: $words"; selected = chosen }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 3.5.dp.toPx(); val r = size.minDimension / 2 - w
            if (chosen) drawCircle(sel, r - w)
            (0 until 4).forEach { q ->
                drawArc(if (on[q] && !future) colors[q] else off, -90f + q * 90f + 6f, 78f, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = Stroke(w))
            }
        }
        Text("$n", color = if (chosen) HealthColors.onAccent else if (future) HealthColors.subtitleColor else HealthColors.titleColor, fontSize = 14.sp, fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal)
    }
}
