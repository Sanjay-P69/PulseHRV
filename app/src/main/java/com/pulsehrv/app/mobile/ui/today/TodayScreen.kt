package com.pulsehrv.app.mobile.ui.today

import com.pulsehrv.app.mobile.fitify.FitifyStore
import com.pulsehrv.app.mobile.data.DailyData
import com.pulsehrv.app.mobile.data.DayEntry
import com.pulsehrv.app.mobile.data.DailyLog
import com.pulsehrv.app.mobile.data.DayGuide
import com.pulsehrv.app.mobile.data.DayNotes
import com.pulsehrv.app.mobile.data.EffortBook
import com.pulsehrv.app.mobile.insights.Days
import com.pulsehrv.app.mobile.insights.ExerciseQuestion
import com.pulsehrv.app.mobile.insights.LateSleep
import com.pulsehrv.app.mobile.insights.Ready
import com.pulsehrv.app.mobile.insights.ReadyCheck
import com.pulsehrv.app.mobile.ui.common.FullPage
import com.pulsehrv.app.mobile.ui.notes.HelpsDialog
import com.pulsehrv.app.mobile.ui.notes.NotesCard
import com.pulsehrv.app.mobile.ui.notes.NotesContent
import com.pulsehrv.app.mobile.ui.guide.GuideNow
import com.pulsehrv.app.mobile.ui.ready.ReadyCard
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsehrv.app.mobile.data.loadSleepReport
import kotlin.math.roundToInt
import com.pulsehrv.app.mobile.insights.NightShape
import com.pulsehrv.app.mobile.insights.nightSummary
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.data.isWatchCharging
import com.pulsehrv.app.mobile.ui.insight.DeletePicked
import com.pulsehrv.app.mobile.ui.reading.ReadingDetailDialog

/** What the line under the date says about the watch. */
data class WatchStatus(val connected: Boolean, val charging: Boolean, val onWrist: Boolean, val measuringSecondsLeft: Int?)

