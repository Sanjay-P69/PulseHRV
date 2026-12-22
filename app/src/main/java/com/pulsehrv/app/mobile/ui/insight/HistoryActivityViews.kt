package com.pulsehrv.app.mobile.ui.insight

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.fitify.FitifyStore
import com.pulsehrv.app.mobile.insights.HistoryActivity
import com.pulsehrv.app.mobile.insights.HistoryPeriod
import com.pulsehrv.app.mobile.insights.PeriodStats
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import com.pulsehrv.app.mobile.ui.common.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** What History shows. */
enum class HistoryKind(val label: String) {
    ALL("All"), HRV("HRV"), BREATHING("Breathing"), EXERCISE("Exercise"), PRESSURE("Blood pressure");

    val showsHrv get() = this == ALL || this == HRV
}

/** The drop-down over Day, Week, Month and Night. */
@Composable
internal fun HistoryKindPicker(kind: HistoryKind, onKind: (HistoryKind) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = HealthColors.innerSurface, contentColor = HealthColors.titleColor)) {
            Text(kind.label, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Icon(AppIcons.down, "Choose what to see")
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            HistoryKind.entries.forEach { k ->
                DropdownMenuItem(text = { Text(if (k == HistoryKind.PRESSURE) "${k.label} (later)" else k.label, fontSize = TypeScale.title, fontWeight = if (k == kind) FontWeight.SemiBold else FontWeight.Normal) },
                    onClick = { open = false; onKind(k) }, modifier = Modifier.widthIn(min = 260.dp).heightIn(min = 56.dp),
                    trailingIcon = if (k == kind) ({ Icon(AppIcons.check, "Chosen", tint = HealthColors.teal) }) else null)
            }
        }
    }
}

@Composable
internal fun HistoryNote(text: String) = Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
    Text(text, color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 24.sp, modifier = Modifier.padding(20.dp))
}

@Composable
private fun rememberActivity(state: InsightUiState, month: Boolean, now: Long): List<HistoryActivity.Point> {
    val context = LocalContext.current
    val practices by remember { PracticeStore(context).data }.collectAsState()
    val fitify by remember { FitifyStore(context).data }.collectAsState()
    return remember(state, practices, fitify, month, now) { HistoryActivity.of(practices.history, fitify.workouts, state.workouts, month, now) }
}

private fun dayLabel(p: HistoryActivity.Point, month: Boolean) =
    if (month) HistoryPeriod.weekLabel(com.pulsehrv.app.mobile.insights.PeriodPoint(p.from, p.to, null))
    else SimpleDateFormat("EEE", Locale.getDefault()).format(Date(p.from))

/** One number and bar for each day or week. */
@Composable
internal fun MinutesCard(title: String, minutes: List<Int>, labels: List<String>, color: Color) {
    val top = minutes.maxOrNull()?.coerceAtLeast(1) ?: 1
    Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("$title, ${minutes.sum()} min", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).clearAndSetSemantics {
                contentDescription = "$title: " + labels.indices.joinToString { "${labels[it]} ${minutes[it]} minutes" }
            }, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                minutes.forEachIndexed { i, m ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$m", softWrap = false, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                        Box(Modifier.padding(top = 4.dp).fillMaxWidth(0.7f).height((72 * m / top).coerceAtLeast(2).dp).clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)).background(if (m > 0) color else HealthColors.track))
                        Text(labels[i], color = HealthColors.subtitleColor, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun DayRow(date: String, what: String, sub: String?, i: Int, n: Int, word: Pair<String, Color>? = null, onClick: (() -> Unit)? = null) =
    Surface(shape = rowShape(i, n), color = HealthColors.row, modifier = Modifier.fillMaxWidth().padding(bottom = if (i < n - 1) 2.dp else 0.dp)) {
        Column((if (onClick != null) Modifier.clickableRow(onClick) else Modifier).fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(date, color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            Text(what, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
            word?.let { Text(it.first, color = it.second, fontSize = TypeScale.body) }
            sub?.let { Text(it, color = HealthColors.subtitleColor, fontSize = TypeScale.caption) }
        }
    }

private fun rowName(p: HistoryActivity.Point, month: Boolean) =
    if (month) dayLabel(p, true) else SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(p.from))

/** Week or Month of one activity: its minutes, then each day or week. */
@Composable
internal fun ActivityView(state: InsightUiState, kind: HistoryKind, month: Boolean, now: Long) = Column {
    val points = rememberActivity(state, month, now)
    val breathing = kind == HistoryKind.BREATHING
    val values = points.map { if (breathing) it.breathing else it.exercise }
    MinutesCard(if (breathing) "Breathing" else "Exercise", values, points.map { dayLabel(it, month) }, if (breathing) HealthColors.neutral else HealthColors.zones[3])
    SectionHead(if (month) "Weeks" else "Days this week")
    points.indices.reversed().forEachIndexed { row, i -> DayRow(rowName(points[i], month), if (values[i] == 0) "None" else "${values[i]} min", null, row, points.size) }
}

/** Under All: the breathing and exercise minutes, then every day or week with all three together. [hrv] has the same days. */
@Composable
internal fun AllActivityView(
    state: InsightUiState, hrv: PeriodStats, month: Boolean, now: Long,
    /** The HRV word of a day or week, and what a tap opens. */ of: (com.pulsehrv.app.mobile.insights.PeriodPoint) -> Pair<Pair<String, Color>?, (() -> Unit)?>
) = Column {
    val points = rememberActivity(state, month, now)
    val labels = points.map { dayLabel(it, month) }
    MinutesCard("Breathing", points.map { it.breathing }, labels, HealthColors.neutral)
    MinutesCard("Exercise", points.map { it.exercise }, labels, HealthColors.zones[3])
    SectionHead(if (month) "Week by week" else "Day by day")
    points.indices.reversed().forEachIndexed { row, i ->
        val point = hrv.points.getOrNull(i)
        val value = point?.value
        val (word, open) = point?.let(of) ?: (null to null)
        DayRow(rowName(points[i], month), value?.let { "HRV ${it.roundToInt()}\u00A0ms" } ?: "No HRV reading",
            "Breathing ${points[i].breathing} min · Exercise ${points[i].exercise} min", row, points.size, word, open)
    }
}
