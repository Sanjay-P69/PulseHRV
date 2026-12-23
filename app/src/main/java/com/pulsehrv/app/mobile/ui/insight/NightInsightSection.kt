package com.pulsehrv.app.mobile.ui.insight

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.NightInsight
import com.pulsehrv.app.mobile.insights.ReadingScores
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The rest of a night, one card for each subject with one plain sentence. The night's word, HRV chart and key numbers are above it in History. */
@Composable
fun NightDetails(n: NightInsight.Summary) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        n.heart?.let { h -> NightCard {
            Text("Heart rate overnight", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            Text(heartSentence(h), color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 20.sp)
        } }
        n.sleep?.takeIf { it.stages.isNotEmpty() }?.let { sl -> NightCard {
            Text("Sleep stages (Samsung)", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            StageBar(sl.stages)
            val deep = sl.stages["Deep"] ?: 0L
            val rem = sl.stages["REM"] ?: 0L
            Text(
                "Deep ${NightInsight.hm(deep)} · REM ${NightInsight.hm(rem)} · Light ${NightInsight.hm(sl.stages["Light"] ?: 0L)} · Awake ${NightInsight.hm(sl.stages["Awake"] ?: 0L)}. " +
                    "Deep sleep is when the body repairs most.",
                color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 20.sp
            )
        } }
        n.restPct?.let { rest -> NightCard {
            Text("Rest vs alert balance", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp))
                .semantics { contentDescription = "Rest $rest percent, alert ${100 - rest} percent" }) {
                Box(Modifier.weight(rest.toFloat()).fillMaxHeight().background(HealthColors.optimal))
                Box(Modifier.weight((100 - rest).toFloat()).fillMaxHeight().background(HealthColors.moderate))
            }
            Text("Rest $rest% · Alert ${100 - rest}%. " + ReadingScores.balanceSentence(rest),
                color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 20.sp)
        } }
        if (n.dots.any { it.length != NightInsight.Tone.NONE || it.recovery != NightInsight.Tone.NONE }) NightCard {
            Text("Your week at a glance", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            DotGrid(n.dots)
            Text("Green = good, amber = fair, red = poor, grey = no data. Sleep length is against 7h 30m; schedule is against your usual bedtime.",
                color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 20.sp)
        }
        n.tonight?.let { t -> NightCard {
            Text("Tonight", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            Text("Go to bed ${clock(t.bedFromMin)}–${clock(t.bedToMin)}", color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.Bold)
            Text(
                "You need about ${NightInsight.hm(t.needMin)} of sleep to wake at your usual ${clock(t.wakeMin)}." +
                    if (t.debtMin >= 30) " That includes a little extra for ${NightInsight.hm(t.debtMin)} of sleep missed this week." else " No sleep debt this week.",
                color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 20.sp
            )
        } }
        NightCard {
            Text("Last 7 nights", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            WeekBars(n.last7)
            Text(weekSentence(n.last7), color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 20.sp)
        }
    }
}

private val dayName = SimpleDateFormat("EEE", Locale.getDefault())

/** Minutes after 18:00 as a clock time, e.g. 330 → "11:30 PM". */
internal fun clock(eveningMin: Int): String {
    val m = ((18 * 60 + eveningMin) % (24 * 60) + 24 * 60) % (24 * 60)
    val h = m / 60; val mm = m % 60
    return "%d:%02d %s".format(if (h % 12 == 0) 12 else h % 12, mm, if (h < 12) "AM" else "PM")
}

internal fun heartSentence(h: NightInsight.HeartNight): String {
    val level = when {
        h.diffBpm == null -> "Average ${h.avgHr} bpm overnight."
        h.diffBpm >= 4 -> "Average ${h.avgHr} bpm, ${h.diffBpm} above your normal night: the body was working harder than usual."
        h.diffBpm <= -3 -> "Average ${h.avgHr} bpm, ${-h.diffBpm} below your normal night: a restful night."
        else -> "Average ${h.avgHr} bpm, close to your normal night (${h.normalHr})."
    }
    val shape = when (h.earlyDip) {
        true -> " It dropped early in the night, the healthy pattern."
        false -> " It only dropped late in the night; a late meal, alcohol or stress often cause this."
        null -> ""
    }
    return level + shape
}
private val hourFmt = SimpleDateFormat("h a", Locale.getDefault())

internal fun weekSentence(bars: List<NightInsight.NightBar>): String {
    val measured = bars.filter { it.rmssd != null }
    if (measured.isEmpty()) return "No night readings this week yet."
    val worst = measured.filter { it.tone == NightInsight.Tone.LOW }.minByOrNull { it.rmssd!! }
    val sleepWord = { b: NightInsight.NightBar -> b.sleepMin?.let { ", ${NightInsight.hm(it)} sleep" } ?: "" }
    return "Bar height = night HRV; green is at or above your normal. " +
        (worst?.let { "${dayName.format(Date(it.day))} was the low night${sleepWord(it)}." }
            ?: "No poor nights this week.")
}

@Composable
private fun toneColor(t: NightInsight.Tone): Color = when (t) {
    NightInsight.Tone.GOOD -> HealthColors.optimal
    NightInsight.Tone.MID -> HealthColors.moderate
    NightInsight.Tone.LOW -> HealthColors.strained
    NightInsight.Tone.NONE -> HealthColors.titleColor
}

@Composable
private fun NightCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()
    ) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content) }
}