/** The Today tab. Draws [TodayViewModel]'s state; the watch and the measuring countdown come from the main screen. */
@Composable
fun TodayScreen(
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    packet: TelemetryPacket,
    isConnected: Boolean,
    isMeasuring: Boolean,
    remainingSeconds: Int,
    onStopMeasuring: () -> Unit,
    onDeleteSession: (MeasurementSession) -> Unit,
    onReconnect: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onStartPractice: (String) -> Unit,
    onOpenNight: () -> Unit = {},
    /** A reading to open now ("See the reading" after measuring). */
    openReading: String? = null, onReadingOpened: () -> Unit = {},
    setup: com.pulsehrv.app.mobile.data.Setup = com.pulsehrv.app.mobile.data.Setup(firstStartDone = true),
    viewModel: TodayViewModel = viewModel(factory = TodayViewModel.Factory)
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current // the PDF's Open / Share dialog needs the screen
    LaunchedEffect(Unit) { viewModel.onShown() }
    var openId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(openReading) { if (openReading != null) { openId = openReading; onReadingOpened() } }
    val night = state.nightSleep
    // Worked out as the sleep report does it, so the two never disagree.
    val gist by produceState<NightGist?>(null, night, state.allSessions, state.during) {
        value = night?.let {
            val today = ReadingTrends.dayStart(System.currentTimeMillis())
            val report = loadSleepReport(context, today, HealthConnectRepository.sleep.value)
            GuideNow.figures.update { it.copy(score = report?.score) }
            val summary = nightSummary(state.allSessions.filterNot { s -> s.id in state.during }, state.baseline, listOf(it), today)
            NightGist(report?.score?.total, report?.lowest, summary.avgRmssd?.roundToInt(), NightShape.wakeUps(it).size.takeIf { _ -> NightShape.hasStages(it) }, today)
        }
    }
    // Today's record: the answers come from the card, the measured values are added as they arrive.
    val log by remember { DailyLog.data(context) }.collectAsState()
    val dayKey = DailyLog.today()
    val workouts by HealthConnectRepository.workouts.collectAsState()
    val fitify by remember { FitifyStore(context).data }.collectAsState()
    LaunchedEffect(dayKey, gist, state, workouts, fitify) {
        // Just after midnight, or on coming back another day, the screen may still hold yesterday's figures.
        val start = ReadingTrends.dayStart(System.currentTimeMillis())
        if (state.day != start) return@LaunchedEffect
        val night = gist?.takeIf { it.day == start }
        val exercise = DailyData.exerciseMinutes(workouts.filter { it.start >= start }.map { it.start to it.end } +
            fitify.workouts.filter { it.start >= start }.map { it.start to it.start + it.minutes * 60_000L })
        DailyLog.change(context) {
            it.fill(DayEntry(dayKey, sleepScore = night?.score, sleepMin = state.summary.asleepMin, restingHr = night?.heart,
                morningHrv = state.summary.morning?.reading?.rmssdStandard?.roundToInt(), exerciseMin = exercise.takeIf { m -> m > 0 },
                breathingMin = (state.practices.sumOf { p -> p.durationSec } / 60).takeIf { m -> m > 0 }))
        }
    }
    fun answer(how: (DayEntry) -> DayEntry) = DailyLog.change(context) { it.put(how(it.day(dayKey))) }
    val sleep by HealthConnectRepository.sleep.collectAsState()
    val today = state.day.takeIf { it > 0L } ?: Days.startOf(System.currentTimeMillis())
    // Kept with its day: just after midnight the last answer must not be taken for the new day's.
    val readyInput by produceState<Pair<Long, ReadyCheck.Input>?>(null, state, sleep, workouts, fitify, setup) {
        value = withContext(Dispatchers.Default) {
            today to DayGuide.readyInput(state.allSessions.filterNot { it.id in state.during }, state.baseline, sleep, EffortBook.of(context, fitify.workouts), today, setup.hasWatch, setup.workouts)
        }
    }
    val yesterdayKey = Days.key(Days.plus(today, -1))
    val ready = readyInput?.takeIf { it.first == today }?.second?.let { ReadyCheck.of(it.copy(unwell = DayNotes.UNWELL in log.day(Days.key(today)).notes.orEmpty())) }
    LaunchedEffect(ready, today) { (ready as? Ready.Verdict)?.let { v -> DailyLog.change(context) { it.fill(DayEntry(Days.key(today), ready = v.level.ordinal)) } } }
    val late = remember(sleep, today) { LateSleep.of(sleep, today) }
    LaunchedEffect(ready) { GuideNow.figures.update { it.copy(ready = ready) } }
    LaunchedEffect(today, state.allSessions.size, sleep, setup.hasWatch) {
        if (setup.hasWatch) withContext(Dispatchers.Default) {
            val c = DayGuide.compare(state.allSessions.filterNot { it.id in state.during }, state.baseline, sleep, EffortBook.of(context, fitify.workouts), today)
            GuideNow.figures.update { it.copy(compare = c) }
        }
    }
    // Today's exercise, for the question about it. The clock is looked at once a minute, so the question goes in time.
    val clock by produceState(System.currentTimeMillis()) { while (true) { value = System.currentTimeMillis(); kotlinx.coroutines.delay(60_000) } }
    val exercised = remember(workouts, fitify, today, setup.workouts) { if (setup.workouts) EffortBook.of(context, fitify.workouts).spans(today) else emptyList() }
    var page by remember { mutableStateOf<GuidePage?>(null) }
    TodayContent(
        state = state, gist = gist, day = log.day(dayKey),
        exercise = ExerciseQuestion.of(exercised, today, clock, log.day(dayKey).effort),
        onFeel = { v -> answer { it.copy(feel = v) } }, onEffort = { v -> answer { it.copy(effort = v) } },
        watch = WatchStatus(isConnected, packet.isWatchCharging, packet.isOnBody, remainingSeconds.takeIf { isMeasuring }),
        modifier = modifier, listState = listState,
        onOpenReading = { openId = it.id },
        onDeleteReadings = viewModel::deleteReadings,
        onStopMeasuring = onStopMeasuring, onReconnect = onReconnect, onOpenSettings = onOpenSettings, onOpenHistory = onOpenHistory, onOpenNight = onOpenNight,
        onStartPractice = onStartPractice, onNextStepHandled = viewModel::nextStepHandled,
        foot = { if (setup.workouts) com.pulsehrv.app.mobile.ui.fitify.TodayWorkouts() },
        showWatch = setup.hasWatch,
        ready = ready,
        notes = {
            NotesCard(log.day(yesterdayKey), log.day(Days.key(today)), late, { how -> DailyLog.change(context) { it.put(how(it.day(yesterdayKey))) } },
                { how -> DailyLog.change(context) { it.put(how(it.day(Days.key(today)))) } }, onMore = { page = GuidePage.NOTES }, modifier = Modifier.padding(horizontal = Space.l, vertical = Space.s))
        },
        battery = setup.lowBattery?.takeIf { setup.hasWatch && System.currentTimeMillis() - setup.lowBatteryAt < 12 * 3_600_000L && !packet.isWatchCharging }
    )
    if (page != null) FullPage("Notes", { page = null }) {
        NotesContent(log, today, { d -> LateSleep.of(sleep, Days.plus(d, 1)) }, { key, how -> DailyLog.change(context) { it.put(how(it.day(key))) } }, onHelps = { page = GuidePage.HELPS })
    }
    if (page == GuidePage.HELPS) HelpsDialog { page = GuidePage.NOTES }
    // Looked up by id, so a deleted or recalculated reading is never shown stale.
    state.allSessions.firstOrNull { it.id == openId }?.let { s ->
        ReadingDetailDialog(s, state.baseline, backTo = "Today", onViewPdf = { viewModel.viewReadingPdf(context, s) }, onDownloadPdf = { viewModel.shareReadingPdf(context, s) },
            onDelete = { openId = null; onDeleteSession(s) }, onClose = { openId = null }, duringBreathing = s.id in state.during)
    }
}

