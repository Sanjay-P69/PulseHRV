package com.pulsehrv.app.mobile.ui.insight

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.data.SettingsRepository
import com.pulsehrv.app.mobile.insights.HistoryMetric
import com.pulsehrv.app.mobile.insights.HistoryPeriod
import com.pulsehrv.app.mobile.insights.PeriodStats
import com.pulsehrv.app.mobile.ui.common.*
import com.pulsehrv.app.mobile.ui.reading.ReadingDetailDialog
import com.pulsehrv.app.mobile.ui.today.stateColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class HistoryView(val label: String) { DAY("Day"), WEEK("Week"), MONTH("Month"), NIGHT("Night") }

/** The History tab: Day, Week, Month and Night, one PDF button, HRV open at the top and every other chart one tap away. */
@Composable
fun HistoryScreen(modifier: Modifier = Modifier, packet: TelemetryPacket, onDeleteSession: (MeasurementSession) -> Unit,
    /** Open at last night (from Today). */ openNight: Boolean = false, onNightOpened: () -> Unit = {}, viewModel: InsightViewModel = viewModel(factory = InsightViewModel.Factory)) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current // the PDF's Open / Share dialog needs the screen
    val settings = remember { SettingsRepository.get(context) }
    val chartSettings by settings.watchSettings.collectAsState()
    LaunchedEffect(Unit) { viewModel.loadSkippedReadings() }
    val now = remember(state) { System.currentTimeMillis() }
    val today = ReadingTrends.dayStart(now)
    var view by rememberSaveable { mutableStateOf(HistoryView.DAY) } // first in the row, so a swipe right goes back to Breathe
    var day by rememberSaveable { mutableLongStateOf(today) }
    var kind by rememberSaveable { mutableStateOf(HistoryKind.ALL) }
    LaunchedEffect(openNight) { if (openNight) { view = HistoryView.NIGHT; kind = HistoryKind.ALL; day = today; onNightOpened() } }
    var openId by remember { mutableStateOf<String?>(null) }
    HistoryContent(
        state, view, day, chartSettings.chartsMorningOnly, now, modifier, onView = { view = it }, onDay = { day = it }, onOpen = { openId = it.id },
        onDelete = viewModel::deleteReadings, kind = kind, onKind = { kind = it },
        onPdf = {
            when (view) {
                HistoryView.DAY -> viewModel.shareDayPdf(context, insightDay(state, day, night = false), packet)
                HistoryView.WEEK -> viewModel.sharePeriodPdf(context, 7)
                HistoryView.MONTH -> viewModel.sharePeriodPdf(context, 30)
                HistoryView.NIGHT -> viewModel.shareNightPdf(context, nightSummary(state, day))
            }
        }
    )
    state.sessions.firstOrNull { it.id == openId }?.let { s ->
        ReadingDetailDialog(s, state.baseline, backTo = "History", onViewPdf = { viewModel.viewReadingPdf(context, s) }, onDownloadPdf = { viewModel.shareReadingPdf(context, s) },
            onDelete = { openId = null; onDeleteSession(s) }, onClose = { openId = null })
    }
}

