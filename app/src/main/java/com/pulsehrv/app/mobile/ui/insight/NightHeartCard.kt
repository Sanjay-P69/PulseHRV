package com.pulsehrv.app.mobile.ui.insight

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.PersonalNormal
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.HeartTimeline
import com.pulsehrv.app.mobile.insights.HistoryMetric
import com.pulsehrv.app.mobile.insights.NightInsight
import com.pulsehrv.app.mobile.ui.common.SlimSlider
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private fun hm(min: Long) = if (min >= 60) "${min / 60} h ${min % 60} min" else "$min min"

/** The sleep that ended on the chosen day. */
internal fun nightSleep(state: InsightUiState, day: Long): HealthConnectRepository.Sleep? =
    state.sleep.filter { it.end in (day - 6 * 3600_000L)..(day + 14 * 3600_000L) }.maxByOrNull { it.durationMin }

/** The night in one card: its word, three numbers, and heart rate, HRV and sleep stages on one clock. */
@Composable
internal fun NightHeart(state: InsightUiState, night: HealthConnectRepository.Sleep, summary: NightInsight.Summary, hrv: List<NightInsight.Point>, band: PersonalNormal.Range?) {
    val context = LocalContext.current
    val samples by produceState<List<Pair<Long, Int>>?>(null, night.start, night.end) { value = null; value = HealthConnectRepository.heartRate(context, night.start, night.end) }
    NightHeartCard(night, samples, summary, hrv, band)
}

