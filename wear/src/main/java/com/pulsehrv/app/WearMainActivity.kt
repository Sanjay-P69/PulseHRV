package com.pulsehrv.app

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.MaterialTheme

class WearMainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_START_READING = "start_reading"
    }

    private val viewModel: WearMainViewModel by viewModels { WearMainViewModel.Factory }

    /** Tile and complication taps open the app with this extra to start a reading at once. */
    private fun handleStartExtra(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_START_READING, false) == true) {
            intent.removeExtra(EXTRA_START_READING)
            viewModel.startReading()
        }
    }

    /** Counts taps that bring the app back (the watch-face marker), so both parts are offered again. */
    private var opened by mutableIntStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        opened++
        handleStartExtra(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleStartExtra(intent)
        BatteryReminder.schedule(this)

        setContent {
            MaterialTheme {
                WearAppScreen(viewModel, opened)
            }
        }
    }
}

/** Picks the watch screen from [WearMainViewModel]'s state and draws it. */
@Composable
fun WearAppScreen(viewModel: WearMainViewModel, opened: Int = 0) {
    val state by viewModel.state.collectAsState()
    var showRecentSheet by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }

    val context = androidx.compose.ui.platform.LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.BODY_SENSORS] == true) viewModel.onSensorPermissionGranted()
    }

    LaunchedEffect(Unit) {
        if (context.checkSelfPermission(Manifest.permission.BODY_SENSORS) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            viewModel.onSensorPermissionGranted()
        }
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.BODY_SENSORS,
                Manifest.permission.POST_NOTIFICATIONS
            )
        )
    }

    val service = state.service
    // The chooser goes only when another screen is ready, so Home never shows in between.
    LaunchedEffect(state.screen) { if (state.screen != WearScreen.HOME) choosing = false }

    // The watch's back button closes whatever is on top of Home.
    BackHandler(enabled = state.refused || state.result != null || showRecentSheet || choosing) {
        when {
            state.refused -> viewModel.dismissRefusal()
            state.result != null -> viewModel.dismissResult()
            else -> { showRecentSheet = false; choosing = false }
        }
    }

    // One screen for every reading, and for breathing that measures HRV (see [ReadingScreen]).
    val practice by PracticeMirror.now.collectAsState()
    val live by LiveHrv.now.collectAsState()
    val lines by HrvLines.now.collectAsState()
    val phase by PracticeMirror.phase.collectAsState()
    val reading = state.screen == WearScreen.MEASURING
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    if (reading || practice != null) LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(500) } }
    // The reading's own HRV line, started afresh for each reading.
    var own by remember { mutableStateOf(emptyList<Pair<Long, Int>>()) }
    LaunchedEffect(reading) { if (!reading) own = emptyList() }
    val elapsed = service.measurementTotalSec - service.remainingSec
    LaunchedEffect(reading, now) { if (reading) own = ReadingLine.add(own, now, service.packet.rmssd, elapsed) }

    // Breathing without a reading: Back leaves the screen.
    var left by remember(opened, practice?.name) { mutableStateOf(false) }
    // A practice whose time is over was not told to end; drop it rather than show "Inhale 0:00" on every reading.
    val running = practice?.takeIf { !PracticeMirror.over(it, now) }
    LaunchedEffect(practice, running) { if (practice != null && running == null) PracticeMirror.current(now) }
    val breathing = running?.let {
        Breathing(phase?.word, PracticeMirror.leftSec(it, now), it.totalSec, it.paused,
            onPause = { PracticeMirror.send(context, PracticeMirror.PATH_PAUSE) }, onStop = { PracticeMirror.send(context, PracticeMirror.PATH_STOP) })
    }
    if (breathing != null && state.screen == WearScreen.HOME && !left) {
        BackHandler { left = true }
        if (live != null || lines.strapAt > 0L) {
            val done = if (breathing.totalSec > 0) 1f - breathing.leftSec.toFloat() / breathing.totalSec else 0f
            ReadingScreen(done, mmss(breathing.leftSec), if (breathing.paused) "Paused" else breathing.word ?: "Breathe",
                lines.bpm(now) ?: live?.bpm ?: 0, lines.watch, lines.strap, now, breathing = breathing.copy(beside = false))
        } else PracticeMirrorScreen(running, live, onPause = breathing.onPause, onStop = breathing.onStop)
        return
    }
    when (state.screen) {
        WearScreen.REFUSED -> RefusedScreen(charging = state.refusedCharging, onOk = viewModel::dismissRefusal)
        WearScreen.MEASURING -> {
            val beats = service.beatTarget > 0
            ReadingScreen(
                progress = if (beats) service.beatsCounted / service.beatTarget.toFloat() else elapsed / service.measurementTotalSec.coerceAtLeast(1).toFloat(),
                time = if (beats) "${service.beatsCounted}" else mmss(service.remainingSec),
                status = if (beats) "of ${service.beatTarget} beats" else WatchState.triggerLabel(service.activeTrigger).let { if (it == "Manual reading") "Sit still" else it },
                bpm = service.packet.heartRate,
                watch = own,
                strap = lines.strap,
                now = now,
                signalWeak = service.packet.signalWeak,
                breathing = breathing,
                onStop = viewModel::cancelReading
            )
        }
        WearScreen.EXERCISE -> ExerciseScreen(
            coolDown = service.exerciseCoolDown,
            bpm = service.packet.heartRate,
            startMs = service.exerciseStartMs,
            onStop = { viewModel.setExercise(false) }
        )
        WearScreen.RESULT -> ResultScreen(
            session = state.result!!,
            onDone = viewModel::dismissResult,
            onRetry = viewModel::retryReading
        )
        WearScreen.HOME -> when {
            showRecentSheet -> LastReadingsScreen(
                readings = state.recent,
                lastSkip = state.lastSkip,
                onBack = { showRecentSheet = false }
            )
            choosing -> NewReadingScreen(
                onThreeMinutes = { viewModel.startReading() },
                onBeats = { viewModel.startBeatReading() },
                onBack = { choosing = false }
            )
            else -> IdleWatchHomeScreen(
                phoneConnected = state.phoneNearby,
                hardwareState = service.packet.hardwareState,
                onAllowAlarms = if (state.needsAlarm) ({ HourlyMeasurementReceiver.exactPage(context)?.let { runCatching { context.startActivity(it) } } }) else null,
                onNewReading = { choosing = true },
                onLastReadings = { showRecentSheet = true }
            )
        }
    }
}