@Composable
internal fun HistoryContent(
    state: InsightUiState, view: HistoryView, day: Long, morningsOnly: Boolean, now: Long, modifier: Modifier = Modifier,
    onView: (HistoryView) -> Unit = {}, onDay: (Long) -> Unit = {}, onOpen: (MeasurementSession) -> Unit = {}, onDelete: (Set<String>) -> Unit = {}, onPdf: () -> Unit = {},
    startOpen: HistoryMetric? = null, kind: HistoryKind = HistoryKind.ALL, onKind: (HistoryKind) -> Unit = {}
) {
    val has = state.sessions.isNotEmpty()
    // Day, Week, Month and Night lie side by side: a swipe moves between them; from Day a swipe right goes back to Breathe.
    val pager = androidx.compose.foundation.pager.rememberPagerState(view.ordinal) { HistoryView.entries.size }
    LaunchedEffect(view) { if (pager.currentPage != view.ordinal) pager.animateScrollToPage(view.ordinal) }
    val hv = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(pager.settledPage) { if (pager.settledPage != view.ordinal) { Haptics.tick(hv); onView(HistoryView.entries[pager.settledPage]) } }
    Column(modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BigTitle("History", Modifier.weight(1f).padding(start = 4.dp))
                if (kind.showsHrv) FilledTonalButton(onClick = onPdf, enabled = has, modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(start = 16.dp, end = 18.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = HealthColors.innerSurface, contentColor = HealthColors.titleColor)) {
                    Icon(AppIcons.pdf, null, Modifier.size(20.dp)); Text("PDF report", fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp))
                }
            }
            HistoryKindPicker(kind, onKind, Modifier.padding(top = 12.dp))
            Segments(HistoryView.entries.map { it to it.label }, HistoryView.entries[pager.targetPage], Modifier.padding(top = 12.dp, bottom = 16.dp), onView)
        }
        androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.weight(1f), verticalAlignment = Alignment.Top, key = { it }) { page ->
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 128.dp)) {
                val v = HistoryView.entries[page]
                when {
                    kind == HistoryKind.PRESSURE -> item { HistoryNote("Blood pressure will appear here after you add a monitor.") }
                    v == HistoryView.NIGHT && !kind.showsHrv -> item { HistoryNote("Night is about your sleep. Choose Day, Week or Month to see your ${kind.label.lowercase()}.") }
                    v == HistoryView.NIGHT -> item { DayPicker(state, day, now, onDay, night = true); NightView(state, day, onOpen) }
                    v == HistoryView.DAY -> item {
                        HistoryCalendar(state, day, now, onDay, onOpen, kind)
                        if (kind == HistoryKind.ALL || kind == HistoryKind.EXERCISE) DayWorkouts(day)
                        if (kind == HistoryKind.ALL || kind == HistoryKind.BREATHING) BreathingHeart(day, alone = kind == HistoryKind.BREATHING)
                        if (kind != HistoryKind.BREATHING) Box(Modifier.padding(top = 12.dp)) { DayHeart(state, day, now) }
                        if (kind.showsHrv) DayView(state, day, now, onOpen, onDelete)
                    }
                    !kind.showsHrv -> item { ActivityView(state, kind, v == HistoryView.MONTH, now) }
                    else -> item { PeriodView(state, v == HistoryView.MONTH, morningsOnly, now, onOpen, startOpen, all = kind == HistoryKind.ALL) }
                }
            }
        }
    }
}
/** That day's workouts (earlier days live here, not on Today); a tap opens the workout report. */
@Composable
private fun DayWorkouts(day: Long) {
    val context = LocalContext.current
    val setup by remember { com.pulsehrv.app.mobile.data.AppSetup.state(context) }.collectAsState()
    val data by remember { com.pulsehrv.app.mobile.fitify.FitifyStore(context).data }.collectAsState()
    val list = remember(data, day) { data.workouts.filter { ReadingTrends.dayStart(it.start) == day } }
    var open by remember { mutableStateOf(false) }
    if (!setup.workouts || list.isEmpty()) return
    Box(Modifier.layoutWide(16.dp)) { Column { com.pulsehrv.app.mobile.ui.fitify.WorkoutsCard("Workouts", list, data.muscles, Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp)) { open = true } } }
    if (open) com.pulsehrv.app.mobile.ui.workout.WorkoutReportDialog(list, data.muscles, backTo = "History") { open = false }
}

@Composable
internal fun ChartCard(headline: String, content: @Composable ColumnScope.() -> Unit) =
    Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(headline, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp))
            content()
        }
    }

private fun dots(s: PeriodStats, month: Boolean): List<Dot> {
    val f = SimpleDateFormat("EEE", Locale.getDefault())
    return s.points.mapIndexed { i, p -> Dot(i / (s.points.size - 1f), p.value, if (month) HistoryPeriod.weekLabel(p) else f.format(Date(p.from))) }
}