@Composable
internal fun NightHeartCard(
    night: HealthConnectRepository.Sleep, samples: List<Pair<Long, Int>>?, summary: NightInsight.Summary,
    hrv: List<NightInsight.Point>, band: PersonalNormal.Range?
) = Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
    Column(Modifier.padding(14.dp)) {
        val time = SimpleDateFormat("h:mm a", Locale.getDefault()); val short = SimpleDateFormat("h:mm", Locale.getDefault())
        val ink = HealthColors.titleColor; val sub = HealthColors.subtitleColor
        val asleep = (night.durationMin - (night.stages["Awake"] ?: 0L)).coerceAtLeast(0L)
        Text("Your night · ${time.format(Date(night.start))} – ${time.format(Date(night.end))}", color = sub, fontSize = 14.sp)
        Text(summary.title, color = HealthColors.teal, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
        Text(summary.text, color = ink, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(top = 2.dp))
        val lowest = samples?.minOfOrNull { it.second } ?: summary.lowestHr
        Numbers(listOf("Asleep" to "${asleep / 60} h ${"%02d".format(asleep % 60)}", "Night HRV" to (summary.avgRmssd?.let { HistoryMetric.HRV.show(it) } ?: "–"),
            "Lowest heart" to (lowest?.let { "$it bpm" } ?: "–")), Modifier.padding(top = 12.dp))

        val heart = samples.orEmpty()
        val light = HealthColors.zones[0]; val rem = HealthColors.accent; val deep = Color(0xFF5E7FF0); val awake = ink
        fun colorOf(name: String?) = when (name) { "REM" -> rem; "Deep" -> deep; "Awake" -> awake; else -> light }
        val lanes = listOf("Awake", "REM", "Light", "Deep")
        fun laneOf(name: String) = lanes.indexOf(name).takeIf { it >= 0 } ?: 2 // plain "Asleep" sits with light sleep
        fun stageAt(t: Long) = night.timeline?.firstOrNull { t >= it.from && t < it.to }?.name
        val from = night.start; val span = (night.end - night.start).coerceAtLeast(1L)
        fun share(t: Long) = ((t - from).toFloat() / span).coerceIn(0f, 1f)
        var cursor by remember(night.start, heart.size) { mutableLongStateOf(heart.firstOrNull()?.first ?: from) }
        fun choose(part: Float) { cursor = from + (span * part.coerceIn(0f, 1f).toDouble()).toLong() }

        if (samples == null) Text("Reading heart rate…", color = sub, fontSize = TypeScale.body, modifier = Modifier.padding(top = 12.dp))
        else if (heart.size < 2) Text("No heart rate from the watch for this night.", color = sub, fontSize = TypeScale.body, modifier = Modifier.padding(top = 12.dp))
        if (heart.size >= 2 || hrv.isNotEmpty() || night.timeline != null) {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                Text("Heart rate, bpm", color = sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
                if (hrv.isNotEmpty()) Text("HRV, ms", color = HealthColors.teal, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            val text = rememberTextMeasurer(); val small = TextStyle(color = sub, fontSize = 12.sp)
            val density = LocalDensity.current
            val line = with(density) { text.measure("Ag", small).size.height.toDp() }
            val laneH = line + 2.dp; val lanesH = if (night.timeline != null) laneH * 4 else 0.dp
            val heartH = 170.dp; val gap = 10.dp
            val teal = HealthColors.teal; val rule = HealthColors.divider; val card = HealthColors.cardBackground
            val label = text.measure("Awake", small).size.width.toFloat()
            val heartLo = ((heart.minOfOrNull { it.second } ?: 50) / 5 * 5 - 5); val heartHi = maxOf((heart.maxOfOrNull { it.second } ?: 80) / 5 * 5 + 10, heartLo + 20)
            val hrvLo = minOf(hrv.minOfOrNull { it.rmssd } ?: 0f, band?.low ?: 30f) - 5f
            val hrvHi = maxOf(hrv.maxOfOrNull { it.rmssd } ?: 0f, band?.high ?: 50f) + 8f
            Canvas(Modifier.fillMaxWidth().height(heartH + gap + lanesH + line + 6.dp)
                .semantics { contentDescription = "Heart rate, HRV and sleep stages through the night" }
                .pointerInput(night.start) { detectTapGestures { o -> val l = label + 6.dp.toPx(); val r = 24.dp.toPx(); choose((o.x - l) / (size.width - l - r)) } }
                .pointerInput(night.start) { detectHorizontalDragGestures { c, _ -> val l = label + 6.dp.toPx(); val r = 24.dp.toPx(); choose((c.position.x - l) / (size.width - l - r)) } }) {
                val left = label + 6.dp.toPx(); val right = size.width - 24.dp.toPx(); val bottom = heartH.toPx(); val top = 10.dp.toPx()
                fun x(t: Long) = left + share(t) * (right - left)
                fun y(v: Int) = bottom - (v - heartLo).toFloat() / (heartHi - heartLo) * (bottom - top)
                fun yh(v: Float) = bottom - (v - hrvLo) / (hrvHi - hrvLo).coerceAtLeast(1f) * (bottom - top)
                if (hrv.isNotEmpty() && band != null) drawRect(teal.copy(alpha = 0.10f), Offset(left, yh(band.high)), Size(right - left, yh(band.low) - yh(band.high)))
                listOf(0f, 0.5f, 1f).forEach { part ->
                    val gy = bottom - part * (bottom - top)
                    drawLine(rule, Offset(left, gy), Offset(right, gy), 1f)
                    val h = text.measure("${(heartLo + part * (heartHi - heartLo)).roundToInt()}", small)
                    drawText(h, topLeft = Offset(left - h.size.width - 6.dp.toPx(), gy - h.size.height / 2))
                    if (hrv.isNotEmpty()) text.measure("${(hrvLo + part * (hrvHi - hrvLo)).roundToInt()}", small.copy(color = teal)).let { drawText(it, topLeft = Offset(right + 4.dp.toPx(), gy - it.size.height / 2)) }
                }
                if (heart.size >= 2) HeartTimeline.lines(heart, stepMs = 2 * 60_000L).forEach { run ->
                    run.zipWithNext().forEach { (a, b) -> drawLine(colorOf(stageAt(b.first)), Offset(x(a.first), y(a.second)), Offset(x(b.first), y(b.second)), 2.dp.toPx(), cap = StrokeCap.Round) }
                }
                val dots = hrv.map { Offset(x(it.time), yh(it.rmssd)) to it.rmssd }
                dots.zipWithNext().forEach { (a, b) -> drawLine(teal, a.first, b.first, 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))) }
                var taken = 0f
                val used = dots.map { (at, _) -> Rect(at, 6.dp.toPx()) }.toMutableList()
                dots.forEach { (at, v) ->
                    drawCircle(card, 5.dp.toPx(), at); drawCircle(teal, 5.dp.toPx(), at, style = Stroke(2.5.dp.toPx()))
                    val t = text.measure("${v.roundToInt()}", small.copy(color = teal, fontWeight = FontWeight.SemiBold))
                    val tx = (at.x - t.size.width / 2).coerceIn(left, right - t.size.width)
                    if (tx >= taken) {
                        val ty = (at.y - 8.dp.toPx() - t.size.height).coerceAtLeast(0f)
                        drawText(t, topLeft = Offset(tx, ty)); taken = tx + t.size.width + 4.dp.toPx()
                        used += Rect(tx, ty, tx + t.size.width, ty + t.size.height)
                    }
                }
                // Highest and lowest heart rate of the night on the line, unless an HRV number or dot is already there.
                if (heart.size >= 2) {
                    val hiP = heart.maxBy { it.second }; val loP = heart.minBy { it.second }
                    listOf(hiP to false, loP to true).forEach { (p, below) ->
                        val n = text.measure("${p.second}", small.copy(color = ink, fontWeight = FontWeight.SemiBold))
                        val nx = (x(p.first) - n.size.width / 2).coerceIn(left, right - n.size.width)
                        val ny = (if (below) y(p.second) + 4.dp.toPx() else y(p.second) - 4.dp.toPx() - n.size.height).coerceIn(0f, bottom - n.size.height)
                        val box = Rect(nx, ny, nx + n.size.width, ny + n.size.height).inflate(2.dp.toPx())
                        if (used.none { it.overlaps(box) }) drawText(n, topLeft = Offset(nx, ny))
                    }
                }
                val lanesTop = bottom + gap.toPx()
                night.timeline?.let { stages ->
                    lanes.forEachIndexed { i, name -> text.measure(name, small).let { drawText(it, topLeft = Offset(left - it.size.width - 6.dp.toPx(), lanesTop + i * laneH.toPx())) } }
                    stages.forEach { s ->
                        val a = x(s.from); val z = x(s.to)
                        if (z > a) drawRoundRect(colorOf(s.name), Offset(a, lanesTop + laneOf(s.name) * laneH.toPx() + 3.dp.toPx()), Size(z - a, laneH.toPx() - 6.dp.toPx()), CornerRadius(3.dp.toPx()))
                    }
                }
                val axis = lanesTop + lanesH.toPx()
                (0..3).map { from + span * it / 3 }.forEach { t ->
                    val l = text.measure(short.format(Date(t)), small)
                    drawText(l, topLeft = Offset((x(t) - l.size.width / 2).coerceIn(left, size.width - l.size.width), axis + 2.dp.toPx()))
                }
                drawLine(ink, Offset(x(cursor), 0f), Offset(x(cursor), axis), 1.5.dp.toPx())
            }
            val near = hrv.minByOrNull { abs(it.time - cursor) }?.takeIf { abs(it.time - cursor) <= 20 * 60_000L }
            val words = listOfNotNull(time.format(Date(cursor)), stageAt(cursor), HeartTimeline.at(heart, cursor)?.let { "$it bpm" }, near?.let { "HRV ${it.rmssd.roundToInt()} ms" }).joinToString(" · ")
            Text(words, color = ink, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            SlimSlider(share(cursor), 0f..1f, Modifier.semantics { contentDescription = "Slide along the night"; stateDescription = words }) { choose(it) }
        }
        val stages = listOf("Deep", "REM", "Light", "Asleep", "Awake").mapNotNull { k -> night.stages[k]?.takeIf { it > 0 }?.let { "$k ${hm(it)}" } }
        if (stages.isNotEmpty()) Text(stages.joinToString(" · "), color = sub, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp))
        Text("Wake-ups ${night.awakenings} · asleep ${if (night.durationMin > 0) (asleep * 100.0 / night.durationMin).roundToInt() else 0}% of the time in bed",
            color = sub, fontSize = 14.sp, lineHeight = 19.sp)
    }
}

@Composable
private fun Numbers(items: List<Pair<String, String>>, modifier: Modifier) =
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { (name, value) ->
            Surface(shape = RoundedCornerShape(12.dp), color = HealthColors.row, modifier = Modifier.weight(1f).fillMaxHeight()) {
                Column(Modifier.padding(10.dp)) {
                    Text(name, color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 18.sp)
                    Text(value, color = HealthColors.titleColor, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
