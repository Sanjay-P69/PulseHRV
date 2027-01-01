package com.pulsehrv.app.mobile.ui.insight

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.fitify.FitifyStore
import com.pulsehrv.app.mobile.insights.HistoryActivity
import com.pulsehrv.app.mobile.insights.HistoryMetric
import com.pulsehrv.app.mobile.insights.HistoryPeriod
import com.pulsehrv.app.mobile.insights.PeriodPoint
import com.pulsehrv.app.mobile.insights.PeriodStats
import com.pulsehrv.app.mobile.insights.SleepTrend
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import com.pulsehrv.app.mobile.ui.common.*
import com.pulsehrv.app.mobile.ui.today.stateColor
import com.pulsehrv.app.mobile.workout.WorkoutDay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private fun f(p: String, t: Long) = SimpleDateFormat(p, Locale.getDefault()).format(Date(t))
private fun label(from: Long, to: Long, month: Boolean) = if (month) HistoryPeriod.weekLabel(PeriodPoint(from, to, null)) else f("EEE", from)
private fun name(from: Long, to: Long, month: Boolean) = if (month) HistoryPeriod.weekLabel(PeriodPoint(from, to, null)) else f("EEE d MMM", from)
private fun hours(min: Long) = "${min / 60} h ${"%02d".format(min % 60)} m"

private fun dots(s: PeriodStats, month: Boolean) = s.points.mapIndexed { i, p -> Dot(i / (s.points.size - 1f), p.value, label(p.from, p.to, month)) }

