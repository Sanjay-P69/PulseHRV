package com.pulsehrv.app.mobile.ui.sleep

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.HeartTimeline
import com.pulsehrv.app.mobile.insights.MorningAdvice
import com.pulsehrv.app.mobile.insights.SleepReport

private const val HOUR_MS = 3_600_000L

/** The morning after: advice for the day, the first hours awake, and the week's resting heart. Full screen. */
@Composable
internal fun MorningDialog(r: SleepReport, onClose: () -> Unit) {
    val context = LocalContext.current
    val from = r.night.end - 2 * HOUR_MS; val to = r.night.end + 3 * HOUR_MS
    val morning by produceState<List<Pair<Long, Int>>>(emptyList(), from, to) { value = HealthConnectRepository.heartRate(context, from, to) }
    val workouts by HealthConnectRepository.workouts.collectAsState()
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        com.pulsehrv.app.mobile.MatchBars()
        Surface(color = HealthColors.background, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.systemBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
                TextButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) { Text("Back", color = HealthColors.teal, fontSize = TypeScale.body) }
                MorningCards(r, morning, workouts.filter { it.end > from && it.start < to }.map { it.start to it.end },
                    remember(r.day) { com.pulsehrv.app.mobile.data.DailyLog.read(context).day(com.pulsehrv.app.mobile.insights.Days.key(r.day)).ready })
            }
        }
    }
}

@Composable
internal fun MorningCards(r: SleepReport, morning: List<Pair<Long, Int>>, workouts: List<Pair<Long, Long>>, ready: Int? = null) = Column {
    val advice = MorningAdvice.of(r, ready)
    val levels = listOf(good, fair, poor)
    SleepCard(advice.headline) {
        Words(advice.summary)
        Tiles(listOf("Sleep time" to hm(r.asleepMin), "Sleep score" to "${r.score.total}", "Lowest heart" to (r.lowest?.let { "$it bpm" } ?: "–")))
        advice.lines.forEach { l ->
            Surface(shape = RoundedCornerShape(16.dp), color = HealthColors.row, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Row {
                        Text(l.title, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(l.tag, color = levels[l.level], fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                    }
                    Text(l.text, color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp)
                }
            }
        }
    }
    if (morning.size >= 2) SleepCard("Morning timeline", "Heart rate. Purple: asleep. Green: exercise.") {
        Line(morning, listOf(r.night.start to r.night.end), workouts)
        Tiles(listOf("Woke up" to clock(r.night.end), "Exercise" to hm(workouts.sumOf { (a, b) -> (b - a) / 60_000L }), "Latest" to "${morning.last().second} bpm"))
    }
    val lows = r.week.mapNotNull { n -> n.lowest?.let { n.day to it } }
    if (lows.size >= 2) SleepCard("Resting heart rate", "The lowest of each night.") {
        RestingWeek(lows, r.usualLowest)
    }
    if (r.heart.size >= 2) SleepCard("Heart rate at night", "Beats a minute.") {
        Line(r.heart, emptyList(), emptyList())
        Tiles(listOf("Highest" to "${r.highest}", "Lowest" to "${r.lowest}", "Average" to "${r.average}"))
    }
    Words("Guidance, not a medical device.", quiet = true)
}

@Composable
private fun Line(samples: List<Pair<Long, Int>>, asleep: List<Pair<Long, Long>>, exercise: List<Pair<Long, Long>>) {
    val t = rememberTextMeasurer(); val small = TextStyle(color = HealthColors.subtitleColor, fontSize = 12.sp)
    val ink = poor; val sleepColor = HealthColors.accent; val active = good
    val from = samples.first().first; val span = (samples.last().first - from).coerceAtLeast(1L)
    val lo = samples.minOf { it.second } - 3; val hi = samples.maxOf { it.second } + 3
    Canvas(Modifier.fillMaxWidth().height(150.dp).padding(top = 12.dp).semantics { contentDescription = "Heart rate, lowest ${lo + 3}, highest ${hi - 3}" }) {
        val left = 28.dp.toPx(); val bottom = size.height - 18.dp.toPx()
        fun x(at: Long) = left + ((at - from).toFloat() / span).coerceIn(0f, 1f) * (size.width - left)
        fun y(v: Int) = bottom - (v - lo).toFloat() / (hi - lo).coerceAtLeast(1) * bottom
        listOf(asleep to sleepColor, exercise to active).forEach { (list, c) ->
            list.forEach { (a, b) -> if (x(b) > x(a)) drawRect(c.copy(alpha = 0.22f), Offset(x(a), 0f), Size(x(b) - x(a), bottom)) }
        }
        HeartTimeline.lines(samples, stepMs = 2 * 60_000L).forEach { run ->
            run.zipWithNext().forEach { (a, b) -> drawLine(ink, Offset(x(a.first), y(a.second)), Offset(x(b.first), y(b.second)), 2.dp.toPx(), cap = StrokeCap.Round) }
        }
        listOf(lo + 3, hi - 3).forEach { drawText(t, "$it", Offset(0f, (y(it) - 8.dp.toPx()).coerceAtLeast(0f)), small) }
        drawText(t, clock(from), Offset(left, bottom + 3.dp.toPx()), small)
        val end = t.measure(clock(samples.last().first), small)
        drawText(end, topLeft = Offset(size.width - end.size.width, bottom + 3.dp.toPx()))
    }
}

@Composable
private fun RestingWeek(lows: List<Pair<Long, Int>>, usual: Int?) {
    val t = rememberTextMeasurer(); val small = TextStyle(color = HealthColors.subtitleColor, fontSize = 12.sp)
    val strong = small.copy(color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold); val line = poor; val dash = HealthColors.subtitleColor
    val lo = minOf(lows.minOf { it.second }, usual ?: 999) - 2; val hi = maxOf(lows.maxOf { it.second }, usual ?: 0) + 2
    Canvas(Modifier.fillMaxWidth().height(130.dp).padding(top = 12.dp).semantics { contentDescription = "Resting heart rate: " + lows.joinToString { "${dayName(it.first)} ${it.second}" } }) {
        val top = 20.dp.toPx(); val bottom = size.height - 20.dp.toPx(); val col = size.width / lows.size
        fun at(i: Int) = Offset(col * i + col / 2, bottom - (lows[i].second - lo).toFloat() / (hi - lo).coerceAtLeast(1) * (bottom - top))
        usual?.let { val y = bottom - (it - lo).toFloat() / (hi - lo).coerceAtLeast(1) * (bottom - top); drawLine(dash, Offset(0f, y), Offset(size.width, y), 1f) }
        lows.indices.zipWithNext().forEach { (a, b) -> drawLine(line, at(a), at(b), 2.dp.toPx()) }
        lows.forEachIndexed { i, (day, v) ->
            drawCircle(line, 4.dp.toPx(), at(i))
            val n = t.measure("$v", strong); drawText(n, topLeft = Offset(at(i).x - n.size.width / 2, at(i).y - n.size.height - 4.dp.toPx()))
            val d = t.measure(dayName(day), small); drawText(d, topLeft = Offset(at(i).x - d.size.width / 2, size.height - d.size.height))
        }
    }
    if (usual != null) Words("Line: your usual, $usual bpm.", quiet = true)
}
