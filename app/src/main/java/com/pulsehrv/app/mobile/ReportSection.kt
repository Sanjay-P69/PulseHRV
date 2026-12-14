package com.pulsehrv.app.mobile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.ui.trends.MetricTrendChart
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

fun reportToneColor(t: ReadingInsights.Tone) = when (t) {
    ReadingInsights.Tone.GOOD -> HealthColors.optimal
    ReadingInsights.Tone.MID -> HealthColors.moderate
    ReadingInsights.Tone.LOW -> HealthColors.strained
}

@Composable
private fun ReportCard(content: @Composable ColumnScope.() -> Unit) = Surface(
    shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground,
    border = BorderStroke(1.dp, HealthColors.cardBorder), modifier = Modifier.fillMaxWidth()
) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content) }

@Composable
private fun PeriodChip(text: String, selected: Boolean, onClick: () -> Unit) = Box(
    Modifier.clip(RoundedCornerShape(50)).background(if (selected) HealthColors.teal else HealthColors.innerSurface)
        .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp)
) {
    Text((if (selected) "✓ " else "") + text, color = if (selected) HealthColors.onAccent else HealthColors.subtitleColor,
        fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold)
}

/**
 * Report tab: period picker, summary scores, learned insights, then one trend card per metric.
 * Draws only what it is given; [sleep] and [workouts] come from Health Connect, and the PDF button
 * calls [onExportPdf] with the chosen number of days.
 */
@Composable
fun ReportSection(
    sessions: List<MeasurementSession>,
    b: ReadingInsights.Baseline,
    sleep: List<HealthConnectRepository.Sleep>,
    workouts: List<HealthConnectRepository.Workout>,
    onExportPdf: (days: Int) -> Unit
) {
    var days by rememberSaveable { mutableIntStateOf(7) }
    var morningOnly by rememberSaveable { mutableStateOf(false) }
    val lastSleep = remember(sleep) { sleep.maxByOrNull { it.end }?.takeIf { it.end > System.currentTimeMillis() - 36 * 3_600_000L }?.let { it.durationMin / 60f } }
    val scores = remember(sessions, days, b, lastSleep) { PeriodReport.summaryScores(sessions, days, b, lastSleep) }
    val learned = remember(sessions, sleep, workouts) { PersonalLearning.learn(sessions, sleep, workouts) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ReportCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    listOf(7, 30, 90).forEach { d -> PeriodChip("$d days", days == d) { days = d } }
                }
                IconButton(onClick = { onExportPdf(days) }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Download, contentDescription = "Export $days-day report PDF", tint = HealthColors.subtitleColor)
                }
            }
            if (scores == null) Text("No clean readings in the last $days days yet.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    scores.forEach { sc ->
                        val tone = when { sc.value >= 75 -> ReadingInsights.Tone.GOOD; sc.value >= 55 -> ReadingInsights.Tone.MID; else -> ReadingInsights.Tone.LOW }
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(HealthColors.innerSurface).padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(sc.name, color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                            Text("${sc.value}", color = reportToneColor(tone), fontSize = TypeScale.headline, fontWeight = FontWeight.Bold)
                            Text(toneSymbol(tone) + " /100", color = HealthColors.captionColor, fontSize = TypeScale.caption)
                        }
                    }
                }
                scores.forEach { Text(it.line, color = HealthColors.bodyColor, fontSize = TypeScale.caption, lineHeight = 18.sp) }
            }
        }
        LearningCard(learned)
        ReportCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Morning readings only", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
                Switch(checked = morningOnly, onCheckedChange = { morningOnly = it })
            }
            Text("Morning readings are taken at the same time in the same state, so they are the fairest day-to-day comparison.",
                color = HealthColors.captionColor, fontSize = TypeScale.caption)
        }
        PeriodReport.Metric.values().forEach { m ->
            val st = remember(sessions, days, b, m) { PeriodReport.stats(sessions, m, days, b) }
            MetricTrendCard(st, days, morningOnly)
        }
    }
}

@Composable
fun LearningCard(r: PersonalLearning.Result) = ReportCard {
    Text("What PulseHRV has learned about you", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
    if (!r.ready) {
        LinearProgressIndicator(progress = { r.daysCollected / PersonalLearning.MIN_DAYS.toFloat() }, modifier = Modifier.fillMaxWidth(), color = HealthColors.teal)
        Text("Learning: ${r.daysCollected} of ${PersonalLearning.MIN_DAYS} days collected, ${r.daysNeeded} more needed. " +
            "Keep auto readings on and tag coffee, alcohol, stress or workouts so it can find what moves your HRV.",
            color = HealthColors.bodyColor, fontSize = TypeScale.caption, lineHeight = 18.sp)
        return@ReportCard
    }
    r.normalRange?.let { Text("Your normal RMSSD: ${it.first.roundToInt()} to ${it.second.roundToInt()} ms (last 30 days).", color = HealthColors.bodyColor, fontSize = TypeScale.caption) }
    (listOfNotNull(r.outlook) + r.insights).forEach { i ->
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(HealthColors.innerSurface).padding(12.dp)) {
            Text(toneSymbol(i.tone) + "  " + i.title, color = reportToneColor(i.tone), fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
            Text(i.text, color = HealthColors.bodyColor, fontSize = TypeScale.caption, lineHeight = 18.sp)
        }
    }
    if (r.insights.isEmpty()) Text("No strong patterns yet. Tags help it find more.", color = HealthColors.captionColor, fontSize = TypeScale.caption)
    Text("Learned on this phone from your own data only. Wellness guidance, not medical advice.", color = HealthColors.captionColor, fontSize = TypeScale.caption)
}

@Composable
private fun MetricTrendCard(st: PeriodReport.MetricStats, days: Int, morningOnly: Boolean) {
    val pts = if (morningOnly) st.points.filter { it.morning } else st.points
    ReportCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(st.metric.label, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            st.verdict?.let { v ->
                Text(toneSymbol(v.tone) + " " + v.word, color = reportToneColor(v.tone), fontSize = TypeScale.body, fontWeight = FontWeight.Bold)
            }
        }
        Text(st.metric.meaning, color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
        if (pts.isEmpty()) {
            Text(if (morningOnly) "No morning readings in the last $days days." else "No clean readings in the last $days days.",
                color = HealthColors.captionColor, fontSize = TypeScale.caption)
            return@ReportCard
        }
        MetricTrendChart(st, pts)
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("AVERAGE", color = HealthColors.captionColor, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold)
                Text((st.average?.let { PeriodReport.fmt(it) } ?: "-") + " " + st.metric.unit, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Bold)
            }
            st.changePct?.let { ch ->
                val better = if (st.metric.higherIsBetter) ch > 0 else ch < 0
                val tone = if (ch == 0) ReadingInsights.Tone.MID else if (better) ReadingInsights.Tone.GOOD else ReadingInsights.Tone.LOW
                Text((if (ch > 0) "↑ " else if (ch < 0) "↓ " else "→ ") + "${kotlin.math.abs(ch)}% vs previous $days days",
                    color = reportToneColor(tone), fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold)
            }
        }
        Text(st.sentence, color = HealthColors.bodyColor, fontSize = TypeScale.caption, lineHeight = 18.sp)
        st.morningAverage?.let { if (!morningOnly) Text("Morning average: ${PeriodReport.fmt(it)} ${st.metric.unit}", color = HealthColors.subtitleColor, fontSize = TypeScale.caption) }
    }
}

