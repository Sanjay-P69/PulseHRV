package com.pulsehrv.app.mobile.ui.sleep

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.insights.HeartTimeline
import com.pulsehrv.app.mobile.insights.NightInsight
import com.pulsehrv.app.mobile.insights.NightWindow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val lanes = listOf("Awake", "REM", "Light", "Deep")
private val TAGS = 40.dp
private val LANE = 80.dp
private val AXIS = 24.dp
/** Width given to each minute of sleep: a night is about two screens wide. */
private const val DP_PER_MIN = 2.4f

/** The whole night on one long graph that slides sideways: stages behind, heart rate on top, HRV readings marked. */
@Composable
internal fun SleepGraph(night: HealthConnectRepository.Sleep, heart: List<Pair<Long, Int>>, hrv: List<NightInsight.Point>) {
    val best = hrv.maxByOrNull { it.rmssd }
    val from = night.start; val span = (night.end - from).coerceAtLeast(1L)
    val lo = (heart.minOfOrNull { it.second } ?: 50) / 5 * 5 - 5
    val hi = maxOf((heart.maxOfOrNull { it.second } ?: 80) / 5 * 5 + 10, lo + 20)
    fun stageAt(t: Long) = night.timeline?.firstOrNull { t >= it.from && t < it.to }?.name
    var chosen by remember(night.start) { mutableStateOf(best?.time) }
    val text = rememberTextMeasurer()
    val sub = HealthColors.subtitleColor; val ink = HealthColors.titleColor; val teal = HealthColors.teal
    val card = HealthColors.cardBackground; val rule = HealthColors.divider; val amber = fair
    val colors = (lanes + "other").associateWith { stageColor(it) }
    val small = TextStyle(color = sub, fontSize = 12.sp)
    val height = TAGS + LANE * 4 + AXIS

    Words("Line: heart rate. Green tags: your HRV readings. Yellow: best recovery. Swipe to move, tap to read.", quiet = true)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Canvas(Modifier.width(44.dp).height(height)) {
            lanes.forEachIndexed { i, name -> drawText(text, name, Offset(0f, (TAGS + LANE * i).toPx() + 4.dp.toPx()), small.copy(color = colors.getValue(name), fontWeight = FontWeight.SemiBold)) }
            (1..2).map { lo + (hi - lo) * it / 3 }.forEach { bpm ->
                val y = (TAGS + LANE * 4).toPx() - (bpm - lo).toFloat() / (hi - lo) * (LANE * 4).toPx()
                drawText(text, "$bpm", Offset(10.dp.toPx(), y - 8.dp.toPx()), small)
            }
        }
        BoxWithConstraints(Modifier.weight(1f).nestedScroll(com.pulsehrv.app.mobile.ui.common.keepSwipe)) {
            val wide = maxOf(maxWidth, (span / 60_000f * DP_PER_MIN).dp)
            val scroll = rememberScrollState()
            // Open with the chosen moment (best recovery) in view.
            val widePx = with(LocalDensity.current) { wide.toPx() }; val seenPx = constraints.maxWidth.toFloat()
            LaunchedEffect(night.start, scroll.maxValue) {
                if (scroll.maxValue in 1 until Int.MAX_VALUE) chosen?.let { scroll.scrollTo(((it - from).toFloat() / span * widePx - seenPx / 2).toInt().coerceAtLeast(0)) }
            }
            Canvas(Modifier.horizontalScroll(scroll).width(wide).height(height)
                .semantics {
                    contentDescription = "Sleep stages, heart rate and HRV through the night"
                    chosen?.let { stateDescription = listOfNotNull(clock(it), stageAt(it), HeartTimeline.at(heart, it)?.let { b -> "$b bpm" }).joinToString() }
                    fun step(by: Long): Boolean { chosen = ((chosen ?: from) + by).coerceIn(from, from + span); return true }
                    customActions = listOf(CustomAccessibilityAction("15 minutes earlier") { step(-15 * 60_000L) }, CustomAccessibilityAction("15 minutes later") { step(15 * 60_000L) })
                }
                .pointerInput(night.start) { detectTapGestures { o -> chosen = from + (span * (o.x / size.width).toDouble()).toLong() } }) {
                val top = TAGS.toPx(); val laneH = LANE.toPx(); val bottom = top + laneH * 4
                fun x(t: Long) = ((t - from).toFloat() / span).coerceIn(0f, 1f) * size.width
                fun y(bpm: Int) = bottom - (bpm - lo).toFloat() / (hi - lo) * laneH * 4
                lanes.forEachIndexed { i, name -> drawRect(colors.getValue(name).copy(alpha = 0.07f), Offset(0f, top + laneH * i), Size(size.width, laneH - 3.dp.toPx())) }
                night.timeline?.forEach { s ->
                    val i = lanes.indexOf(s.name).takeIf { it >= 0 } ?: 2
                    drawRoundRect(colors.getValue(lanes[i]).copy(alpha = 0.45f), Offset(x(s.from), top + laneH * i), Size((x(s.to) - x(s.from)).coerceAtLeast(1.5f), laneH - 3.dp.toPx()), CornerRadius(3.dp.toPx()))
                }
                (1..2).forEach { val gy = bottom - laneH * 4 * it / 3; drawLine(rule, Offset(0f, gy), Offset(size.width, gy), 1f) }
                if (heart.size >= 2) HeartTimeline.gaps(heart, from, night.end).forEach { (a, b) ->
                    drawRect(card.copy(alpha = 0.55f), Offset(x(a), top), Size(x(b) - x(a), laneH * 4))
                    val t = text.measure("No heart data", small.copy(color = ink), constraints = androidx.compose.ui.unit.Constraints(maxWidth = (x(b) - x(a)).toInt().coerceAtLeast(1)))
                    drawText(t, topLeft = Offset((x(a) + x(b) - t.size.width) / 2, bottom - t.size.height - 6.dp.toPx()))
                }
                if (heart.size >= 2) HeartTimeline.lines(heart, stepMs = 2 * 60_000L).forEach { run ->
                    run.zipWithNext().forEach { (a, b) -> drawLine(card, Offset(x(a.first), y(a.second)), Offset(x(b.first), y(b.second)), 5.dp.toPx(), cap = StrokeCap.Round) }
                    run.zipWithNext().forEach { (a, b) -> drawLine(ink, Offset(x(a.first), y(a.second)), Offset(x(b.first), y(b.second)), 2.dp.toPx(), cap = StrokeCap.Round) }
                }
                hrv.forEach { p ->
                    val c = if (p === best) amber else teal
                    val label = text.measure("${p.rmssd.roundToInt()} ms", small.copy(color = card, fontWeight = FontWeight.Bold, fontSize = 14.sp))
                    val w = label.size.width + 12.dp.toPx(); val h = label.size.height + 8.dp.toPx()
                    val left = (x(p.time) - w / 2).coerceIn(0f, size.width - w)
                    drawLine(c, Offset(x(p.time), h), Offset(x(p.time), bottom), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx())))
                    drawRoundRect(c, Offset(left, 0f), Size(w, h), CornerRadius(h / 2))
                    drawText(label, topLeft = Offset(left + 6.dp.toPx(), 4.dp.toPx()))
                }
                // When you fell asleep and woke, then the whole hours that fit between them.
                val asleepAt = text.measure(clock(night.start), small); val wokeAt = text.measure(clock(night.end), small)
                drawText(asleepAt, topLeft = Offset(0f, bottom + 4.dp.toPx()))
                drawText(wokeAt, topLeft = Offset(size.width - wokeAt.size.width, bottom + 4.dp.toPx()))
                var labelEnd = asleepAt.size.width + 8.dp.toPx()
                NightWindow.ticks(from, night.end).forEach { t ->
                    val l = text.measure(SimpleDateFormat("h a", Locale.getDefault()).format(Date(t)), small)
                    val at = (x(t) - l.size.width / 2).coerceIn(0f, size.width - l.size.width)
                    if (at >= labelEnd && at + l.size.width + 8.dp.toPx() <= size.width - wokeAt.size.width) { drawText(l, topLeft = Offset(at, bottom + 4.dp.toPx())); labelEnd = at + l.size.width + 8.dp.toPx() }
                }
                chosen?.let { drawLine(ink, Offset(x(it), top), Offset(x(it), bottom), 1.5.dp.toPx()) }
            }
        }
    }
    chosen?.let { t ->
        val near = hrv.minByOrNull { abs(it.time - t) }?.takeIf { abs(it.time - t) <= 20 * 60_000L }
        val words = (listOfNotNull(clock(t), stageAt(t), HeartTimeline.at(heart, t)?.let { "$it bpm" }, near?.let { "HRV ${it.rmssd.roundToInt()} ms" }).joinToString(" · "))
        Words(words)
    }
    best?.let {
        Text("Best recovery: ${clock(it.time)}, HRV ${it.rmssd.roundToInt()} ms" + (stageAt(it.time)?.let { s -> ", in ${if (s == "REM") s else s.lowercase()} sleep" } ?: "") + ".",
            color = amber, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
    }
}
