package com.pulsehrv.app.mobile.ui.main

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.MeasuringOverlay
import com.pulsehrv.app.mobile.ui.camera.CameraReadingScreen
import com.pulsehrv.app.mobile.ui.pranayama.*
import com.pulsehrv.app.mobile.data.isWatchCharging
import com.pulsehrv.app.mobile.ui.today.TodayScreen
import com.pulsehrv.app.mobile.ui.insight.InsightScreen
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

    var activeTab by remember { mutableStateOf(MainTab.TODAY) }
    var showSettings by remember { mutableStateOf(false) }
    var showActivityPromptDialog by remember { mutableStateOf(false) }
    var showCameraReading by remember { mutableStateOf(false) }
    var pranayama by remember { mutableStateOf<PranayamaRoute?>(null) }
    // A breathing notification's Start opens that practice; an unfinished session reopens its live guide.
    val openPractice by com.pulsehrv.app.mobile.BreathingNotices.openPractice.collectAsState()
    LaunchedEffect(openPractice) {
        openPractice?.let { id ->
            activeTab = MainTab.BREATHE; showSettings = false
            if (pranayama !is PranayamaRoute.Pacer) pranayama = PranayamaRoute.Setup(id)
            com.pulsehrv.app.mobile.BreathingNotices.openPractice.value = null
        }
    }
    LaunchedEffect(Unit) {
        com.pulsehrv.app.mobile.BreathingSession.run.value?.takeIf { !it.finished }?.let {
            activeTab = MainTab.BREATHE; showSettings = false
            pranayama = PranayamaRoute.Pacer(it.config, emptyList(), 0)
        }
    }
    var sessionPendingDelete by remember { mutableStateOf<MeasurementSession?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val todayListState = rememberLazyListState()
    val isWatchCharging = packet.isWatchCharging
    val isMeasuring = measure.isMeasuring(packet)
    val remainingSeconds = measure.remainingSeconds(packet)

    fun showMessage(text: String) {
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(text)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            showMessage(
                when (event) {
                    MainEvent.StartingReading -> "Starting reading on the watch…"
                    MainEvent.StartNotConfirmed -> "The watch didn't start a reading. Check it is connected and on your wrist."
                    is MainEvent.StartRejected ->
                        if (event.charging) "Watch charging — unplug it and wear it to measure."
                        else "Watch not on wrist — wear it snugly to measure."
                    MainEvent.WatchCharging -> "Watch is charging — put watch on wrist to measure."
                    MainEvent.WatchOffBody -> "Watch off-body • Wear your Galaxy Watch 7 snugly to resume tracking."
                }
            )
        }
    }

    // Overlay follows the local countdown only, so a stale watch packet can't keep it on screen;
    // Back hides it (the reading continues and the header chip still shows the countdown).
    var overlayHidden by remember { mutableStateOf(false) }
    LaunchedEffect(measure.localMeasuring) { if (measure.localMeasuring) overlayHidden = false }

    LaunchedEffect(measure.localMeasuring) {
        if (measure.localMeasuring) {
            activeTab = MainTab.TODAY; showSettings = false
            todayListState.animateScrollToItem(0)
        }
    }

    // Keep the display on for the whole reading (same as FLAG_KEEP_SCREEN_ON, released afterwards).
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(isMeasuring) {
        view.keepScreenOn = isMeasuring
        onDispose { view.keepScreenOn = false }
    }

    // Breathing practice screens take the whole screen, like the camera reading
    when (val route = pranayama) {
        is PranayamaRoute.Extra -> {
            BreathingExtraScreen(route.kind, onBack = { pranayama = null }, onStartPractice = { pranayama = PranayamaRoute.Setup(it) })
            return
        }
        is PranayamaRoute.Setup -> {
            PranayamaSetupScreen(route.practiceId, onBack = { pranayama = null },
                onStart = { c, m, i -> pranayama = PranayamaRoute.Pacer(c, m, i) })
            return
        }
        is PranayamaRoute.Pacer -> {
            PranayamaPacerScreen(route.config, route.mudras, route.startMudra,
                onClose = { pranayama = null },
                onCheckHrv = {
                    // Same 3-minute rest reading as the heart button, tagged so Data Insights can compare.
                    pranayama = null
                    viewModel.startReading("REST", setOf("pranayam"))
                },
                onMeasureLive = { viewModel.startReading("REST", setOf("pranayam")) })
            return
        }
        null -> Unit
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
            SettingsScreen(modifier = content, sessionsCount = sessions.size, onShowMessage = { msg -> showMessage(msg) })
            BackToToday(onClick = { showSettings = false })
        } else {
            // Back from Breathe or History returns to Today before it leaves the app
            if (activeTab != MainTab.TODAY) androidx.activity.compose.BackHandler { activeTab = MainTab.TODAY }
            when (activeTab) {
                MainTab.TODAY -> TodayScreen(
                    modifier = content,
                    listState = todayListState,
                    packet = packet,
                    isConnected = isConnected,
                    isMeasuring = isMeasuring,
                    remainingSeconds = remainingSeconds,
                    onStopMeasuring = { viewModel.cancelReading(); showMessage("Reading stopped.") },
                    onDeleteSession = { session -> sessionPendingDelete = session },
                    onReconnect = { viewModel.reconnect(); showMessage("Connecting to the watch…") },
                    onOpenSettings = { showSettings = true; activeTab = MainTab.TODAY },
                    onOpenHistory = { activeTab = MainTab.HISTORY },
                    onStartPractice = { pranayama = PranayamaRoute.Setup(it) }
                )
                MainTab.BREATHE -> BreathingTabScreen(
                    modifier = content,
                    onOpen = { pranayama = PranayamaRoute.Setup(it) },
                    onExtra = { pranayama = PranayamaRoute.Extra(it) }
                )
                MainTab.HISTORY -> InsightScreen(modifier = content, packet = packet, onDeleteSession = { session -> sessionPendingDelete = session })
            }
            FloatingNav(
                tab = activeTab, onTab = { activeTab = it },
                // A 300-beat reading (started on the watch) counts beats instead of time.
                measuring = if (!isMeasuring || remainingSeconds <= 0) null else if (packet.beatTarget > 0) "${packet.ibiCount}/${packet.beatTarget}"
                    else "${remainingSeconds / 60}:${"%02d".format(remainingSeconds % 60)}",
                watchBlocker = watchBlocker(isConnected, isWatchCharging, packet.isOnBody),
                onStop = { viewModel.cancelReading(); showMessage("Reading stopped.") },
                onMeasureWatch = {
                    when (viewModel.onMeasureButtonTapped()) {
                        MeasureTap.CANCELLED -> showMessage("Reading stopped.")
                        MeasureTap.IGNORED -> showMessage("Already asking the watch to start…")
                        MeasureTap.WATCH_CHARGING -> showMessage("The watch is charging. Put it on your wrist to measure.")
                        MeasureTap.ASK_ACTIVITY -> showActivityPromptDialog = true
                    }
                },
                onMeasureCamera = { showCameraReading = true }
            )
        }

        // Delete Reading Confirmation Dialog
        sessionPendingDelete?.let { targetSession ->
            val timeStr = remember(targetSession.id) {
                SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(targetSession.timestamp))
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
                        text = "Your normal range and charts are worked out again without it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = HealthColors.bodyColor
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.deleteReading(targetSession)
                            sessionPendingDelete = null
                            coroutineScope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val result = snackbarHostState.showSnackbar(
                                    message = "Deleted reading from $timeStr",
                                    actionLabel = "Undo",
                                    duration = SnackbarDuration.Short
                                )
                                if (result == SnackbarResult.ActionPerformed) {
                                    viewModel.undoDelete(targetSession)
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

        // Full-screen progress while a 3-minute reading runs
        if (measure.localMeasuring && !overlayHidden) {
            MeasuringOverlay(
                remainingSeconds = remainingSeconds,
                heartRate = packet.heartRate,
                rmssd = packet.rmssdStandard,
                signalWeak = packet.signalWeak,
                onHide = { overlayHidden = true },
                onCancel = { viewModel.cancelReading() }
            )
        }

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
