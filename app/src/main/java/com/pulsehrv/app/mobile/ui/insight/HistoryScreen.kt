package com.pulsehrv.app.mobile.ui.insight

import com.pulsehrv.app.mobile.strap.ReadingSource
import com.pulsehrv.app.mobile.ui.common.SourceChips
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
import com.pulsehrv.app.mobile.ui.common.*
import com.pulsehrv.app.mobile.ui.reading.ReadingDetailDialog

enum class HistoryView(val label: String) { DAY("Day"), WEEK("Week"), MONTH("Month") }

/** The History tab: Day, Week and Month, a drop-down for what to see (sleep among them), and one PDF button. */
@Composable
fun HistoryScreen(modifier: Modifier = Modifier, packet: TelemetryPacket, onDeleteSession: (MeasurementSession) -> Unit,
    /** The tab the user is on; each time it becomes this one, today is chosen (owner, 26 Dec 2026). */ active: Boolean = true,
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
    var source by rememberSaveable { mutableStateOf(ReadingSource.BOTH) }
    LaunchedEffect(active) { if (active && !openNight) { view = HistoryView.DAY; day = today; kind = HistoryKind.ALL; source = ReadingSource.BOTH } }
    // After midnight the page moves on only if it was showing the day that has just ended.
    var shownToday by rememberSaveable { mutableLongStateOf(today) }
    LaunchedEffect(today) { if (day == shownToday) day = today; shownToday = today }
    LaunchedEffect(openNight) { if (openNight) { view = HistoryView.DAY; kind = HistoryKind.SLEEP; day = today; onNightOpened() } }
    var openId by remember { mutableStateOf<String?>(null) }
    val everything by com.pulsehrv.app.mobile.MeasurementHistoryRepository.allSessions.collectAsState()
    val hasStrap = remember(everything) { everything.any(ReadingSource::isStrap) }
    // The filter changes what is looked at, never what counts.
    val filtered = remember(state, everything, source, kind) {
        if (source == ReadingSource.BOTH || !hasStrap || !kind.showsHrv) state else {
            val keep = if (source == ReadingSource.STRAP) ReadingSource::isStrap else ReadingSource::isWatch
            InsightUiState.of(everything.filter(keep), state.skips, state.sleep, state.workouts, com.pulsehrv.app.mobile.pranayama.PracticeStore(context).data.value.history).copy(baseline = state.baseline)
        }
    }
    HistoryContent(
        filtered, view, day, chartSettings.chartsMorningOnly, now, modifier, onView = { view = it }, onDay = { day = it }, onOpen = { openId = it.id },
        onDelete = viewModel::deleteReadings, kind = kind, onKind = { kind = it },
        source = source.takeIf { hasStrap }, onSource = { source = it },
        onPdf = {
            if (kind == HistoryKind.SLEEP) viewModel.shareNightPdf(context, nightSummary(state, day))
            else when (view) {
                HistoryView.DAY -> viewModel.shareDayPdf(context, insightDay(state, day, night = false), packet)
                HistoryView.WEEK -> viewModel.sharePeriodPdf(context, 7)
                HistoryView.MONTH -> viewModel.sharePeriodPdf(context, 30)
            }
        }
    )
    filtered.listed.firstOrNull { it.id == openId }?.let { s ->
        ReadingDetailDialog(s, state.baseline, backTo = "History", onViewPdf = { viewModel.viewReadingPdf(context, s) }, onDownloadPdf = { viewModel.shareReadingPdf(context, s) },
            onDelete = { openId = null; onDeleteSession(s) }, onClose = { openId = null }, duringBreathing = s in state.during)
    }
}

