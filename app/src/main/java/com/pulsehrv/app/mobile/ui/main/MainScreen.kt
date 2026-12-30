package com.pulsehrv.app.mobile.ui.main

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.fillMaxSize
import kotlinx.coroutines.flow.drop
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import android.widget.Toast
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ui.camera.CameraReadingScreen
import com.pulsehrv.app.mobile.ui.pranayama.*
import com.pulsehrv.app.mobile.data.isWatchCharging
import com.pulsehrv.app.mobile.ui.today.TodayScreen
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.pulsehrv.app.mobile.ui.insight.HistoryScreen
import com.pulsehrv.app.mobile.ui.settings.SettingsScreen
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The three tabs, Settings, the floating bar with its Measure button, and the reading countdown. Draws [MainViewModel]'s state only. */
@Composable
fun PulseHrvMainScreen(viewModel: MainViewModel = viewModel(factory = MainViewModel.Factory)) {
    val context = LocalContext.current
    val packet by viewModel.packet.collectAsState()
    val isConnected by viewModel.isConnected.collectAsState()
    val sessions by viewModel.sessions.collectAsState()
    val measure by viewModel.measure.collectAsState()
    val setup by remember { com.pulsehrv.app.mobile.data.AppSetup.state(context) }.collectAsState()
    if (!setup.firstStartDone) { FirstStart {}; return }

    var activeTab by remember { mutableStateOf(MainTab.TODAY) }
    var showSettings by remember { mutableStateOf(false) }
    var showActivityPromptDialog by remember { mutableStateOf(false) }
    var showCameraReading by remember { mutableStateOf(false) }
    var showStrapReading by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // A recording still running (opened from its notification) comes straight back.
    var showStrapExercise by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(com.pulsehrv.app.mobile.strap.StrapExerciseService.run.value.running) }
    var quickStrap by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var startWatchNow by remember { mutableStateOf(false) }
    var showEcg by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // "Pulse Reading" icon or voice: the same as one tap on the measure button.
    val asked by com.pulsehrv.app.mobile.ReadingRequest.asked.collectAsState()
    var breathing by remember { mutableStateOf(emptyList<PranayamaRoute>()) }
    // The tabs lie side by side: a swipe or the bar moves between them, and each keeps its place, also while a
    // breathing page, Settings or the camera is open over them.
    val pager = rememberPagerState { MainTab.entries.size }
    val places = rememberSaveableStateHolder()
    var openNight by remember { mutableStateOf(false) }
    LaunchedEffect(activeTab) { if (pager.currentPage != activeTab.ordinal) pager.animateScrollToPage(activeTab.ordinal) }
    val hapticView = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.drop(1).collect { com.pulsehrv.app.mobile.ui.common.Haptics.tick(hapticView); activeTab = MainTab.entries[it] } }
    // A breathing notification's Start opens that practice; an unfinished session reopens its live guide.
    val openPractice by com.pulsehrv.app.mobile.BreathingNotices.openPractice.collectAsState()
    LaunchedEffect(openPractice) {
        openPractice?.let { id ->
            activeTab = MainTab.BREATHE; showSettings = false
            if (breathing.lastOrNull() !is PranayamaRoute.Pacer) breathing = listOf(PranayamaRoute.Setup(id))
            com.pulsehrv.app.mobile.BreathingNotices.openPractice.value = null
        }
    }
    LaunchedEffect(Unit) {
        com.pulsehrv.app.mobile.BreathingSession.run.value?.takeIf { !it.finished }?.let {
            activeTab = MainTab.BREATHE; showSettings = false
            breathing = listOf(PranayamaRoute.Pacer(it.config, emptyList(), 0))
        }
    }
    var sessionPendingDelete by remember { mutableStateOf<MeasurementSession?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val todayListState = rememberLazyListState()
    val isWatchCharging = packet.isWatchCharging
    val isMeasuring = measure.isMeasuring(packet)
    val remainingSeconds = measure.remainingSeconds(packet)
    // An hourly reading, or one started on the watch, must not cover what is being read on the phone.
    val mine = measure.localMeasuring && measure.askedHere

    fun showMessage(text: String) {
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(text)
        }
    }

    var measuringHidden by remember { mutableStateOf(false) }
    // Readings that existed when this one began; the new one is the result.
    var known by remember { mutableStateOf<Set<String>?>(null) }
    var waiting by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<MeasurementSession?>(null) }
    var readingToOpen by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            showMessage(
                when (event) {
                    MainEvent.StartingReading -> "Starting reading on the watch…"
                    MainEvent.StartNotConfirmed -> "The watch didn't start a reading. Check it is connected and on your wrist."
                    is MainEvent.StartRejected -> {
                        waiting = false; known = null
                        if (event.charging) "The watch is charging. Put it on your wrist to measure."
                        else "The watch is not on your wrist. Wear it snugly to measure."
                    }
                    MainEvent.WatchCharging -> "The watch is charging."
                    MainEvent.WatchOffBody -> "The watch is off your wrist. Wear it snugly to go on measuring."
                }
            )
        }
    }

    // The measuring screen follows the phone's own countdown, so a stale watch packet can't keep it on screen. When the
    // countdown ends by itself, it waits for the new reading and shows it; after Stop there is nothing to wait for.
    LaunchedEffect(mine) {
        if (mine) { measuringHidden = false; result = null; known = sessions.map { it.id }.toSet() }
        else if (known != null && !measuringHidden) {
            waiting = true
            kotlinx.coroutines.delay(20_000)
            if (waiting) { waiting = false; known = null; showMessage("No reading has come from the watch yet. It will appear on Today when it does.") }
        } else known = null
    }
    LaunchedEffect(sessions, waiting) {
        if (waiting) sessions.firstOrNull { s -> known?.contains(s.id) == false }?.let { waiting = false; known = null; result = it }
    }
    fun stopReading() { waiting = false; known = null; viewModel.cancelReading(); showMessage("Reading stopped. Nothing was saved.") }

    LaunchedEffect(mine) {
        if (mine) {
            activeTab = MainTab.TODAY; showSettings = false
            todayListState.animateScrollToItem(0)
        }
    }

    // Keep the display on for the whole reading (same as FLAG_KEEP_SCREEN_ON, released afterwards).
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(mine, showStrapReading) {
        // The strap screen holds the display on itself, whatever the watch does.
        view.keepScreenOn = mine || showStrapReading
        onDispose { view.keepScreenOn = false }
    }

    val strapScreen: com.pulsehrv.app.mobile.ui.strap.StrapViewModel = viewModel()
    var strapRun by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(asked) {
        if (!asked) return@LaunchedEffect
        com.pulsehrv.app.mobile.ReadingRequest.asked.value = false
        when {
            breathing.isNotEmpty() -> showMessage("Finish the breathing exercise first.")
            com.pulsehrv.app.mobile.strap.StrapExerciseService.run.value.running -> showMessage("An exercise is being recorded. Finish it first.")
            isMeasuring || strapScreen.state.value.secondsLeft != null -> showMessage("A reading is already running.")
            else -> {
                showEcg = false; showSettings = false; showCameraReading = false; showStrapExercise = false
                when {
                    // A fresh strap screen, also when an earlier result is still showing.
                    com.pulsehrv.app.mobile.strap.savedStrap(context) != null -> { strapRun++; quickStrap = true; showStrapReading = true }
                    setup.hasWatch -> startWatchNow = true
                }
            }
        }
    }

    // Above the full-screen pages, so a request is carried out now and never later when one of them closes.
    val latestConnected by androidx.compose.runtime.rememberUpdatedState(isConnected)
    val latestOnBody by androidx.compose.runtime.rememberUpdatedState(packet.isOnBody)
    val latestCharging by androidx.compose.runtime.rememberUpdatedState(isWatchCharging)
    androidx.compose.runtime.LaunchedEffect(startWatchNow) {
        if (!startWatchNow) return@LaunchedEffect
        // Starts the reading itself: the button's own action would ask a question, or stop one already running.
        // Just opened: give the watch a few seconds to be found.
        kotlinx.coroutines.withTimeoutOrNull(8_000) { while (watchBlocker(latestConnected, latestCharging, latestOnBody) != null) kotlinx.coroutines.delay(250) }
        val blocker = watchBlocker(latestConnected, latestCharging, latestOnBody)
        when {
            isMeasuring -> showMessage("The watch is already measuring.")
            blocker != null -> showMessage("The watch is not ready: $blocker.")
            else -> { viewModel.startReading("REST", emptySet()); showMessage((if (com.pulsehrv.app.mobile.strap.savedStrap(context) != null) "No strap found. " else "") + "Asking the watch to measure.") }
        }
        // Cleared last: clearing it first restarts this effect and dropped the request while it waited for the watch.
        startWatchNow = false
    }

    // Breathing pages take the whole screen, like the camera reading. After a practice, "Check my HRV now" takes the
    // same 3-minute rest reading as the Measure button, tagged so the two can be compared.
    if (breathing.isNotEmpty()) {
        val measure = { viewModel.startReading("REST", setOf("pranayam")) }
        PranayamaPages(breathing, { breathing = it }, onCheckHrv = measure)
        return
    }

    if (showStrapReading) {
        androidx.compose.runtime.key(strapRun) {
        com.pulsehrv.app.mobile.ui.strap.StrapScreen(
            onStartWatch = { viewModel.startReading("REST", emptySet()) },
            onStopWatch = ::stopReading,
            onClose = { showStrapReading = false; quickStrap = false },
            onCancelled = { showStrapReading = false; quickStrap = false; showMessage("Cancelled. Nothing was recorded.") },
            onNoStrap = if (quickStrap) { { quickStrap = false; if (setup.hasWatch) { showStrapReading = false; startWatchNow = true } } } else null,
            hasWatch = setup.hasWatch,
            watchBlocker = watchBlocker(isConnected, isWatchCharging, packet.isOnBody)
        )
        }
        return
    }

    if (showEcg) {
        com.pulsehrv.app.mobile.ui.strap.EcgScreen { showEcg = false }
        return
    }

    val openExercise by com.pulsehrv.app.mobile.strap.StrapExerciseService.open.collectAsState()
    androidx.compose.runtime.LaunchedEffect(openExercise) { if (openExercise) { showStrapExercise = true; com.pulsehrv.app.mobile.strap.StrapExerciseService.open.value = false } }
    if (showStrapExercise) {
        com.pulsehrv.app.mobile.ui.strap.StrapExerciseScreen(onClose = { showStrapExercise = false })
        return
    }

    // Camera reading takes the whole screen (no tabs or buttons over it)
    if (showCameraReading) {
        CameraReadingScreen(
            // Paired: the watch's own 3-minute rest reading, started at the same moment
            onStartWatch = { viewModel.startReading("REST", emptySet()) },
            onClose = { showCameraReading = false }
        )
        return
    }

    Scaffold(
        containerColor = HealthColors.background,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = HealthColors.innerSurface,
                    contentColor = HealthColors.titleColor,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 88.dp) // above the floating bar
                )
            }
        },
    ) { innerPadding ->
        val content = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)
        if (showSettings) {
            androidx.activity.compose.BackHandler { showSettings = false }
            var inPage by remember { mutableStateOf(false) }
            SettingsScreen(modifier = content, sessionsCount = sessions.size, isConnected = isConnected,
                onReconnect = { viewModel.reconnect(); showMessage("Connecting to the watch…") }, onShowMessage = { msg -> showMessage(msg) }, onPageOpen = { inPage = it })
            if (!inPage) BackToToday(onClick = { showSettings = false })
        } else {
            // Back from Breathe or History returns to Today before it leaves the app
            if (activeTab != MainTab.TODAY) androidx.activity.compose.BackHandler { activeTab = MainTab.TODAY }
            // Reading further down makes the bar small or hides it; going back up or changing place brings it back.
            var smallBar by remember(activeTab) { mutableStateOf(false) }
            val watchScroll = remember(activeTab) {
                object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                    override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                        if (consumed.y < -4f) smallBar = true else if (consumed.y > 4f || available.y > 0f) smallBar = false
                        return androidx.compose.ui.geometry.Offset.Zero
                    }
                }
            }
            places.SaveableStateProvider("tabs") { HorizontalPager(pager, Modifier.fillMaxSize().nestedScroll(watchScroll)) { i ->
                // The page coming in grows and brightens as the one leaving falls back.
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().graphicsLayer {
                    val away = kotlin.math.abs(pager.currentPage - i + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                    alpha = 1f - 0.7f * away; scaleX = 1f - 0.08f * away; scaleY = scaleX
                }) { when (MainTab.entries[i]) {
                MainTab.TODAY -> TodayScreen(
                    modifier = content,
                    listState = todayListState,
                    packet = packet,
                    isConnected = isConnected,
                    isMeasuring = isMeasuring,
                    remainingSeconds = remainingSeconds,
                    onStopMeasuring = ::stopReading,
                    onDeleteSession = { session -> sessionPendingDelete = session },
                    onReconnect = { viewModel.reconnect(); showMessage("Connecting to the watch…") },
                    onOpenSettings = { showSettings = true; activeTab = MainTab.TODAY },
                    onOpenHistory = { activeTab = MainTab.HISTORY },
                    onOpenNight = { openNight = true; activeTab = MainTab.HISTORY },
                    onStartPractice = { breathing = listOf(PranayamaRoute.Setup(it)) },
                    onStrapSetUp = { showStrapReading = true },
                    openReading = readingToOpen, onReadingOpened = { readingToOpen = null },
                    setup = setup
                )
                MainTab.BREATHE -> BreathingTabScreen(
                    modifier = content,
                    onOpen = { breathing = listOf(it) }
                )
                MainTab.HISTORY -> HistoryScreen(modifier = content, packet = packet, onDeleteSession = { session -> sessionPendingDelete = session },
                    active = activeTab == MainTab.HISTORY, openNight = openNight, onNightOpened = { openNight = false })
            } } } }
            val measureWatch: () -> Unit = {
        when (viewModel.onMeasureButtonTapped()) {
            MeasureTap.CANCELLED -> { waiting = false; known = null; showMessage("Reading stopped. Nothing was saved.") }
            MeasureTap.IGNORED -> showMessage("Already asking the watch to start…")
            MeasureTap.WATCH_CHARGING -> showMessage("The watch is charging. Put it on your wrist to measure.")
            MeasureTap.ASK_ACTIVITY -> showActivityPromptDialog = true
        }
            }
            val strapSaved = com.pulsehrv.app.mobile.strap.savedStrap(context) != null
            val blocker = watchBlocker(isConnected, isWatchCharging, packet.isOnBody)
            val barMode = com.pulsehrv.app.mobile.ui.common.BarChoice.read(context)
            FloatingNav(
                tab = activeTab, onTab = { activeTab = it },
                // A 300-beat reading (started on the watch) counts beats instead of time.
                measuring = if (!isMeasuring || remainingSeconds <= 0) null else if (packet.beatTarget > 0) "${packet.ibiCount}/${packet.beatTarget}"
                    else "${remainingSeconds / 60}:${"%02d".format(remainingSeconds % 60)}",
                watchBlocker = blocker,
                hasWatch = setup.hasWatch,
                small = smallBar && barMode == com.pulsehrv.app.mobile.ui.common.BarChoice.SHRINK,
                hidden = smallBar && barMode == com.pulsehrv.app.mobile.ui.common.BarChoice.HIDE,
                onExpand = { smallBar = false },
                hasStrap = strapSaved,
                cameraFirst = !com.pulsehrv.app.mobile.ui.today.strapSeenLately() && (!setup.hasWatch || !isConnected),
                onStop = ::stopReading,
                onReading = { if (strapSaved) { quickStrap = true; showStrapReading = true } else measureWatch() },
                onEcg = { showEcg = true },
                onMeasureCamera = { showCameraReading = true },
                onExerciseStrap = { showStrapExercise = true }
            )
        }

        // Delete Reading Confirmation Dialog
        sessionPendingDelete?.let { targetSession ->
            val timeStr = remember(targetSession.id) {
                SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(targetSession.timestamp))
            }
            // A strap reading takes the watch reading of the same moment with it; Undo brings both back.
            val stored by com.pulsehrv.app.mobile.MeasurementHistoryRepository.allSessions.collectAsState()
            val gone = remember(targetSession.id, stored) {
                val ids = com.pulsehrv.app.mobile.strap.StrapPairs.deleteTogether(setOf(targetSession.id), stored)
                listOf(targetSession) + stored.filter { it.id in ids && it.id != targetSession.id }
            }
            AlertDialog(
                onDismissRequest = { sessionPendingDelete = null },
                containerColor = HealthColors.cardBackground,
                title = {
                    Text(
                        text = "Delete reading from $timeStr?",
                        style = MaterialTheme.typography.titleMedium,
                        color = HealthColors.titleColor
                    )
                },
                text = {
                    Text(
                        text = (if (gone.size > 1) "The watch reading taken at the same time is deleted too. " else "") + "Your normal range and charts are worked out again without it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = HealthColors.bodyColor
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val removed = gone
                            removed.forEach(viewModel::deleteReading)
                            sessionPendingDelete = null
                            coroutineScope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val result = snackbarHostState.showSnackbar(
                                    message = "Deleted reading from $timeStr",
                                    actionLabel = "Undo",
                                    duration = SnackbarDuration.Short
                                )
                                if (result == SnackbarResult.ActionPerformed) {
                                    removed.forEach(viewModel::undoDelete)
                                }
                            }
                        }
                    ) {
                        Text(
                            text = "Delete",
                            color = HealthColors.strained,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { sessionPendingDelete = null }) {
                        Text("Cancel", color = HealthColors.subtitleColor)
                    }
                }
            )
        }

        val shown = when {
            measuringHidden -> null
            mine -> Measuring.Running(remainingSeconds, maxOf(180, remainingSeconds), packet.heartRate, packet.signalWeak)
            waiting -> Measuring.Working
            else -> result?.let { Measuring.Done(it, remember(it, sessions) { com.pulsehrv.app.mobile.ReadingInsights.baseline(sessions) }) }
        }
        if (shown != null) MeasuringDialog(shown, onStop = ::stopReading,
            onHide = { waiting = false; result = null; if (mine) { measuringHidden = true; known = null } },
            onSee = { result = null; activeTab = MainTab.TODAY; showSettings = false; readingToOpen = it.id })

        // Activity Prompt Dialog when starting manual reading
        if (showActivityPromptDialog) {
            ActivityPromptDialog(
                onDismiss = { showActivityPromptDialog = false },
                onActivitySelected = { selectedActivity, tags ->
                    showActivityPromptDialog = false
                    // The measuring screen opens only when the watch confirms the reading started.
                    viewModel.startReading(selectedActivity, tags)
                    activeTab = MainTab.TODAY; showSettings = false
                    coroutineScope.launch { todayListState.animateScrollToItem(0) }
                    val activityName = when (selectedActivity) {
                        "MORNING_REST" -> "Morning Rest"
                        "WORK_FOCUS" -> "Work Focus"
                        "EXERCISE" -> "Exercise / Workout"
                        "AFTERNOON_BREAK" -> "Afternoon Break"
                        "EVENING_UNWIND" -> "Evening Unwind"
                        "NIGHT_REST" -> "Night Rest"
                        else -> "Rest / Spot Check"
                    }
                    Toast.makeText(context, "Tagged: $activityName. Starting 3-minute measurement...", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}