@Composable
private fun StageBar(stages: Map<String, Long>) {
    val order = listOf("Deep", "REM", "Light", "Asleep", "Awake")
    val colors = mapOf(
        "Deep" to HealthColors.neutral, "REM" to HealthColors.accent, "Light" to HealthColors.teal,
        "Asleep" to HealthColors.teal.copy(alpha = 0.6f), "Awake" to HealthColors.moderate
    )
    val parts = order.mapNotNull { k -> stages[k]?.takeIf { it > 0 }?.let { k to it } }
    if (parts.isEmpty()) return
    Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp))) {
        parts.forEach { (k, m) -> Box(Modifier.weight(m.toFloat()).fillMaxHeight().background(colors.getValue(k))) }
    }
}

@Composable
private fun DotGrid(dots: List<NightInsight.NightDots>) {
    val rows = listOf<Pair<String, (NightInsight.NightDots) -> NightInsight.Tone>>(
        "Sleep length" to { it.length }, "Schedule" to { it.schedule }, "Recovery" to { it.recovery }, "Stability" to { it.stability }
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { (label, pick) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.width(96.dp), maxLines = 1)
                dots.forEach { d ->
                    val t = pick(d)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(14.dp).clip(RoundedCornerShape(50))
                            .background(if (t == NightInsight.Tone.NONE) HealthColors.innerSurface else toneColor(t)))
                    }
                }
            }
        }
        Row {
            Spacer(Modifier.width(96.dp))
            dots.forEach { d -> Text(dayName.format(Date(d.day)).take(2), color = HealthColors.captionColor, fontSize = TypeScale.caption,
                modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
    }
}

@Composable
private fun WeekBars(bars: List<NightInsight.NightBar>) {
    val max = bars.mapNotNull { it.rmssd }.maxOrNull() ?: 1f
    Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
        bars.forEach { b ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val frac = (b.rmssd ?: 0f) / max
                Box(
                    Modifier.width(22.dp).height((70 * frac).coerceAtLeast(3f).dp).clip(RoundedCornerShape(4.dp))
                        .background(if (b.rmssd == null) HealthColors.innerSurface else toneColor(b.tone))
                )
                Text(dayName.format(Date(b.day)), color = HealthColors.captionColor, fontSize = TypeScale.caption, maxLines = 1)
            }
        }
    }
}
