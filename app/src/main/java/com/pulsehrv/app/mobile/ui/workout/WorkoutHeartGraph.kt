package com.pulsehrv.app.mobile.ui.workout

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.insights.HeartTimeline
import com.pulsehrv.app.mobile.workout.Effort
import com.pulsehrv.app.mobile.workout.WorkoutDay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** The workout card: heart rate over shaded zones, fitted to the screen, with the exercise named in a box above. */
@Composable
internal fun WorkoutHeartGraph(h: WorkoutDay.Heart, workouts: List<FitifyWorkout>, /** Drawn dashed beside the line, to compare. */ watch: List<Pair<Long, Int>> = emptyList(),
    /** Whether the strap supplied any of the line. */ strap: Boolean = watch.isNotEmpty()) {
    // A morning and an evening workout get a card each, or the line would be a sliver.
    val blocks = remember(workouts) { HeartTimeline.blocks(workouts) }
    Column { blocks.forEach { BlockCard(h, it, alone = blocks.size == 1, watch, strap) } }
}

/** One workout inside a block, such as the warm-up, and the time its exercises fill. */
private data class Piece(val name: String, val minutes: Int, val from: Long, val to: Long, val exercises: IntRange)

@Composable
private fun BlockCard(h: WorkoutDay.Heart, workouts: List<FitifyWorkout>, alone: Boolean, watch: List<Pair<Long, Int>>, strap: Boolean) {
    val start = workouts.minOf { it.start }; val end = workouts.maxOf { it.start + it.minutes * 60_000L }
    val samples = remember(h, workouts) { if (alone) h.samples else h.samples.filter { it.first in (start - 60_000L)..(end + 120_000L) } }
    if (samples.size < 2) {
        Text("${workouts.joinToString { it.name }}: no heart rate recorded.", color = HealthColors.subtitleColor, fontSize = 14.sp, modifier = Modifier.padding(top = 16.dp))
        return
    }
    // The watch's own record of the session (start and end through Health Connect) sets the real length.
    val recorded by HealthConnectRepository.workouts.collectAsState()
    val spans = remember(workouts, recorded) { HeartTimeline.exercises(workouts, recorded.map { it.start..it.end }) }
    val parts = remember(workouts, spans) {
        var before = 0
        workouts.sortedBy { it.start }.map { w ->
            val own = (before + 1)..(before + w.exercises.size)
            before += w.exercises.size
            val mine = spans.filter { it.number in own }
            Piece(w.name, w.minutes, mine.minOfOrNull { it.from } ?: w.start, mine.maxOfOrNull { it.to } ?: (w.start + w.minutes * 60_000L), own)
        }
    }
    val from = minOf(samples.first().first, spans.firstOrNull()?.from ?: samples.first().first)
    val to = maxOf(samples.last().first, spans.lastOrNull()?.to ?: from).coerceAtLeast(from + 60_000L)
    val span = to - from
    val lines = remember(samples) { HeartTimeline.lines(samples, stepMs = 15_000L, gapMs = 3 * 60_000L) }
    // "Easy" is everything under the first zone, then the five zones.
    val names = listOf("Easy") + h.zones.map { it.name }
    val edges = listOf(0) + h.zones.map { it.fromBpm }
    val colors = listOf(HealthColors.subtitleColor) + HealthColors.zones
    // The bright line colours are too pale on their own tints on a white card.
    val light = HealthColors.cardBackground.luminance() > 0.5f
    val strokes = colors.map { if (light) lerp(it, Color.Black, 0.3f) else it }
    fun zoneOf(bpm: Int) = edges.indexOfLast { bpm >= it }.coerceAtLeast(0)
    // The same rule as the day's totals: a long gap is a pause, not time in a zone.
    val minutes = remember(samples) { Effort.zoneMinutes(samples, Effort.merge(workouts.map { it.start to it.start + it.minutes * 60_000L }), edges) }

    var chosen by remember(from) { mutableStateOf<Long?>(null) }
    var picked by remember(from) { mutableStateOf<Int?>(null) }
    // Until a finger moves it, the line sits at the highest heart rate.
    val cursor = (chosen ?: samples.maxBy { it.second }.first).coerceIn(from, to)
    fun choose(t: Long) { chosen = t.coerceIn(from, to) }

    val time = SimpleDateFormat("h:mm a", Locale.getDefault())
    // The very end of the last exercise still belongs to it.
    val now = spans.firstOrNull { cursor >= it.from && cursor < it.to } ?: spans.lastOrNull()?.takeIf { cursor - it.to in 0L..1_000L }
    val part = parts.firstOrNull { now != null && now.number in it.exercises }
    val bpm = HeartTimeline.at(samples, cursor, withinMs = 2 * 60_000L)
    val title = if (now == null || part == null) "Between exercises" else "${part.name} · ${now.title}"
    val detail = listOfNotNull(time.format(Date(cursor)), bpm?.let { "${names[zoneOf(it)]} zone" }, now?.summary?.takeIf { it.isNotEmpty() }).joinToString(" · ")

    val ink = HealthColors.titleColor; val sub = HealthColors.subtitleColor; val box = HealthColors.innerSurface; val card = HealthColors.cardBackground
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Text("${workouts.singleOrNull()?.name ?: "Workout"} · ${workouts.sumOf { it.minutes }} min", color = ink, fontSize = 20.sp, lineHeight = 26.sp,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
        // Every line is always there, so the graph below never moves up or down.
        Column(Modifier.fillMaxWidth().background(box, RoundedCornerShape(20.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(part?.takeIf { now != null }?.name ?: " ", color = sub, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(now?.title ?: "Between exercises", color = ink, fontSize = TypeScale.body, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(bpm?.let { "$it bpm" } ?: "No heart rate", color = if (bpm == null) sub else ink, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(detail, color = sub, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        val teal = HealthColors.teal; val rule = HealthColors.divider
        val text = rememberTextMeasurer()
        val small = TextStyle(color = ink, fontSize = 14.sp)
        val density = LocalDensity.current
        val gutter = with(density) { text.measure("Very hard", small).size.width.toDp() } + 10.dp
        val axis = with(density) { text.measure("Ag", small).size.height.toDp() } + 6.dp
        val beside = remember(watch, from, to) { HeartTimeline.lines(watch.filter { it.first in from..to }, stepMs = 15_000L, gapMs = 3 * 60_000L) }
        val values = samples.map { it.second } + beside.flatten().map { it.second }
        val least = (values.max() - values.min() + 16).coerceAtLeast(30) * 13 / 100 + 1
        val lowEdge = edges.firstOrNull { it > values.min() }
        val highEdge = edges.lastOrNull { it <= values.max() }
        val lo = minOf(values.min() - 8, lowEdge?.minus(least) ?: Int.MAX_VALUE).coerceAtLeast(30)
        val hi = maxOf(values.max() + 8, highEdge?.plus(least) ?: 0, lo + 30)
        Canvas(
            Modifier.padding(top = 8.dp).fillMaxWidth().height(208.dp + axis)
                .semantics {
                    contentDescription = "Heart rate from ${samples.minOf { it.second }} to ${samples.maxOf { it.second }} bpm over heart rate zones" + if (beside.isEmpty()) "" else ", with the watch as a dashed line"
                    stateDescription = listOfNotNull(title, bpm?.let { "$it bpm" }, detail).joinToString()
                    customActions = listOf(
                        CustomAccessibilityAction("Earlier") { choose(cursor - span / 40); true },
                        CustomAccessibilityAction("Later") { choose(cursor + span / 40); true }
                    )
                }
                .pointerInput(from, to, gutter) {
                    detectTapGestures { o -> choose(from + (span * ((o.x - gutter.toPx()) / (size.width - gutter.toPx())).toDouble()).toLong()) }
                }
                .pointerInput(from, to, gutter) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        choose(from + (span * ((change.position.x - gutter.toPx()) / (size.width - gutter.toPx())).toDouble()).toLong())
                    }
                }
        ) {
            val left = gutter.toPx(); val bottom = size.height - axis.toPx() - 8.dp.toPx(); val width = size.width - left
            fun x(t: Long) = left + (t - from).toFloat() / span * width
            fun y(v: Int) = bottom - (v - lo).toFloat() / (hi - lo) * bottom
            names.indices.forEach { i ->
                val low = maxOf(edges[i], lo); val high = minOf(edges.getOrElse(i + 1) { hi }, hi)
                if (high <= low) return@forEach
                val top = y(high); val tall = y(low) - top
                drawRect(colors[i].copy(alpha = if (picked == i) 0.45f else 0.2f), Offset(left, top), Size(width, tall))
                drawRect(colors[i], Offset(left - 5.dp.toPx(), top + 1.dp.toPx()), Size(4.dp.toPx(), (tall - 2.dp.toPx()).coerceAtLeast(1f)))
                val label = text.measure(names[i], small)
                if (label.size.height <= tall) drawText(label, topLeft = Offset(left - 8.dp.toPx() - label.size.width, top + (tall - label.size.height) / 2))
            }
            lines.forEach { line ->
                if (line.size == 1) drawCircle(strokes[zoneOf(line[0].second)], 2.5.dp.toPx(), Offset(x(line[0].first), y(line[0].second)))
                line.zipWithNext().forEach { (a, b) ->
                    val z = zoneOf(b.second)
                    val faded = picked != null && picked != z
                    drawLine(strokes[z], Offset(x(a.first), y(a.second)), Offset(x(b.first), y(b.second)), 3.dp.toPx(), cap = StrokeCap.Round, alpha = if (faded) 0.25f else 1f)
                }
            }
            val dashes = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
            beside.forEach { run ->
                val path = androidx.compose.ui.graphics.Path()
                run.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.first), y(p.second)) else path.lineTo(x(p.first), y(p.second)) }
                drawPath(path, ink, style = Stroke(1.5.dp.toPx(), pathEffect = dashes))
            }
            val cx = x(cursor).coerceIn(left, size.width - 1.dp.toPx())
            drawLine(ink, Offset(cx, 0f), Offset(cx, bottom), 1.5.dp.toPx())
            bpm?.let { v ->
                drawCircle(strokes[zoneOf(v)], 5.dp.toPx(), Offset(cx, y(v)))
                drawCircle(ink, 5.dp.toPx(), Offset(cx, y(v)), style = Stroke(1.5.dp.toPx()))
            }
            if (parts.size > 1) parts.forEach { p ->
                val a = x(p.from).coerceIn(left, size.width); val z = x(p.to).coerceIn(left, size.width)
                drawRect(if (p == part) teal else rule, Offset(a, bottom + 2.dp.toPx()), Size((z - a - 2.dp.toPx()).coerceAtLeast(2.dp.toPx()), 6.dp.toPx()))
            }
            val first = text.measure(time.format(Date(from)), small.copy(color = sub))
            val last = text.measure(time.format(Date(to)), small.copy(color = sub))
            drawText(first, topLeft = Offset(left, bottom + 12.dp.toPx()))
            drawText(last, topLeft = Offset(size.width - last.size.width, bottom + 12.dp.toPx()))
        }

        // Each block says its own: the strap may have been worn for one workout of the day and not the other.
        val here = strap && (watch.isEmpty() || beside.isNotEmpty())
        Text(when { !here -> "Watch only: no strap recording here."; beside.isEmpty() -> "Solid line: strap, watch filling gaps."; else -> "Solid line: strap, watch filling gaps. Dashed: watch." },
            color = sub, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        Text("Slide along the graph to see each exercise.", color = sub, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 4.dp))
        // The warm-up, main workout and stretching: a tap goes there. The bar under the graph shows when each was.
        if (parts.size > 1) Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            parts.forEach { p ->
                val here = p == part
                Surface(onClick = { choose((p.from + p.to) / 2) }, color = box, shape = RoundedCornerShape(12.dp),
                    border = if (here) BorderStroke(2.dp, HealthColors.teal) else null,
                    modifier = Modifier.weight(1f).fillMaxHeight().semantics { selected = here }) {
                    Column(Modifier.heightIn(min = 56.dp).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text(p.name, color = ink, fontSize = 14.sp, lineHeight = 18.sp, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
                            fontWeight = if (here) FontWeight.SemiBold else FontWeight.Normal)
                        Text("${p.minutes} min", color = sub, fontSize = 14.sp, lineHeight = 18.sp)
                    }
                }
            }
        }

        Column(Modifier.padding(top = 12.dp)) {
            Text("Tap a zone to light up when you were in it.", color = sub, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp))
            names.indices.reversed().forEach { i ->
                val range = if (i == 0) "under ${edges[1]}" else if (i == names.lastIndex) "${edges[i]}+" else "${edges[i]}–${edges[i + 1] - 1}"
                val shape = RoundedCornerShape(12.dp)
                Row(
                    Modifier.fillMaxWidth().then(if (picked == i) Modifier.background(box, shape).border(2.dp, HealthColors.teal, shape) else Modifier)
                        // A zone never reached has nothing to light up.
                        .toggleable(value = picked == i, enabled = minutes[i] > 0) { picked = if (it) i else null }.heightIn(min = 48.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(14.dp).background(colors[i], RoundedCornerShape(4.dp)))
                    Text(names[i], color = ink, fontSize = TypeScale.body, modifier = Modifier.padding(start = 10.dp))
                    Text(range, color = sub, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp).weight(1f))
                    Text("${minutes[i]} min", color = ink, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Total time" to "${workouts.sumOf { it.minutes }} min", "Burned" to "${workouts.sumOf { it.calories }} cal",
                "Average" to "${samples.map { it.second }.average().roundToInt()} bpm").forEach { (name, value) ->
                Column(Modifier.weight(1f)) {
                    Text(name, color = sub, fontSize = 14.sp, lineHeight = 18.sp)
                    Text(value, color = ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Text("Exercise times are estimated, as Fitify gives only the start and length of a workout.", color = sub, fontSize = 14.sp, lineHeight = 19.sp,
            modifier = Modifier.padding(top = 10.dp))
    }
}
