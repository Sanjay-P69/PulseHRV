package com.pulsehrv.app.mobile.ui.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.HeartTimeline
import com.pulsehrv.app.mobile.insights.NightInsight
import com.pulsehrv.app.mobile.insights.NightWindow
import kotlin.math.roundToInt
import com.pulsehrv.app.mobile.Space
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun fmt(pattern: String, t: Long): String = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(t))
private val tabular = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")

/** What the night graph draws, from [from] to [to]. */
internal data class NightGraphData(
    val from: Long, val to: Long,
    val heart: List<Pair<Long, Int>>,
    /** Night readings: when and RMSSD in ms. */
    val hrv: List<Pair<Long, Float>>,
    val stages: List<HealthConnectRepository.Stage>?
)

private val DEEP = Color(0xFF5E7FF0)

private fun hm(min: Long) = if (min < 60) "$min min" else "${min / 60} h ${"%02d".format(min % 60)} m"

/** Last night: times and hours slept, then heart rate, night HRV and sleep stages on one clock. A tap opens the night in History. */
@Composable
internal fun LastNight(n: NightInsight.SleepInfo, graph: NightGraphData, onOpen: () -> Unit) {
    HorizontalDivider(Modifier.padding(top = Space.m), color = HealthColors.divider)
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Open the night", onClick = onOpen).padding(vertical = 14.dp)) {
        Text("Last night", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
        Text("${fmt("h:mm a", n.start)} to ${fmt("h:mm a", n.end)}", color = HealthColors.subtitleColor, fontSize = TypeScale.body, style = tabular)
        val facts = listOfNotNull(
            "Slept ${hm(n.asleepMinutes)}",
            graph.hrv.takeIf { it.isNotEmpty() }?.let { h -> "HRV ${h.map { it.second }.average().roundToInt()} ms" },
            graph.heart.minOfOrNull { it.second }?.let { "lowest heart $it bpm" })
        Text(facts.joinToString(" · "), color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(top = 2.dp))
        if (graph.heart.size >= 2 || graph.hrv.isNotEmpty() || graph.stages != null) NightGraph(graph)
        val parts = listOf("Deep", "REM", "Light", "Awake").mapNotNull { k -> n.stages[k]?.takeIf { it > 0 }?.let { "$k ${hm(it)}" } }
        if (parts.isNotEmpty()) Text(parts.joinToString(" · "), color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 8.dp))
        Text("Sleep from Samsung Health. Tap for the full report.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Heart rate as a line (left scale), night HRV as dots with their values, and the sleep stages as a strip below. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NightGraph(g: NightGraphData) {
    val heartColour = HealthColors.titleColor; val hrvColour = HealthColors.teal
    val sub = HealthColors.subtitleColor; val rule = HealthColors.divider; val card = HealthColors.cardBackground
    // Awake, REM, light and deep each have their own colour and key; none is the heart line's.
    val stageColours = listOf("Awake" to HealthColors.moderate, "REM" to HealthColors.accent, "Light" to DEEP.copy(alpha = 0.4f), "Deep" to DEEP)
    fun stageColour(name: String) = stageColours.firstOrNull { it.first == name }?.second ?: stageColours[2].second
    val text = rememberTextMeasurer(); val small = TextStyle(color = sub, fontSize = 12.sp)
    val lo = (g.heart.minOfOrNull { it.second } ?: 50) / 5 * 5 - 5
    val hi = maxOf((g.heart.maxOfOrNull { it.second } ?: 80) / 5 * 5 + 10, lo + 20)
    val hrvLo = (g.hrv.minOfOrNull { it.second } ?: 30f) - 15f
    val hrvHi = (g.hrv.maxOfOrNull { it.second } ?: 60f) + 8f
    Canvas(Modifier.fillMaxWidth().padding(top = 10.dp).height(166.dp).semantics { contentDescription = "Heart rate, HRV readings and sleep stages through the night" }) {
        val left = 28.dp.toPx(); val right = size.width - 6.dp.toPx()
        val top = 18.dp.toPx(); val bottom = 122.dp.toPx()
        fun x(t: Long) = left + ((t - g.from).toFloat() / (g.to - g.from).coerceAtLeast(1L)).coerceIn(0f, 1f) * (right - left)
        if (g.heart.size >= 2) {
            listOf(lo, (lo + hi) / 2, hi).forEach { v ->
                val y = bottom - (v - lo).toFloat() / (hi - lo) * (bottom - top)
                drawLine(rule, Offset(left, y), Offset(right, y), 1f)
                val label = text.measure("$v", small)
                drawText(label, topLeft = Offset(left - label.size.width - 6.dp.toPx(), y - label.size.height / 2))
            }
            HeartTimeline.lines(g.heart, stepMs = 2 * 60_000L).forEach { run ->
                run.zipWithNext().forEach { (a, b) ->
                    drawLine(heartColour, Offset(x(a.first), bottom - (a.second - lo).toFloat() / (hi - lo) * (bottom - top)),
                        Offset(x(b.first), bottom - (b.second - lo).toFloat() / (hi - lo) * (bottom - top)), 2.dp.toPx(), cap = StrokeCap.Round)
                }
            }
        }
        var taken = 0f
        g.hrv.forEach { (t, v) ->
            val at = Offset(x(t), bottom - (v - hrvLo) / (hrvHi - hrvLo).coerceAtLeast(1f) * (bottom - top))
            drawCircle(card, 5.dp.toPx(), at); drawCircle(hrvColour, 5.dp.toPx(), at, style = Stroke(2.5.dp.toPx()))
            val label = text.measure("${v.roundToInt()}", small.copy(color = hrvColour, fontWeight = FontWeight.SemiBold))
            val lx = (at.x - label.size.width / 2).coerceIn(left, right - label.size.width)
            if (lx >= taken) { drawText(label, topLeft = Offset(lx, at.y - 8.dp.toPx() - label.size.height)); taken = lx + label.size.width + 4.dp.toPx() }
        }
        g.stages?.forEach { s ->
            val a = x(s.from); val z = x(s.to)
            if (z > a) drawRoundRect(stageColour(s.name), Offset(a, bottom + 8.dp.toPx()), Size(z - a, 12.dp.toPx()), CornerRadius(3.dp.toPx()))
        }
        NightWindow.ticks(g.from, g.to).forEach { t ->
            val label = text.measure(fmt("h a", t), small)
            drawText(label, topLeft = Offset((x(t) - label.size.width / 2).coerceIn(left, size.width - label.size.width), bottom + 26.dp.toPx()))
        }
    }
    FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (g.heart.size >= 2) Key("Heart rate", heartColour)
        if (g.hrv.isNotEmpty()) Key("HRV, ms", hrvColour)
        // A plain "Asleep" stage is drawn as light sleep.
        val present = g.stages.orEmpty().map { s -> if (stageColours.any { it.first == s.name }) s.name else "Light" }.toSet()
        stageColours.filter { it.first in present }.forEach { (name, colour) -> Key(name, colour) }
    }
}

@Composable
private fun Key(name: String, colour: Color) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.padding(end = 6.dp).size(10.dp).clip(CircleShape).background(colour))
    Text(name, color = HealthColors.subtitleColor, fontSize = 14.sp)
}
