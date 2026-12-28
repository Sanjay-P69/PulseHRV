package com.pulsehrv.app.mobile.ui.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.TodayLayout
import com.pulsehrv.app.mobile.insights.TodaySummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private fun fmt(pattern: String, t: Long): String = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(t))

/** The last seven mornings as columns, each against the usual for its own weekday (owner, 28 Dec 2026). */
@Composable
internal fun WeekCard(week: TodaySummary.Week) {
    if (week.days.count { it.rmssd != null } < 2) return
    val line = HealthColors.moderate; val teal = HealthColors.teal
    Surface(Modifier.padding(start = Space.l, end = Space.l, top = Space.s).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground) {
        Column(Modifier.padding(Space.l)) {
            Text(if (week.mornings) "Last 7 mornings" else "HRV, last 7 days", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium)
            val hasUsual = week.days.any { it.usual != null }
            Text(if (hasUsual) "Dashed line: your usual for that weekday, from the last 4 weeks." else "Your usual for each weekday shows after a week of readings.",
                color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            val top = week.days.flatMap { listOfNotNull(it.rmssd, it.usual) }.max().coerceAtLeast(1f)
            val words = week.days.joinToString { "${fmt("EEEE", it.dayStart)} ${it.rmssd?.roundToInt() ?: "no reading"}" + (it.usual?.let { u -> ", usual ${u.roundToInt()}" } ?: "") }
            Canvas(Modifier.fillMaxWidth().padding(top = Space.m).height(110.dp).semantics { contentDescription = "HRV in ms: $words." }) {
                val label = 56.dp.toPx(); val step = (size.width - label) / 7f; val pad = 6.dp.toPx()
                fun x(i: Int) = label + step * (i + 0.5f)
                fun y(v: Float) = size.height - v / top * (size.height - pad)
                week.days.forEachIndexed { i, d ->
                    d.rmssd?.let { v -> drawRoundRect(if (i == 6) teal else teal.copy(alpha = 0.55f), Offset(x(i) - step * 0.3f, y(v)), Size(step * 0.6f, size.height - y(v)), CornerRadius(5.dp.toPx())) }
                }
                week.days.zipWithNext().forEachIndexed { i, (a, b) ->
                    if (a.usual != null && b.usual != null) drawLine(line, Offset(x(i), y(a.usual)), Offset(x(i + 1), y(b.usual)), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx())))
                }
                week.days.forEachIndexed { i, d -> d.usual?.let { drawCircle(line, 3.5.dp.toPx(), Offset(x(i), y(it))) } }
            }
            Numbers("", week.days.map { fmt("EEE", it.dayStart) }, HealthColors.subtitleColor, false)
            Numbers("This day", week.days.map { it.rmssd?.roundToInt()?.toString() ?: "–" }, HealthColors.titleColor, true)
            if (hasUsual) Numbers("Usual", week.days.map { it.usual?.roundToInt()?.toString() ?: "–" }, line, false)
            val last = week.days.last()
            val note = when {
                TodayLayout.lowRun(week.days.map { it.rmssd to it.usual }) -> "Three low mornings in a row. Rest more, and see a doctor if you feel unwell."
                last.rmssd != null && last.usual != null -> "This ${fmt("EEEE", last.dayStart)} ${last.rmssd.roundToInt()}, your usual ${fmt("EEEE", last.dayStart)} ${last.usual.roundToInt()}."
                else -> null
            }
            note?.let { Text(it, color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 22.sp,
                modifier = Modifier.padding(top = Space.m).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(HealthColors.innerSurface).padding(horizontal = 14.dp, vertical = Space.m)) }
            if (week.mornings && week.days.any { it.late && it.rmssd != null })
                Text("Where the morning reading was missed, a later one is used.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = Space.xs))
        }
    }
}

@Composable
private fun Numbers(name: String, values: List<String>, color: androidx.compose.ui.graphics.Color, bold: Boolean) =
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = color, fontSize = TypeScale.caption, maxLines = 1, modifier = Modifier.width(56.dp))
        values.forEach { Text(it, color = color, fontSize = TypeScale.caption, maxLines = 1, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
    }
