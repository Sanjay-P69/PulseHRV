package com.pulsehrv.app.mobile.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.strap.StrapSession
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The strap's heart rate and HRV through the night, over the watch's sleep stages once they have arrived. */
@Composable
internal fun NightGraph(windows: List<StrapSession.Window>, stages: List<HealthConnectRepository.Stage>) {
    if (windows.size < 2) return
    val from = windows.first().time
    val to = windows.last().time + 300_000L
    NightLine("Heart rate", "bpm", windows.map { it.time to it.heart }, from, to)
    NightLine("HRV", "ms", windows.mapNotNull { w -> w.hrv?.let { w.time to it } }, from, to)
    val inside = stages.filter { it.to > from && it.from < to }
    if (inside.isNotEmpty()) {
        Text("Sleep stages from the watch (taller = deeper)", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(top = Space.s))
        val colour = HealthColors.teal
        Canvas(Modifier.fillMaxWidth().height(48.dp).semantics { contentDescription = "Sleep stages: " + inside.groupBy { it.name }.map { (n, v) -> "$n ${v.sumOf { it.to - it.from } / 60_000} minutes" }.joinToString() }) {
            inside.forEach { s ->
                val level = when { s.name.contains("deep", true) -> 1f; s.name.contains("rem", true) -> 0.65f; s.name.contains("awake", true) -> 0.12f; else -> 0.4f }
                val x = (s.from - from).coerceAtLeast(0L).toFloat() / (to - from) * size.width
                val end = (s.to - from).coerceAtMost(to - from).toFloat() / (to - from) * size.width
                drawRect(colour.copy(alpha = 0.3f + 0.7f * level), Offset(x, size.height * (1 - level)), Size(end - x, size.height * level))
            }
        }
    }
    val time = SimpleDateFormat("h:mm a", Locale.getDefault())
    Row(Modifier.fillMaxWidth()) {
        Text(time.format(Date(from)), color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
        Text(time.format(Date(to)), color = HealthColors.subtitleColor, fontSize = TypeScale.body)
    }
}

@Composable
private fun NightLine(name: String, unit: String, points: List<Pair<Long, Int>>, from: Long, to: Long) {
    if (points.size < 2) return
    val low = points.minOf { it.second }
    val high = points.maxOf { it.second }
    Text("$name, $low to $high $unit", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(top = Space.s))
    val line = HealthColors.teal
    Canvas(Modifier.fillMaxWidth().height(72.dp).padding(vertical = 4.dp).semantics { contentDescription = "$name through the night, $low to $high $unit" }) {
        val path = Path()
        var last = 0L
        points.forEach { (t, v) ->
            val x = (t - from).toFloat() / (to - from) * size.width
            val y = size.height - (v - low).toFloat() / (high - low).coerceAtLeast(1) * size.height
            // A gap in the recording is left as a gap.
            if (last == 0L || t - last > 300_000L) path.moveTo(x, y) else path.lineTo(x, y)
            last = t
        }
        drawPath(path, line, style = Stroke(2.dp.toPx()))
    }
}
