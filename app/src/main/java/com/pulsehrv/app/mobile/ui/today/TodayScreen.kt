package com.pulsehrv.app.mobile.ui.today

import com.pulsehrv.app.mobile.ui.common.asPoint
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
import com.pulsehrv.app.mobile.insights.TodayLayout
import androidx.compose.runtime.saveable.rememberSaveable
import com.pulsehrv.app.mobile.ui.common.FullPage
import com.pulsehrv.app.mobile.ui.notes.HelpsDialog
import com.pulsehrv.app.mobile.ui.notes.rememberHelps
import com.pulsehrv.app.mobile.ui.notes.NotesCard
import com.pulsehrv.app.mobile.ui.notes.NotesContent
import com.pulsehrv.app.mobile.ui.guide.GuideNow
import com.pulsehrv.app.mobile.ui.ready.ReadyCard
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.roundToInt
import com.pulsehrv.app.mobile.insights.Movement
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
    onStrapSetUp: () -> Unit = {},
    /** A reading to open now ("See the reading" after measuring). */
    openReading: String? = null, onReadingOpened: () -> Unit = {},
    setup: com.pulsehrv.app.mobile.data.Setup = com.pulsehrv.app.mobile.data.Setup(firstStartDone = true),
    viewModel: TodayViewModel = viewModel(factory = TodayViewModel.Factory)
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current // the PDF's Open / Share dialog needs the screen
    // Read again while Today is in front, so a workout or sleep that syncs late moves the screen by itself.
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) { while (true) { viewModel.onShown(); kotlinx.coroutines.delay(60_000) } } }
    var openId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(openReading) { if (openReading != null) { openId = openReading; onReadingOpened() } }
    val night = state.nightSleep
    val gist = rememberNightGist(ReadingTrends.dayStart(TodayLayout.pageTime(System.currentTimeMillis())), night, state.allSessions, state.during, state.baseline) { score -> GuideNow.figures.update { it.copy(score = score) } }
    // Today's record: the answers come from the card, the measured values are added as they arrive.
    val log by remember { DailyLog.data(context) }.collectAsState()
    val dayKey = Days.key(Days.startOf(TodayLayout.pageTime(System.currentTimeMillis())))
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
    val today = state.day.takeIf { it > 0L } ?: Days.startOf(TodayLayout.pageTime(System.currentTimeMillis()))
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
    val strapRun by com.pulsehrv.app.mobile.strap.StrapExerciseService.run.collectAsState()
    val strapDone = remember(today, strapRun.done) { com.pulsehrv.app.mobile.strap.StrapExercises.read(context) }
    val strapStarts = strapDone.map { it.start }
    // Once exercised, the report takes the place of "Ready for exercise?" until the next morning (owner, 29 Dec 2026).
    val done = com.pulsehrv.app.mobile.insights.ExerciseReport.has(today, setup.workouts, fitify.workouts.map { it.start },
        workouts.map { it.source to it.start }, setup.apps.map { it.pkg }.toSet(), strapStarts)
    // The How PulseHRV works page shows the same answer as Today: none once exercised.
    LaunchedEffect(ready, done) { GuideNow.figures.update { it.copy(ready = ready.takeUnless { r -> done && r is Ready.Verdict }) } }
    val arrived by com.pulsehrv.app.mobile.data.Received.changes.collectAsState()
    val pulled by com.pulsehrv.app.mobile.data.Refresh.tick.collectAsState()
    val updated = remember(arrived, clock) { com.pulsehrv.app.mobile.data.Received.line(com.pulsehrv.app.mobile.data.Received.all(context), System.currentTimeMillis()) }
    // Asked again every five minutes while Today is open.
    val moved by produceState<Movement.Day?>(null, today, state.allSessions.size, clock / 300_000L, pulled) { value = HealthConnectRepository.movement(context, today, System.currentTimeMillis(), walks = false) }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(isRefreshing = refreshing, modifier = modifier, onRefresh = {
        refreshing = true
        if (setup.hasWatch && !isConnected) onReconnect()
        scope.launch {
            try { kotlinx.coroutines.coroutineScope { launch { kotlinx.coroutines.delay(600) }; com.pulsehrv.app.mobile.data.Refresh.all(context) } }
            finally { refreshing = false }
        }
    }) {
    TodayContent(
        state = state, gist = gist, day = log.day(dayKey),
        exercise = ExerciseQuestion.of(exercised, today, clock, log.day(dayKey).effort),
        onFeel = { v -> answer { it.copy(feel = v) } }, onEffort = { v -> answer { it.copy(effort = v) } },
        watch = WatchStatus(isConnected, packet.isWatchCharging, packet.isOnBody, remainingSeconds.takeIf { isMeasuring }),
        listState = listState,
        onOpenReading = { openId = it.id },
        onDeleteReadings = viewModel::deleteReadings,
        onStopMeasuring = onStopMeasuring, onReconnect = onReconnect, onOpenSettings = onOpenSettings, onOpenHistory = onOpenHistory, onOpenNight = onOpenNight,
        onStartPractice = onStartPractice, onNextStepHandled = viewModel::nextStepHandled,
        heart = if (!setup.hasWatch) null else ({
            Box(Modifier.padding(horizontal = Space.l, vertical = Space.s)) {
                com.pulsehrv.app.mobile.ui.insight.DayHeart(state.allSessions, sleep, workouts, state.skips, state.baseline, today, clock)
            }
        }),
        report = if (!done) null else ({
            Column {
                if (setup.workouts) com.pulsehrv.app.mobile.ui.fitify.TodayWorkouts(now = today)
                com.pulsehrv.app.mobile.ui.common.StrapExerciseCard(today)
                com.pulsehrv.app.mobile.ui.workout.ExerciseGraphs(today)
            }
        }),
        updated = updated,
        activeMin = DailyData.exerciseMinutes(workouts.filter { it.start >= today }.map { it.start to it.end } +
            strapDone.filter { it.start >= today }.map { it.start to it.end } +
            fitify.workouts.filter { it.start >= today }.map { it.start to it.start + it.minutes * 60_000L }).takeIf { it > 0 }?.toInt(),
        showWatch = setup.hasWatch,
        now = clock, ready = (ready as? Ready.Verdict)?.takeIf { !done }, movement = moved, strap = rememberStrapShown(), hasWatch = setup.hasWatch, onStrapSetUp = onStrapSetUp,
        notes = {
            NotesCard(log.day(yesterdayKey), log.day(Days.key(today)), late, { how -> DailyLog.change(context) { it.put(how(it.day(yesterdayKey))) } },
                { how -> DailyLog.change(context) { it.put(how(it.day(Days.key(today)))) } }, onMore = { page = GuidePage.NOTES }, onOpen = {}, modifier = Modifier.padding(horizontal = Space.l, vertical = Space.s))
        },
        battery = setup.lowBattery?.takeIf { setup.hasWatch && System.currentTimeMillis() - setup.lowBatteryAt < 12 * 3_600_000L && !packet.isWatchCharging }
    )
    }
    if (page != null) FullPage("Notes", { page = null }) {
        val helps = rememberHelps()?.hasResult == true
        NotesContent(log, today, { d -> LateSleep.of(sleep, Days.plus(d, 1)) }, { key, how -> DailyLog.change(context) { it.put(how(it.day(key))) } }, onHelps = if (helps) ({ page = GuidePage.HELPS }) else null)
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
    /** Today's exercise, in the exercise box; null on a day without any. */
    report: (@Composable () -> Unit)? = null,
    /** "Updated: Watch 7:42 PM"; null when nothing came today. */
    updated: String? = null,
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
    /** "Ready for exercise?"; null = no answer (still learning, or too few readings), so nothing is shown. */
    ready: Ready.Verdict? = null,
    /** Today's steps and floors. */
    movement: Movement.Day? = null,
    /** "Anything different yesterday?" */
    notes: @Composable () -> Unit = {},
    strap: StrapShown? = null,
    hasWatch: Boolean = true,
    onStrapSetUp: () -> Unit = {},
    /** The day's heart rate graph; null without a watch. */
    heart: (@Composable () -> Unit)? = null,
    /** Today's exercise in minutes; null when none. */
    activeMin: Int? = null
) {
    val t = state.summary
    val context = androidx.compose.ui.platform.LocalContext.current
    val strapChanged by com.pulsehrv.app.mobile.strap.StrapBeats.changes.collectAsState()
    val strapHeard by androidx.compose.runtime.produceState(false, strapChanged, activeMin, state.day) {
        value = activeMin != null && kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.pulsehrv.app.mobile.strap.StrapHeart.exercises(context).any { it.end > state.day } }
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
    var editing by remember(day?.date) { mutableStateOf(false) }
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    val graph = rememberSaveable { mutableIntStateOf(0) }
    var bothGraphs by rememberSaveable { mutableStateOf(false) } // set when the day page is opened by "Both graphs"
    // Boxes and "More" the user has opened or closed by hand; the rest follow the hour.
    val today = state.day.takeIf { it > 0L } ?: Days.startOf(TodayLayout.pageTime(now))
    val hour = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).hour
    val part = TodayLayout.part(hour)
    val order = TodayLayout.page(hour, report != null)
    var opened by rememberSaveable(today, order) { mutableStateOf(listOf<String>()) }
    // A breathing suggestion that was opened goes once Today is left, not while it is being looked at.
    var seenLow by rememberSaveable { mutableStateOf<String?>(null) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val handle by rememberUpdatedState(onNextStepHandled)
    val closeSeen by rememberUpdatedState({ opened = opened - TodayLayout.Box.BREATHING.name })
    DisposableEffect(owner) {
        // Closed again too, so the next low reading starts as one line.
        fun leave() { seenLow?.let { handle(it); closeSeen() }; seenLow = null }
        val watcher = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) leave() }
        owner.lifecycle.addObserver(watcher)
        onDispose { owner.lifecycle.removeObserver(watcher); leave() }
    }
    val counted = t.readings.filterNot { it.id in state.during }
    val latest = counted.firstOrNull()
    val usual = com.pulsehrv.app.mobile.ui.common.rememberHourAverages(state.allSessions, state.during)
    // Low for the hour; with too little history, under the normal range. Right after exercise it is expected.
    val isLow = latest != null && latest.id !in t.afterWorkout &&
        (usual.at(latest.timestamp).d7?.let { TodayLayout.low(latest.rmssdStandard.roundToInt(), it) } ?: (state.baseline.referenceFor(latest).range.place(latest.rmssdStandard) == com.pulsehrv.app.mobile.PersonalNormal.Place.BELOW))
    val busy = latest != null && ReadingInsights.state(latest, state.baseline).let { it == ReadingInsights.State.BUSY || it == ReadingInsights.State.STRAINED }

    val recorded = com.pulsehrv.app.mobile.ui.common.strapRecordings(today)
    val points = remember(recorded) { recorded.mapNotNull { it.asPoint() } }
    val history = remember(state.allSessions, state.during) { state.allSessions.filterNot { it.id in state.during } }
    val dayPoints = (counted + points).distinctBy { it.id }.count { !it.isLowQuality && it.rmssdStandard > 0f }
    fun flip(key: String) {
        opened = if (key in opened) opened - key else opened + key
        if (key == TodayLayout.Box.BREATHING.name) seenLow = latest?.id
    }
    val advice = ready?.takeIf { report == null && TodayLayout.adviceTime(hour) }

    val mine = com.pulsehrv.app.mobile.ui.common.todayRows(androidx.compose.ui.platform.LocalContext.current, com.pulsehrv.app.mobile.insights.TodayCustom.slot(order, hour))
    // Today's list of readings, on the page or on Today when the owner has set it open.
    val readings: @Composable () -> Unit = {
        BoxCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Heading("Today's readings", Modifier.weight(1f, fill = false))
                    NotTakenMark(t.notTaken)
                }
                if (t.readings.isNotEmpty()) TextButton(onClick = { picked = if (picked == null) emptySet() else null }, contentPadding = PaddingValues(horizontal = Space.s)) {
                    Text(if (picked == null) "Select" else "Done", color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                }
                TextButton(onClick = { sheet = null; picked = null; onOpenHistory() }, contentPadding = PaddingValues(horizontal = Space.s)) { Text("History", color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium) }
            }
            ReadingTable(t.readings, state.baseline, usual, onOpenReading, t.afterWorkout, state.during, picked, keyBehindMark = true, onPick = { picked = it }, recordings = points)
            picked?.let { p -> DeletePicked(p, sure, { sure = it }) { ids -> picked = null; onDeleteReadings(ids) } }
        }
    }
    LazyColumn(state = listState, modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 128.dp)) {
        item(key = "header") { TodayHeader(TodayLayout.pageTime(now), watch, onStopMeasuring, onReconnect, onOpenSettings, showWatch, strap, onStrapSetUp) }
        if (battery != null) item(key = "battery") { BatteryCard(battery) }
        if (t.main != null) item(key = "headline") { Headline(TodayLayout.greeting(hour), TodayLayout.headline(part, isLow, busy, ready?.level?.ordinal, readToday = latest != null)) }
        if (part == TodayLayout.Part.NIGHT && strap != null) item(key = "strap-night") {
            val on = com.pulsehrv.app.mobile.ui.common.strapRecordingNight()
            Text(if (on) "The strap is recording your night." else "Wear the strap tonight for the night record.", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(horizontal = 20.dp))
        }
        // Before any reading was ever taken the main card explains how to begin; more boxes would only distract.
        val due = TodayLayout.of(order, isLow && latest?.id != state.handledLow).filter { t.main != null || when (it.box) {
            TodayLayout.Box.LATEST, TodayLayout.Box.EXERCISE -> true
            TodayLayout.Box.RECOVERY -> t.night != null
            TodayLayout.Box.READINGS -> t.notTaken.isNotEmpty()
            TodayLayout.Box.BREATHING -> state.practices.isNotEmpty()
            else -> false
        } }
        val places = com.pulsehrv.app.mobile.insights.TodayCustom.apply(due, mine)
        // The reading leads; what to do next stands under the tiles, whatever the order of the rest.
        item(key = "main") { MainResultCard(state, now, onOpenReading) }
        if (t.main != null) item(key = "tiles") {
            SummaryTiles(listOf(
                Tile(gist?.score?.toString() ?: t.asleepMin?.let { "${it / 60}h ${"%02d".format(it % 60)}" } ?: "\u2013", if (gist?.score != null) "Sleep score" else "Slept", onOpenNight, strap = gist?.strap == true),
                Tile(activeMin?.toString() ?: "\u2013", "Exercise min", { sheet = "EXERCISE" }, strap = strapHeard),
                Tile("${state.practices.sumOf { it.durationSec } / 60}", "Breathing min", { sheet = "PRACTICE" })
            ))
        }
        val next = places.filter { it.box == TodayLayout.Box.BREATHING || it.box == TodayLayout.Box.EXERCISE && advice != null }
        val asks = day != null && (editing || exercise == ExerciseQuestion.Show.QUESTION || day.feel == null && part == TodayLayout.Part.MORNING)
        if (next.isNotEmpty() || asks) item(key = "next-head") { Heading("Next for you", Modifier.padding(start = 20.dp, top = Space.l)) }
        next.forEach { place ->
            if (place.box == TodayLayout.Box.EXERCISE) {
                val open = TodayLayout.isOpen(place, opened)
                if (!place.open) item(key = "fold-advice") { FoldRow("Ready for exercise?", "", open) { flip(place.box.name) } }
                if (open) item(key = "advice") { Box(Modifier.padding(horizontal = Space.l, vertical = Space.s)) { ReadyCard(advice!!) } }
            } else {
                val open = TodayLayout.isOpen(place, opened)
                if (!place.open) item(key = "fold-breathe") { FoldRow("A few slow breaths", "Low reading", open) { flip(place.box.name) } }
                if (open) item(key = "box-breathe") {
                    NextStepCard(state.allSessions, now, isLow) { id -> latest?.let { onNextStepHandled(it.id) }; onStartPractice(id) }
                }
            }
        }
        if (asks) item(key = "ask") { DayCheckCard(day!!, exercise, onFeel, onEffort, editing) { editing = it } }

        places.forEach { place ->
            val name = place.box.name
            fun row(title: String, summary: String) = item(key = "row-$name") { OpenRow(title, summary) { sheet = name } }
            when (place.box) {
                TodayLayout.Box.LATEST -> Unit
                // The advice is above; the report is behind its tile.
                TodayLayout.Box.EXERCISE -> row("Exercise and fitness", activeMin?.let { "$it min today" } ?: "None yet today")
                TodayLayout.Box.BREATHING -> Unit
                TodayLayout.Box.PROGRESS -> if (dayPoints >= 2) {
                    if (place.open) item(key = "box-$name") {
                        Column {
                            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = Space.l, top = Space.l, bottom = Space.s), verticalAlignment = Alignment.CenterVertically) {
                                Heading("Your day", Modifier.weight(1f))
                                Mark("About the graph") { DayProgressKey((counted + points).distinctBy { it.id }) }
                            }
                            DayProgressCard(counted, state.baseline, recorded = points, history = history, keys = false, onBoth = { bothGraphs = true; sheet = name }, chosen = graph)
                        }
                    } else row("Your day", latest?.let { "${it.rmssdStandard.roundToInt()} ms now" } ?: "")
                }
                TodayLayout.Box.HEART -> if (heart != null) {
                    if (place.open) item(key = "box-$name") { heart() } else row("Heart, today", "Through the day")
                }
                TodayLayout.Box.RECOVERY -> {
                    val night = t.night
                    if (place.open && night != null) item(key = "box-$name") { NightPreview(night, gist, slept = gist?.score != null, onOpenNight) }
                    else if (t.main != null || night != null) item(key = "row-$name") { OpenRow("Recovery and sleep", if (night == null) "Open last night" else "Sleep report", onOpenNight) }
                }
                TodayLayout.Box.MORNINGS -> if (t.week.days.count { it.rmssd != null } >= 2) {
                    if (place.open) item(key = "box-$name") { MorningsPreview(t.week) { sheet = name } }
                    else row("Last 7 mornings", t.week.days.last().rmssd?.let { "today ${it.roundToInt()}" } ?: "")
                }
                TodayLayout.Box.READINGS -> if (t.readings.isNotEmpty() || t.notTaken.isNotEmpty() || points.isNotEmpty()) {
                    if (place.open) item(key = "box-$name") { readings() }
                    else row("Today's readings", if (t.notTaken.isEmpty()) "${t.readings.size} so far" else "${t.readings.size}, ${t.notTaken.size} not taken")
                }
                // Shown with Exercise; on its own only when the owner has hidden that.
                TodayLayout.Box.FITNESS -> if (places.none { it.box == TodayLayout.Box.EXERCISE }) item(key = "row-$name") {
                    OpenRow("Exercise and fitness", "VO2 max") { sheet = TodayLayout.Box.EXERCISE.name }
                }
            }
        }
        // A practice still running is never hidden.
        if (running != null) item(key = "running") { TodayBreathing(emptyList(), state.allSessions, onOpenHistory, running) }
        if (t.main != null || day != null) item(key = "more") { OpenRow("How you felt, notes", "Strap recordings, notes") { sheet = "MORE" } }
        val foot = listOfNotNull(sleepAndWalk(t.asleepMin.takeIf { t.night == null }, t.walkedMin, movement?.text), updated)
        if (foot.isNotEmpty()) item(key = "updated") {
            Text(foot.joinToString("\n"), color = HealthColors.subtitleColor, fontSize = TypeScale.caption, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.m))
        }
    }

    fun close() { sheet = null; picked = null; sure = false; bothGraphs = false }
    when (sheet) {
        "EXERCISE" -> BoxPage("Exercise and fitness", ::close) {
            if (report != null) report()
            else Text("No exercise recorded yet today.", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(Space.l))
            FitnessCard(today)
        }
        "PRACTICE" -> BoxPage("Today's breathing", ::close) {
            if (state.practices.isEmpty()) Text("No breathing practice yet today.", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(Space.l))
            else TodayBreathing(state.practices, state.allSessions, { close(); onOpenHistory() })
        }
        TodayLayout.Box.PROGRESS.name -> BoxPage("Your day", ::close) { DayProgressCard(counted, state.baseline, recorded = points, history = history, chosen = graph, startBoth = bothGraphs) }
        TodayLayout.Box.HEART.name -> BoxPage("Heart, today", ::close) { heart?.invoke() }
        TodayLayout.Box.MORNINGS.name -> BoxPage("Last 7 mornings", ::close) { WeekCard(t.week) }
        TodayLayout.Box.READINGS.name -> BoxPage("Today's readings", ::close) {
            // Back leaves Select first, as it did on Today.
            BackHandler(picked != null) { picked = null }
            readings()
        }
        "MORE" -> BoxPage("How you felt, notes", ::close) {
            if (day != null) DayCheckCard(day, exercise, onFeel, onEffort, editing) { editing = it }
            if (t.main != null) notes()
            if (state.practices.isNotEmpty()) TodayBreathing(state.practices, state.allSessions, { close(); onOpenHistory() })
            com.pulsehrv.app.mobile.ui.common.StrapRecordingList(today, Modifier.padding(start = Space.l, end = Space.l, top = Space.s))
        }
    }
}
/** "Slept 7 h 05 m, walked 32 min, 6,420 steps, 8 floors"; null when nothing is known. */
internal fun sleepAndWalk(asleepMin: Long?, walkedMin: Long?, moved: String? = null): String? {
    val sleep = asleepMin?.let { "slept ${it / 60} h ${"%02d".format(it % 60)} m" }
    val walk = walkedMin?.let { "walked $it min" }
    return listOfNotNull(sleep, walk, moved).takeIf { it.isNotEmpty() }?.joinToString(", ")?.replaceFirstChar { it.uppercase() }
}

@Composable
internal fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = modifier.semantics { heading() })