@Composable
internal fun HistoryContent(
    state: InsightUiState, view: HistoryView, day: Long, morningsOnly: Boolean, now: Long, modifier: Modifier = Modifier,
    onView: (HistoryView) -> Unit = {}, onDay: (Long) -> Unit = {}, onOpen: (MeasurementSession) -> Unit = {}, onDelete: (Set<String>) -> Unit = {}, onPdf: () -> Unit = {},
    startOpen: HistoryMetric? = null, kind: HistoryKind = HistoryKind.ALL, onKind: (HistoryKind) -> Unit = {},
    source: ReadingSource? = null, onSource: (ReadingSource) -> Unit = {}
) {
    val has = state.listed.isNotEmpty()
    // Day, Week and Month lie side by side: a swipe moves between them; from Day a swipe right goes back to Breathe.
    val pager = androidx.compose.foundation.pager.rememberPagerState(view.ordinal) { HistoryView.entries.size }
    LaunchedEffect(view) { if (pager.currentPage != view.ordinal) pager.animateScrollToPage(view.ordinal) }
    val hv = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(pager.settledPage) { if (pager.settledPage != view.ordinal) { Haptics.tick(hv); onView(HistoryView.entries[pager.settledPage]) } }
    // The sleep report opened from a card on Day is a step inside History: Back returns to that day.
    var sleepFrom by rememberSaveable { mutableStateOf<HistoryKind?>(null) }
    val inSleepFromCard = kind == HistoryKind.SLEEP && sleepFrom != null
    val backToDay = { onKind(sleepFrom ?: HistoryKind.ALL); sleepFrom = null; onView(HistoryView.DAY) }
    androidx.activity.compose.BackHandler(enabled = inSleepFromCard, onBack = backToDay)
    Column(modifier.fillMaxSize()) {
        // Everything that stays put is on one line, so the page below has the room (owner, 26 Dec 2026).
        Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val wide = androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.15f
                TopChoice(HistoryKind.entries.map { it to it.label }, kind, { sleepFrom = null; onKind(it) }, "History shows", before = if (wide) "History: " else "")
                Spacer(Modifier.weight(1f))
                TopChoice(HistoryView.entries.map { it to it.label }, HistoryView.entries[pager.targetPage], onView, "Time shown", filled = true)
                if (kind.showsHrv || kind == HistoryKind.SLEEP && view == HistoryView.DAY) IconButton(onClick = onPdf, enabled = has, modifier = Modifier.size(48.dp)) {
                    Icon(AppIcons.pdf, "PDF report", tint = if (has) HealthColors.teal else HealthColors.subtitleColor, modifier = Modifier.size(24.dp))
                }
            }
            if (source != null && kind.showsHrv) {
                SourceChips(source, onSource)
                if (source != ReadingSource.BOTH) Text("For looking only. The PDF uses your counted readings.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            }
            if (inSleepFromCard) TextButton(onClick = backToDay, modifier = Modifier.heightIn(min = 48.dp)) { Text("‹ Back to the day", color = HealthColors.teal, fontSize = TypeScale.body) }
        }
        androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.weight(1f), verticalAlignment = Alignment.Top, key = { it }) { page ->
            // The sleep report has its own scroll position: it opens at its top, and Back finds the day where it was left.
            val dayList = androidx.compose.foundation.lazy.rememberLazyListState()
            val sleepList = remember(kind == HistoryKind.SLEEP) { androidx.compose.foundation.lazy.LazyListState() }
            LazyColumn(Modifier.fillMaxSize(), state = if (kind == HistoryKind.SLEEP) sleepList else dayList, contentPadding = PaddingValues(bottom = 128.dp)) {
                val side = Modifier.padding(horizontal = 16.dp) // the day view's boxes keep their own margins
                val v = HistoryView.entries[page]
                when {
                    kind == HistoryKind.SLEEP && v == HistoryView.DAY -> item { Column(side) { DayPicker(state, day, now, onDay, night = true); NightView(state, day, onOpen, onDelete) } }
                    kind == HistoryKind.SLEEP -> item { Column(side) { SleepPeriodView(state, v == HistoryView.MONTH, now) } }
                    v == HistoryView.DAY -> item {
                        Column(side) { HistoryCalendar(state, day, now, onDay) }
                        DayCardList(state, day, now, kind, onOpen, onDelete, source ?: ReadingSource.BOTH) { sleepFrom = kind; onKind(HistoryKind.SLEEP) }
                    }
                    !kind.showsHrv -> item { Column(side) { ActivityView(state, kind, v == HistoryView.MONTH, now) } }
                    else -> item { Column(side) { PeriodView(state, v == HistoryView.MONTH, morningsOnly, now, onOpen, startOpen, all = kind == HistoryKind.ALL) } }
                }
            }
        }
    }
}
@Composable
internal fun ChartCard(headline: String, content: @Composable ColumnScope.() -> Unit) =
    Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(headline, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp))
            content()
        }
    }

/** When, the word, the number. A row without [onClick] is only information. */
@Composable
internal fun HistoryRow(left: String, word: String, color: androidx.compose.ui.graphics.Color, value: String, i: Int, n: Int, onClick: (() -> Unit)?, leading: (@Composable () -> Unit)? = null, sub: String? = null) =
    Surface(shape = rowShape(i, n), color = HealthColors.row, modifier = Modifier.fillMaxWidth().padding(bottom = if (i < n - 1) 2.dp else 0.dp)) {
        Row((if (onClick != null) Modifier.clickableRow(onClick) else Modifier).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            leading?.invoke()
            Text(left, color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.widthIn(min = 92.dp).padding(end = 12.dp))
            Column(Modifier.weight(1f)) {
                Text(word, color = color, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                sub?.let { Text(it, color = HealthColors.subtitleColor, fontSize = TypeScale.caption) }
            }
            Text(value, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp))
        }
    }
