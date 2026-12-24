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

    // The watch's back button closes whatever is on top of Home.
    BackHandler(enabled = state.refused || state.result != null || showRecentSheet || choosing) {
        when {
            state.refused -> viewModel.dismissRefusal()
            state.result != null -> viewModel.dismissResult()
            else -> { showRecentSheet = false; choosing = false }
        }
    }

    // A reading and a practice at once, or a practice that measures HRV: two parts, each with its own screen.
    val practice by PracticeMirror.now.collectAsState()
    val live by LiveHrv.now.collectAsState()
    var pick by remember { mutableStateOf<Both?>(null) }
    val reading = state.screen == WearScreen.MEASURING
    val both = practice != null && (reading || (state.screen == WearScreen.HOME && live != null))
    LaunchedEffect(opened, both) { pick = null }
    if (both) {
        val p = practice!!
        BackHandler(enabled = pick != null) { pick = null }
        val onBreathe = { pick = Both.PRACTICE }
        when (pick) {
            null -> {
                val sub = if (reading) "${mmss(service.remainingSec)} left" + (if (service.packet.heartRate > 0) " · ${service.packet.heartRate} bpm" else "")
                else live?.rmssd?.let { "HRV $it ms" } ?: "Measuring HRV"
                RunningChooser(sub, p, onPick = { pick = it })
            }
            Both.PRACTICE -> PracticeMirrorScreen(p, live,
                onPause = { PracticeMirror.send(context, PracticeMirror.PATH_PAUSE) }, onStop = { PracticeMirror.send(context, PracticeMirror.PATH_STOP) })
            Both.READING -> if (reading) {
                ActiveMeasurementScreen(bpm = service.packet.heartRate, remainingSec = service.remainingSec, onStop = viewModel::cancelReading, totalSec = service.measurementTotalSec,
                    signalWeak = service.packet.signalWeak, kind = WatchState.triggerLabel(service.activeTrigger), beatTarget = service.beatTarget, beats = service.beatsCounted,
                    other = { SwitchChip(Both.PRACTICE, p, service.remainingSec, onClick = onBreathe) })
            } else PracticeReadingScreen(live, onBreathe)
        }
        return
    }
    // Breathing only (no HRV asked, no reading): the watch still shows the practice, with Pause. Back leaves it.
    var left by remember(opened, practice?.name) { mutableStateOf(false) }
    val running = practice
    if (running != null && state.screen == WearScreen.HOME && !left) {
        BackHandler { left = true }
        PracticeMirrorScreen(running, live,
            onPause = { PracticeMirror.send(context, PracticeMirror.PATH_PAUSE) }, onStop = { PracticeMirror.send(context, PracticeMirror.PATH_STOP) })
        return
    }
    when (state.screen) {
        WearScreen.REFUSED -> RefusedScreen(charging = state.refusedCharging, onOk = viewModel::dismissRefusal)
        WearScreen.MEASURING -> ActiveMeasurementScreen(
            bpm = service.packet.heartRate,
            remainingSec = service.remainingSec,
            onStop = viewModel::cancelReading,
            totalSec = service.measurementTotalSec,
            signalWeak = service.packet.signalWeak,
            kind = WatchState.triggerLabel(service.activeTrigger),
            beatTarget = service.beatTarget,
            beats = service.beatsCounted
        )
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
                readings = remember(state.latest) { LatestScore.recent(context) },
                lastSkip = state.lastSkip,
                onBack = { showRecentSheet = false }
            )
            choosing -> NewReadingScreen(
                onThreeMinutes = { choosing = false; viewModel.startReading() },
                onBeats = { choosing = false; viewModel.startBeatReading() },
                onExercise = { choosing = false; viewModel.setExercise(true) },
                onBack = { choosing = false }
            )
            else -> IdleWatchHomeScreen(
                phoneConnected = service.phoneConnected && phoneNearby(),
                hardwareState = service.packet.hardwareState,
                onNewReading = { choosing = true },
                onLastReadings = { showRecentSheet = true }
            )
        }
    }
}

/** Whether a phone is in reach of the watch, looked at every few seconds while Home shows. */
@Composable
private fun phoneNearby(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    val near by produceState(true) {
        while (true) {
            com.google.android.gms.wearable.Wearable.getNodeClient(context).connectedNodes.addOnSuccessListener { value = it.isNotEmpty() }
            kotlinx.coroutines.delay(5_000L)
        }
    }
    return near
}
