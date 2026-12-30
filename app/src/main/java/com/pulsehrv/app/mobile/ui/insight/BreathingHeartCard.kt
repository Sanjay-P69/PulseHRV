package com.pulsehrv.app.mobile.ui.insight

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.ReadingTrends
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.HeartTimeline
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import com.pulsehrv.app.mobile.ui.common.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun mmss(sec: Int) = "%d:%02d".format(sec / 60, sec % 60)

private typealias Practice = Pair<PracticeRecord, List<Pair<Long, Int>>>

/** The chosen day's breathing practices side by side, each only as long as it has a heart rate. A tap shows one in full. */
@Composable
internal fun BreathingDay(day: Long, alone: Boolean) {
    val context = LocalContext.current
    val data by remember { PracticeStore(context).data }.collectAsState()
    val mine = remember(data, day) { data.history.filter { it.completed && ReadingTrends.dayStart(it.timestamp) == day }.sortedBy { it.timestamp } }
    if (mine.isEmpty()) {
        if (alone) Box(Modifier.padding(top = 12.dp)) { HistoryNote("No breathing practice on this day.") }
        return
    }
    // Practices done before the line was saved can still use what Samsung Health measured then.
    val loaded by produceState<List<Practice>?>(null, mine) {
        value = mine.map { r -> r to (r.hrLine?.map { r.timestamp + it[0] * 1000L to it[1] } ?: HealthConnectRepository.heartRate(context, r.timestamp, r.endTs)) }
    }
    BreathingStrip(mine, loaded ?: return)
}

@Composable
internal fun BreathingStrip(mine: List<PracticeRecord>, loaded: List<Practice>) {
    val drawn = loaded.filter { it.second.size >= 2 }
    var chosen by remember(mine.size) { mutableStateOf<Long?>(null) }
    val minutes = (mine.sumOf { it.durationSec } + 30) / 60
    Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text("Breathing", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium)
            Text("${mine.size} ${if (mine.size == 1) "practice" else "practices"} · $minutes min" + if (drawn.size in 1 until mine.size) " · ${drawn.size} with heart rate" else "", color = HealthColors.subtitleColor, fontSize = 14.sp)
            if (drawn.isEmpty()) Text("No heart rate was saved. Keep the watch on and the breathing screen open.", color = HealthColors.subtitleColor, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
            else {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    drawn.forEach { (r, samples) -> Panel(r, samples, chosen == r.timestamp) { chosen = if (chosen == r.timestamp) null else r.timestamp } }
                }
                Text(if (drawn.size > 1) "Swipe for more, tap one to open it." else "Tap it to open it.", color = HealthColors.subtitleColor, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
    drawn.firstOrNull { it.first.timestamp == chosen }?.let { (r, samples) -> Box(Modifier.padding(top = 8.dp)) { BreathingHeartCard(r, samples) } }
}

@Composable
private fun Panel(r: PracticeRecord, samples: List<Pair<Long, Int>>, open: Boolean, onClick: () -> Unit) {
    val time = SimpleDateFormat("h:mm a", Locale.getDefault())
    val full = r.hrLine != null
    val colour = HealthColors.neutral
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = HealthColors.innerSurface, border = if (open) BorderStroke(2.dp, HealthColors.teal) else null,
        modifier = Modifier.width(168.dp).semantics { selected = open }) {
        Column(Modifier.padding(10.dp)) {
            Text(r.name ?: "Breathing practice", color = HealthColors.titleColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${time.format(Date(r.timestamp))} · ${(r.durationSec + 30) / 60} min", color = HealthColors.subtitleColor, fontSize = 14.sp, maxLines = 1)
            val lo = samples.minOf { it.second }; val hi = samples.maxOf { it.second }
            Text("$hi", color = HealthColors.subtitleColor, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
            Canvas(Modifier.fillMaxWidth().height(44.dp).padding(vertical = 3.dp)) {
                val t0 = samples.first().first; val length = (samples.last().first - t0).coerceAtLeast(1L).toFloat()
                val points = samples.map { (t, v) -> Offset((t - t0) / length * size.width, size.height - (v - lo).toFloat() / (hi - lo).coerceAtLeast(1) * size.height) }
                val dash = if (full) null else PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx()))
                points.zipWithNext().forEach { (a, b) -> drawLine(colour, a, b, 2.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash) }
                if (!full) points.forEach { drawCircle(colour, 3.dp.toPx(), it) }
            }
            Text("$lo bpm lowest", color = HealthColors.subtitleColor, fontSize = 14.sp)
            Text(if (full) "Full heart rate" else "From watch, few points", color = HealthColors.subtitleColor, fontSize = 14.sp)
        }
    }
}

@Composable
internal fun BreathingHeartCard(record: PracticeRecord, samples: List<Pair<Long, Int>>) =
    Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            // Samsung measures only now and then, so its graph covers just the time it has readings for.
            val sparse = record.hrLine == null
            val from = if (sparse) samples.first().first else record.timestamp
            val to = if (sparse) maxOf(samples.last().first, from + 1_000L) else maxOf(record.endTs, samples.last().first)
            val out = HealthColors.teal; val into = HealthColors.zones[0]
            val inhaling = record.hrLine?.associate { record.timestamp + it[0] * 1000L to (it[2] == 1) }
            fun colorAt(t: Long) = if (inhaling?.get(t) == true) into else out
            fun since(t: Long) = mmss(((t - record.timestamp) / 1000).toInt())
            val minutes = (record.durationSec + 30) / 60
            val lines = remember(samples) { if (sparse) listOf(samples.sortedBy { it.first }) else HeartTimeline.lines(samples, stepMs = 1000L, gapMs = 20_000L) }
            HeartCard(
                pill = "Breathing", pillColor = out, title = "${record.name ?: "Breathing practice"} ${if (minutes > 0) "$minutes min" else "${record.durationSec} s"}",
                lines = lines, from = from, to = to,
                colorAt = { t, _ -> colorAt(t) },
                xLabels = (0..4).map { from + (to - from) * it / 4 }.map { it to since(it) },
                reading = { at ->
                    val near = samples.minByOrNull { kotlin.math.abs(it.first - at) }
                    val word = near?.let { inhaling?.get(it.first)?.let { breathingIn -> if (breathingIn) "In" else "Out" } }
                    // Sparse readings: the nearest one, at its own time.
                    CardReading(listOfNotNull(since(if (sparse) near?.first ?: at else at), word).joinToString(" · "),
                        if (sparse) near?.second else HeartTimeline.at(samples, at, withinMs = 5 * 60_000L), near?.let { colorAt(it.first) } ?: out)
                },
                description = "Heart rate during the practice, from ${samples.minOf { it.second }} to ${samples.maxOf { it.second }} bpm",
                legend = if (inhaling == null) emptyList() else listOf(
                    CardLegend("In-breath", into, record.inSec?.let { mmss(it) } ?: ""),
                    CardLegend("Out-breath", out, record.outSec?.let { mmss(it) } ?: "")),
                totals = listOf("Before" to (record.hrBefore?.let { "$it bpm" } ?: "–"), "After" to (record.hrAfter?.let { "$it bpm" } ?: "–"), "Breaths" to "${record.completedCycles}"),
                note = if (!sparse) "Heart rate usually rises a little on each in-breath and falls on each out-breath."
                    else "From Health Connect, which has a figure only now and then, so single breaths do not show.",
                dashed = sparse
            )
        }
    }