@Composable
private fun PeriodView(state: InsightUiState, month: Boolean, morningsOnly: Boolean, now: Long, onOpen: (MeasurementSession) -> Unit, startOpen: HistoryMetric?, all: Boolean) = Column {
    val b = state.baseline
    val hrv = remember(state, month, morningsOnly) { HistoryPeriod.stats(state.sessions, HistoryMetric.HRV, month, morningsOnly, b, now) }
    ChartCard(HistoryPeriod.headline(hrv, month)) {
        if (hrv.average != null) {
            DotChart(dots(hrv, month), hrv.band, "HRV in ms", Modifier.padding(top = 8.dp), big = true)
            BandNote(hrv.band, b.isPersonal)
        } else Text("Take a reading, or keep automatic readings on, and your HRV is drawn here.", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(4.dp))
        if (morningsOnly && !hrv.mornings && hrv.average != null) Text("No morning readings here, so each ${if (month) "week" else "day"} is the middle of all its readings.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = 4.dp))
    }
    // A morning row is that reading: its word, and a tap opens it.
    fun morning(from: Long, to: Long) = if (month || !hrv.mornings) null else state.sessions.filter { it.timestamp in from until to && !it.isLowQuality && it.isMorning }.maxByOrNull { it.timestamp }
    if (all) AllActivityView(state, hrv, month, now) { p ->
        val s = morning(p.from, p.to)
        val st = s?.let { ReadingInsights.state(it, b) } ?: p.value?.let { HistoryPeriod.wordFor(it, hrv.band ?: PersonalNormal.TYPICAL) }
        st?.let { "${toneSymbol(it.tone)} ${it.title}" to stateColor(it) } to s?.let { { onOpen(it) } }
    }
    // Under All the day-by-day list takes the place of the mornings or weeks list.
    val rows = if (all) emptyList() else hrv.points.filter { it.value != null }.reversed()
    if (rows.isNotEmpty()) SectionHead(if (month) "Weeks" else if (hrv.mornings) "Mornings this week" else "Days this week")
    val dayName = SimpleDateFormat("EEE d MMM", Locale.getDefault())
    rows.forEachIndexed { i, p ->
        val s = if (month) null else state.sessions.filter { it.timestamp in p.from until p.to && !it.isLowQuality && it.isMorning }.maxByOrNull { it.timestamp }.takeIf { hrv.mornings }
        // A morning row is that reading, so it shows the reading's own word; an average is placed on the range.
        val st = s?.let { ReadingInsights.state(it, b) } ?: HistoryPeriod.wordFor(p.value!!, hrv.band ?: PersonalNormal.TYPICAL)
        HistoryRow(if (month) HistoryPeriod.weekLabel(p) else dayName.format(Date(p.from)), "${toneSymbol(st.tone)} ${st.title}", stateColor(st), HistoryMetric.HRV.show(p.value!!), i, rows.size, s?.let { { onOpen(it) } })
    }
    SectionHead("All charts")
    var open by rememberSaveable(month) { mutableStateOf(startOpen) }
    var effects by rememberSaveable { mutableStateOf(false) }
    val list = HistoryMetric.entries - HistoryMetric.HRV
    list.forEachIndexed { i, m ->
        val st = remember(state, month, morningsOnly, m) { HistoryPeriod.stats(state.sessions, m, month, morningsOnly, b, now) }
        val on = open == m
        ListRow(m.label, st.change, i, list.size + 1, onClick = { open = if (on) null else m }, value = st.average?.let(m::show) ?: "–", arrow = if (on) AppIcons.up else AppIcons.down,
            below = if (!on) null else ({
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                    if (st.average == null) Text("No clear readings in this time.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
                    else {
                        val from = st.points.first().from; val to = st.points.last().to
                        val since = if (m == HistoryMetric.SDNN && st.mornings) HistoryPeriod.longerSince(state.sessions, from, to) else null
                        DotChart(dots(st, month), st.band, m.label, mark = since?.let { s -> if (month) ((s - from).toFloat() / (to - from)) else (st.points.indexOfFirst { it.from == s } / (st.points.size - 1f)) })
                        Text(m.what + if (st.band != null) " Shaded: ${if (b.isPersonal) "your normal" else "typical adult range"}." else "", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                        since?.let { Text("From ${SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(it))} (dashed line) the morning reading is 3 minutes long instead of 2. A longer reading can give a slightly higher SDNN.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = 4.dp)) }
                    }
                }
            }))
    }
    ListRow("What raises or lowers your HRV", "From your tags", list.size, list.size + 1, onClick = { effects = !effects }, arrow = if (effects) AppIcons.up else AppIcons.down,
        below = if (!effects) null else ({ Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) { WhatMovesHrv(state) } }))
}

/** Effects of the user's tags, then what the app has learned from sleep, workouts and time of day. */
@Composable
private fun WhatMovesHrv(state: InsightUiState) {
    TagEffects(state.sessions)
    val learned = remember(state) { PersonalLearning.learn(state.sessions, state.sleep, state.workouts) }
    if (!learned.ready) { Text("Learning: ${learned.daysCollected} of ${PersonalLearning.MIN_DAYS} days collected.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = 8.dp)); return }
    (listOfNotNull(learned.outlook) + learned.insights).forEach { i ->
        Text(i.title, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp))
        Text(i.text, color = HealthColors.subtitleColor, fontSize = TypeScale.body)
    }
}

/** When, the word, the number. A row without [onClick] is only information. */
@Composable
internal fun HistoryRow(left: String, word: String, color: androidx.compose.ui.graphics.Color, value: String, i: Int, n: Int, onClick: (() -> Unit)?, leading: (@Composable () -> Unit)? = null) =
    Surface(shape = rowShape(i, n), color = HealthColors.row, modifier = Modifier.fillMaxWidth().padding(bottom = if (i < n - 1) 2.dp else 0.dp)) {
        Row((if (onClick != null) Modifier.clickableRow(onClick) else Modifier).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            leading?.invoke()
            Text(left, color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.widthIn(min = 92.dp).padding(end = 12.dp))
            Text(word, color = color, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(value, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp))
        }
    }