/** The pages behind the notes card; What helps you lies over the notes. */
private enum class GuidePage { NOTES, HELPS }

/** Without an answer the card is there in the morning only, from 5 AM to noon. */
internal fun showReady(r: Ready?, hour: Int): Boolean = when (r) { null -> false; is Ready.Verdict -> true; else -> hour in 5..11 }

/** The screen without its ViewModel, so it can be drawn with sample readings in the screenshot tests. */
@Composable
fun TodayContent(
    state: TodayUiState,
    watch: WatchStatus,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    now: Long = System.currentTimeMillis(),
    onOpenReading: (MeasurementSession) -> Unit = {},
    onDeleteReadings: (Set<String>) -> Unit = {},
    onStopMeasuring: () -> Unit = {},
    onReconnect: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onStartPractice: (String) -> Unit = {},
    onNextStepHandled: (readingId: String) -> Unit = {},
    onOpenNight: () -> Unit = {},
    /** Fitify workouts in the app. */
    foot: @Composable () -> Unit = {},
    /** False when no watch is set up: no watch symbol. */
    showWatch: Boolean = true,
    /** The watch's battery when the evening check found it low; a card until it charges. */
    battery: Int? = null,
    /** Last night's score, lowest heart, HRV and wake-ups. */
    gist: NightGist? = null,
    /** Today's record with the user's own answers; null = no card. */
    day: DayEntry? = null,
    exercise: ExerciseQuestion.Show = ExerciseQuestion.Show.NOTHING,
    onFeel: (Int?) -> Unit = {},
    onEffort: (Int?) -> Unit = {},
    /** This morning's "Ready for exercise?"; null while it is worked out. */
    ready: Ready? = null,
    /** "Anything different yesterday?" */
    notes: @Composable () -> Unit = {}
) {
    val t = state.summary
    val low = t.lowReading
    // Seen, then scrolled past the top without a tap: hide it until a new reading is below normal.
    if (low != null) {
        val nextKey = "next-${low.id}"
        LaunchedEffect(nextKey) {
            var seen = false
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.map { it.key } }.collect { keys ->
                if (nextKey in keys) seen = true
                else if (seen && "readings" in keys) onNextStepHandled(low.id)
            }
        }
    }
    // A practice still going (it runs on with the screen off) is listed before it is saved.
    val running = BreathingSession.run.collectAsState().value?.takeIf { !it.finished && !it.discarded }
    // Readings marked for deleting; null when not selecting.
    var picked by remember { mutableStateOf<Set<String>?>(null) }
    var sure by remember { mutableStateOf(false) }
    // A reading arriving while selecting keeps the ticks; ticks on readings that are gone drop out.
    val ids = t.readings.map { it.id }
    LaunchedEffect(ids) { picked = picked?.intersect(ids.toSet()) }
    if (sure && picked.isNullOrEmpty()) sure = false
    BackHandler(picked != null) { picked = null } // Back leaves Select first
    LazyColumn(state = listState, modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 128.dp)) {
        item(key = "header") { TodayHeader(now, watch, onStopMeasuring, onReconnect, onOpenSettings, showWatch) }
        if (battery != null) item(key = "battery") { BatteryCard(battery) }
        // Before any reading was ever taken the main card explains how to begin; more cards would only distract.
        if (t.main != null && showReady(ready, java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).hour)) item(key = "ready") { ReadyCard(ready!!, Modifier.padding(horizontal = Space.l, vertical = Space.s)) }
        if (t.main != null) item(key = "notes") { notes() }
        if (day != null) item(key = "day") { DayCheckCard(day, exercise, onFeel, onEffort) }
        item(key = "main") { MainResultCard(state, now, onOpenReading, onOpenNight, gist) }
        if (low != null) item(key = "next-${low.id}") {
            NextStepCard(state.allSessions, now) { id -> onNextStepHandled(low.id); onStartPractice(id) }
        }
        item(key = "readings") {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = Space.s), verticalAlignment = Alignment.CenterVertically) {
                Heading("Today's readings", Modifier.weight(1f))
                if (t.readings.isNotEmpty()) TextButton(onClick = { picked = if (picked == null) emptySet() else null }) {
                    Text(if (picked == null) "Select" else "Done", color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                }
                TextButton(onClick = onOpenHistory) { Text("History", color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium) }
            }
            ReadingRows(t.readings, state.baseline, onOpenReading, t.afterWorkout, state.during, picked) { picked = it }
            picked?.let { p -> Column(Modifier.padding(horizontal = Space.l)) { DeletePicked(p, sure, { sure = it }) { picked = null; onDeleteReadings(p) } } }
            NotTakenRow(t.notTaken)
        }
        if (state.practices.isNotEmpty() || running != null) item(key = "breathing") { TodayBreathing(state.practices, state.allSessions, onOpenHistory, running) }
        // Sleep is in the main card once there is one.
        val line = sleepAndWalk(t.asleepMin.takeIf { t.main == null }, t.walkedMin)
        if (line != null) item(key = "sleep") {
            RowSurface(Modifier.padding(start = Space.l, end = Space.l, top = Space.m)) {
                Text(line, color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(horizontal = Space.l, vertical = 14.dp))
            }
        }
        item(key = "foot") { foot() }
        item(key = "progress") {
            Heading("Progress of the day", Modifier.padding(start = 20.dp, top = Space.xl, bottom = Space.s))
            DayProgressCard(t.readings.filterNot { it.id in state.during }, state.baseline)
        }
    }
}

/** "Slept 7 h 05 m, walked 32 min"; null when neither is known. */
internal fun sleepAndWalk(asleepMin: Long?, walkedMin: Long?): String? {
    val sleep = asleepMin?.let { "slept ${it / 60} h ${"%02d".format(it % 60)} m" }
    val walk = walkedMin?.let { "walked $it min" }
    return listOfNotNull(sleep, walk).takeIf { it.isNotEmpty() }?.joinToString(", ")?.replaceFirstChar { it.uppercase() }
}

@Composable
internal fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = modifier.semantics { heading() })