/** Week or Month with everything: the totals, then HRV, sleep, exercise, breathing, day by day, every chart and the tags. */
@Composable
internal fun PeriodView(
    state: InsightUiState, month: Boolean, morningsOnly: Boolean, now: Long, onOpen: (MeasurementSession) -> Unit,
    startOpen: HistoryMetric?, all: Boolean
) = Column {
    val b = state.baseline
    val context = LocalContext.current
    val practices by remember { PracticeStore(context).data }.collectAsState()
    val fitify by remember { FitifyStore(context).data }.collectAsState()
    val points = remember(state, practices, fitify, month, now) { HistoryActivity.of(practices.history, fitify.workouts, state.workouts, month, now) }
    val hrv = remember(state, month, morningsOnly) { HistoryPeriod.stats(state.sessions, HistoryMetric.HRV, month, morningsOnly, b, now) }
    if (all) Totals(hrv, month, points)
    val watchBeside = com.pulsehrv.app.mobile.ui.common.rememberWatchBeside()
    val hrvWatch = remember(hrv, watchBeside) { HistoryPeriod.beside(state.sessions, watchBeside, hrv) }

    ChartCard(HistoryPeriod.headline(hrv, month)) {
        if (hrv.average != null) {
            DotChart(dots(hrv, month), hrv.band, "HRV in ms", Modifier.padding(top = 8.dp), big = true, beside = hrvWatch)
            BesideNote(hrvWatch)
            BandNote(hrv.band, b.isPersonal)
        } else Text("Take a reading, or keep automatic readings on, and your HRV is drawn here.", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(4.dp))
        if (morningsOnly && !hrv.mornings && hrv.average != null) Text("No morning readings here, so each ${if (month) "week" else "day"} is the middle of all its readings.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = 4.dp))
    }
    // A morning row is that reading: its word, and a tap opens it.
    fun morning(from: Long, to: Long) = if (month || !hrv.mornings) null else state.sessions.filter { it.timestamp in from until to && !it.isLowQuality && it.isMorning }.maxByOrNull { it.timestamp }
    fun word(p: PeriodPoint) = morning(p.from, p.to)?.let { ReadingInsights.state(it, b) } ?: p.value?.let { HistoryPeriod.wordFor(it, hrv.band ?: PersonalNormal.TYPICAL) }

    if (all) {
        val labels = points.map { label(it.from, it.to, month) }
        val sleep = points.map { SleepTrend.average(state.sleep, it.from, it.to) }
        SleepBars(sleep, labels, month)

        val from = points.firstOrNull()?.from ?: now; val to = points.lastOrNull()?.to ?: now
        MinutesCard("Exercise", points.map { it.exercise }, labels, HealthColors.zones[3], "kinds and muscles") {
            val done = fitify.workouts.filter { it.start in from until to }
            if (done.isEmpty()) Plain("No workout details for this time.")
            done.groupBy { it.name }.forEach { (n, list) -> Amount(n, "${list.sumOf { it.minutes }} min") }
            val muscles = WorkoutDay.muscleLevels(done, fitify.muscles).take(5)
            if (muscles.isNotEmpty()) Plain("Worked most: " + muscles.joinToString { it.first })
        }
        MinutesCard("Breathing", points.map { it.breathing }, labels, HealthColors.neutral, "which practices") {
            val done = practices.history.filter { it.timestamp in from until to }
            if (done.isEmpty()) Plain("No practices in this time.")
            done.groupBy { it.name ?: "Breathing practice" }.forEach { (n, list) -> Amount(n, "${list.size} × · ${(list.sumOf { it.durationSec } + 30) / 60} min") }
        }

        SectionHead(if (month) "Weeks" else "Day by day")
        Text(if (hrv.mornings) "Minutes, then morning HRV. A dash means no morning reading." else "Minutes, then HRV.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        var every by rememberSaveable(month) { mutableStateOf(false) }
        val order = points.indices.reversed().toList()
        val shown = if (every) order else order.take(5)
        shown.forEachIndexed { row, i ->
            val point = hrv.points.getOrNull(i)
            val st = point?.let(::word)
            val reading = point?.let { morning(it.from, it.to) }
            HistoryRow(name(points[i].from, points[i].to, month), "Breathing ${points[i].breathing}\nExercise ${points[i].exercise}",
                HealthColors.subtitleColor, point?.value?.let { "${toneSymbol(st!!.tone)} ${it.roundToInt()} ms" } ?: "–",
                row, shown.size, reading?.let { { onOpen(it) } })
        }
        if (order.size > 5) More(every, "Show ${order.size - 5} more") { every = !every }
    } else {
        val rows = hrv.points.filter { it.value != null }.reversed()
        if (rows.isNotEmpty()) SectionHead(if (month) "Weeks" else if (hrv.mornings) "Mornings this week" else "Days this week")
        rows.forEachIndexed { i, p ->
            val reading = morning(p.from, p.to)
            val st = word(p)!!
            HistoryRow(name(p.from, p.to, month), "${toneSymbol(st.tone)} ${st.title}", stateColor(st), HistoryMetric.HRV.show(p.value!!), i, rows.size, reading?.let { { onOpen(it) } })
        }
    }

    AllCharts(state, month, morningsOnly, now, startOpen)
    TagCard(state)
}

@Composable
private fun Totals(hrv: PeriodStats, month: Boolean, points: List<HistoryActivity.Point>) {
    val band = hrv.band
    val measured = hrv.points.mapNotNull { it.value }
    val first = if (!month && band != null && hrv.mornings && measured.isNotEmpty()) "${measured.count { it >= band.low }} of ${measured.size}" to "mornings normal"
        else (hrv.average?.let { "${it.roundToInt()} ms" } ?: "–") to "HRV"
    Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Row(Modifier.padding(vertical = 14.dp, horizontal = 8.dp)) {
            listOf(first, "${points.sumOf { it.exercise }} min" to "exercise", "${points.sumOf { it.breathing }} min" to "breathing").forEach { (value, what) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(value, color = HealthColors.titleColor, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    Text(what, color = HealthColors.subtitleColor, fontSize = 14.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** Average hours asleep for each day or week that was measured. */
@Composable
internal fun SleepBars(minutes: List<Long?>, labels: List<String>, month: Boolean) {
    val have = minutes.filterNotNull()
    if (have.isEmpty()) return
    val top = have.max().coerceAtLeast(1L)
    Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("Sleep, average ${hours(have.average().toLong())}", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).clearAndSetSemantics {
                contentDescription = "Sleep: " + labels.indices.joinToString { "${labels[it]} ${minutes[it]?.let(::hours) ?: "not measured"}" }
            }, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                minutes.forEachIndexed { i, m ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(m?.let { "%.1f".format(it / 60.0) } ?: "–", softWrap = false, color = HealthColors.titleColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Box(Modifier.padding(top = 4.dp).fillMaxWidth(0.7f).height((72 * (m ?: 0L) / top).toInt().coerceAtLeast(2).dp).clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                            .background(if (m != null) HealthColors.zones[0] else HealthColors.track))
                        Text(labels[i], color = HealthColors.subtitleColor, fontSize = 14.sp, textAlign = TextAlign.Center, minLines = if (month) 2 else 1, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            Text(if (month) "Hours a night, averaged by week" else "Hours each night", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
        }
    }
}

/** Sleep by Week or Month: hours, night HRV, then each day or week. */
@Composable
internal fun SleepPeriodView(state: InsightUiState, month: Boolean, now: Long) = Column {
    val points = remember(state, month, now) { HistoryActivity.of(emptyList(), emptyList(), emptyList(), month, now) }
    val labels = points.map { label(it.from, it.to, month) }
    val sleep = remember(state, points) { points.map { SleepTrend.average(state.sleep, it.from, it.to) } }
    val strapPieces by com.pulsehrv.app.mobile.strap.StrapNights.pieces.collectAsState()
    val nights = remember(state, points, strapPieces) { points.map { p -> SleepTrend.days(p.from, p.to).map { nightSummary(state, it) } } }
    val night = nights.map { n -> n.mapNotNull { it.avgRmssd }.takeIf { it.isNotEmpty() }?.average()?.toFloat() }
    val nightWatch = nights.map { n -> n.filter { it.strapLed }.mapNotNull { it.watchRmssd }.takeIf { it.isNotEmpty() }?.average()?.toFloat() }
    if (sleep.all { it == null } && night.all { it == null }) { HistoryNote("No sleep or night readings in this time."); return@Column }
    SleepBars(sleep, labels, month)
    if (night.any { it != null }) Box(Modifier.padding(top = 12.dp)) {
        ChartCard("Night HRV") {
            val band = PersonalNormal.reference(PersonalNormal.Kind.NIGHT, state.baseline.normal).range
            DotChart(night.mapIndexed { i, v -> Dot(i / (night.size - 1f), v, labels[i]) }, band, "Night HRV in ms", Modifier.padding(top = 8.dp), big = true, beside = nightWatch)
            BesideNote(nightWatch)
            BandNote(band, state.baseline.isPersonal)
        }
    }
    SectionHead(if (month) "Weeks" else "Days this week")
    points.indices.reversed().forEachIndexed { row, i ->
        HistoryRow(name(points[i].from, points[i].to, month), sleep[i]?.let(::hours) ?: "Not measured", HealthColors.titleColor,
            night[i]?.let { "${it.roundToInt()} ms" } ?: "–", row, points.size, null)
    }
}

/** Every other measure, one tap to draw it with its highest and lowest. */
@Composable
private fun AllCharts(state: InsightUiState, month: Boolean, morningsOnly: Boolean, now: Long, startOpen: HistoryMetric?) {
    val b = state.baseline
    SectionHead("All charts")
    var open by rememberSaveable(month) { mutableStateOf(startOpen) }
    val list = HistoryMetric.entries - HistoryMetric.HRV
    list.forEachIndexed { i, m ->
        val st = remember(state, month, morningsOnly, m) { HistoryPeriod.stats(state.sessions, m, month, morningsOnly, b, now) }
        val on = open == m
        ListRow(m.label, st.change, i, list.size, onClick = { open = if (on) null else m }, value = st.average?.let(m::show) ?: "–", arrow = if (on) AppIcons.up else AppIcons.down,
            below = if (!on) null else ({
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                    if (st.average == null) Text("No clear readings in this time.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
                    else {
                        val from = st.points.first().from; val to = st.points.last().to
                        val since = if (m == HistoryMetric.SDNN && st.mornings) HistoryPeriod.longerSince(state.sessions, from, to) else null
                        val values = st.points.mapNotNull { it.value }
                        Text("Highest ${m.show(values.max())} · lowest ${m.show(values.min())}", color = HealthColors.titleColor, fontSize = TypeScale.body)
                        DotChart(dots(st, month), st.band, m.label, mark = since?.let { s -> if (month) ((s - from).toFloat() / (to - from)) else (st.points.indexOfFirst { it.from == s } / (st.points.size - 1f)) })
                        Text(m.what + if (st.band != null) " Shaded: ${if (b.isPersonal) "your normal" else "typical adult range"}." else "", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                        since?.let { Text("From ${f("d MMM", it)} (dashed line) the morning reading is 3 minutes long instead of 2. A longer reading can give a slightly higher SDNN.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = 4.dp)) }
                    }
                }
            }))
    }
}

/** The strongest tag effect at a glance; the rest, and what the app has learned, behind "Read more". */
@Composable
private fun TagCard(state: InsightUiState) {
    var helps by rememberSaveable { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(false) }
    val top = remember(state) { ReadingTags.effects(state.sessions).firstOrNull() }
    val learned = remember(state) { PersonalLearning.learn(state.sessions, state.sleep, state.workouts) }
    val showHelps = com.pulsehrv.app.mobile.ui.notes.rememberHelps()?.hasResult == true
    val showLearned = top != null || learned.ready
    if (!showLearned && !showHelps) return // nothing known yet, nothing shown
    Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("What moves your HRV", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium)
            if (!more) top?.let { e ->
                Amount(e.tag.replaceFirstChar { it.uppercase() }, if (e.pct >= 0) "raises ${e.pct}%" else "lowers ${abs(e.pct)}%", if (e.pct >= 0) HealthColors.optimal else HealthColors.moderate)
                val few = e.tagged < 10
                Text("${if (few) "Early pattern · " else ""}${e.tagged} readings", color = HealthColors.titleColor, fontSize = 14.sp,
                    modifier = Modifier.padding(top = 4.dp).clip(CircleShape).background(HealthColors.innerSurface).padding(horizontal = 12.dp, vertical = 4.dp))
            } else if (showLearned) WhatMovesHrv(state, learned)
            if (showLearned) More(more, "Read more") { more = !more }
            if (showHelps) TextButton(onClick = { helps = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("What helps your mornings", color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
            }
        }
    }
    if (helps) com.pulsehrv.app.mobile.ui.notes.HelpsDialog { helps = false }
}

/** Effects of the user's tags, then what the app has learned from sleep, workouts and time of day. */
@Composable
private fun WhatMovesHrv(state: InsightUiState, learned: PersonalLearning.Result) = Column {
    if (ReadingTags.effects(state.sessions).isNotEmpty()) TagEffects(state.sessions)
    if (!learned.ready) return@Column
    (listOfNotNull(learned.outlook) + learned.insights).forEach { i ->
        Text(i.title, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp))
        Text(i.text, color = HealthColors.subtitleColor, fontSize = TypeScale.body)
    }
}

@Composable
private fun More(open: Boolean, closed: String, onClick: () -> Unit) =
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(if (open) "Show less" else closed, color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
    }

@Composable
private fun Plain(text: String) = Text(text, color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun Amount(what: String, value: String, colour: Color = HealthColors.titleColor) = Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
    Text(what, color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
    Text(value, color = colour, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp))
}
