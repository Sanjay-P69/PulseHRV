package com.pulsehrv.app.mobile.ui.sleep

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.HeartTimeline
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val lanes = listOf("Awake", "REM", "Light", "Deep")

/** The whole night on one small graph that needs no sliding: sleep stages, the heart-rate line over them, HRV as dots. */
@Composable
internal fun MiniSleepGraph(from: Long, to: Long, stages: List<HealthConnectRepository.Stage>, heart: List<Pair<Long, Int>>, hrv: List<Pair<Long, Float>>) {
    val inside = stages.filter { it.to > from && it.from < to }
    val beats = heart.filter { it.first in from..to }
    val points = hrv.filter { it.first in from..to }
    if (inside.isEmpty() && beats.size < 2) return
    val span = (to - from).coerceAtLeast(1L)
    val lo = (beats.minOfOrNull { it.second } ?: 50) - 3
    val hi = maxOf((beats.maxOfOrNull { it.second } ?: 80) + 3, lo + 10)
    val best = points.maxByOrNull { it.second }
    val text = rememberTextMeasurer()
    val ink = HealthColors.titleColor; val card = HealthColors.cardBackground; val teal = HealthColors.teal; val amber = fair
    val colors = (lanes + "other").associateWith { stageColor(it) }
    val small = TextStyle(color = HealthColors.subtitleColor, fontSize = 12.sp)
    val time = SimpleDateFormat("h:mm a", Locale.getDefault())
    val said = listOfNotNull(
        inside.takeIf { it.isNotEmpty() }?.let { s -> "Sleep stages: " + s.groupBy { it.name }.map { (n, v) -> "$n ${v.sumOf { it.to - it.from } / 60_000} minutes" }.joinToString() },
        beats.takeIf { it.size > 1 }?.let { b -> "Heart rate ${b.minOf { it.second }} to ${b.maxOf { it.second }}" }).joinToString(". ")
    Canvas(Modifier.fillMaxWidth().height(112.dp).padding(top = 8.dp).semantics { contentDescription = said }) {
        val left = if (inside.isEmpty()) 0f else lanes.maxOf { text.measure(it, small).size.width } + 8.dp.toPx()
        val laneH = size.height / 4
        fun x(t: Long) = left + ((t - from).toFloat() / span).coerceIn(0f, 1f) * (size.width - left)
        fun y(bpm: Int) = size.height - (bpm - lo).toFloat() / (hi - lo) * size.height
        if (inside.isNotEmpty()) lanes.forEachIndexed { i, name ->
            drawText(text, name, Offset(0f, laneH * i + 4.dp.toPx()), small.copy(color = colors.getValue(name)))
            drawRect(colors.getValue(name).copy(alpha = 0.07f), Offset(left, laneH * i), Size(size.width - left, laneH - 2.dp.toPx()))
        }
        inside.forEach { s ->
            val i = lanes.indexOf(s.name).takeIf { it >= 0 } ?: 2
            drawRoundRect(colors.getValue(lanes[i]).copy(alpha = 0.55f), Offset(x(s.from), laneH * i), Size((x(s.to) - x(s.from)).coerceAtLeast(1.5f), laneH - 2.dp.toPx()), CornerRadius(2.dp.toPx()))
        }
        if (beats.size >= 2) HeartTimeline.lines(beats, stepMs = 5 * 60_000L).forEach { run ->
            run.zipWithNext().forEach { (a, b) -> drawLine(card, Offset(x(a.first), y(a.second)), Offset(x(b.first), y(b.second)), 4.dp.toPx(), cap = StrokeCap.Round) }
            run.zipWithNext().forEach { (a, b) -> drawLine(ink, Offset(x(a.first), y(a.second)), Offset(x(b.first), y(b.second)), 1.5.dp.toPx(), cap = StrokeCap.Round) }
        }
        val top = points.maxOfOrNull { it.second } ?: 1f
        points.forEach { p ->
            // Higher dot, higher HRV; kept off the very edges.
            val at = Offset(x(p.first), size.height * (0.9f - 0.8f * p.second / top))
            drawCircle(card, 5.dp.toPx(), at)
            drawCircle(if (p == best) amber else teal, 3.5.dp.toPx(), at)
        }
    }
    Row(Modifier.fillMaxWidth()) {
        Text(time.format(Date(from)), color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.weight(1f))
        Text(time.format(Date(to)), color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
    }
    val key = listOfNotNull(beats.takeIf { it.size > 1 }?.let { b -> "Line: heart ${b.minOf { it.second }}–${b.maxOf { it.second }} bpm" },
        best?.let { "Dots: HRV, best ${it.second.roundToInt()} ms at ${time.format(Date(it.first))}" })
    if (key.isNotEmpty()) Text(key.joinToString(" · "), color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
}
