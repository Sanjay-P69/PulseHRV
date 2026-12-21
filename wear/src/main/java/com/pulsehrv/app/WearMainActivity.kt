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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleStartExtra(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleStartExtra(intent)
        BatteryReminder.schedule(this)

        setContent {
            MaterialTheme {
                WearAppScreen(viewModel)
            }
        }
    }
}

/** Picks the watch screen from [WearMainViewModel]'s state and draws it. */
@Composable
fun WearAppScreen(viewModel: WearMainViewModel) {
    val state by viewModel.state.collectAsState()
    var showRecentSheet by remember { mutableStateOf(false) }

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
    BackHandler(enabled = state.refused || state.result != null || showRecentSheet) {
        when {
            state.refused -> viewModel.dismissRefusal()
            state.result != null -> viewModel.dismissResult()
            else -> showRecentSheet = false
        }
    }

    val canMeasure = service.packet.hardwareState != "CHARGING" && service.packet.hardwareState != "OFF_BODY"
    // A reading on the watch and a practice on the phone at once: pick which to see; each has a button to the other.
    val practice by PracticeMirror.now.collectAsState()
    var pick by remember { mutableStateOf<Both?>(null) }
    val both = state.screen == WearScreen.MEASURING && practice != null
    if (!both) pick = null
    if (both) {
        val p = practice!!
        when (pick) {
            null -> RunningChooser(service.remainingSec, service.packet.heartRate, p, onPick = { pick = it })
            Both.PRACTICE -> PracticeMirrorScreen(p, readingLeft = service.remainingSec, onReading = { pick = Both.READING },
                onPause = { PracticeMirror.send(context, PracticeMirror.PATH_PAUSE) }, onStop = { PracticeMirror.send(context, PracticeMirror.PATH_STOP) })
            Both.READING -> androidx.compose.foundation.layout.Box {
                ActiveMeasurementScreen(bpm = service.packet.heartRate, remainingSec = service.remainingSec, onStop = viewModel::cancelReading, totalSec = service.measurementTotalSec,
                    signalWeak = service.packet.signalWeak, kind = WatchState.triggerLabel(service.activeTrigger), beatTarget = service.beatTarget, beats = service.beatsCounted)
                SwitchChip(Both.PRACTICE, p, service.remainingSec, androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.Center).padding(top = 112.dp)) { pick = Both.PRACTICE }
            }
        }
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
        WearScreen.HOME -> if (showRecentSheet) {
            LatestReadingScreen(
                latest = state.latest,
                onTakeReading = { showRecentSheet = false; viewModel.startReading() },
                onBack = { showRecentSheet = false },
                canMeasure = canMeasure
            )
        } else {
            IdleWatchHomeScreen(
                isMobileConnected = service.phoneConnected,
                hourlySyncOn = service.autoReadingsOn,
                intervalMode = service.intervalMode,
                hardwareState = service.packet.hardwareState,
                latest = state.latest,
                lastSkip = state.lastSkip,
                onToggleMobileConnection = viewModel::togglePhoneLink,
                onToggleHourlySync = viewModel::toggleAutoReadings,
                onStartManual180s = viewModel::startReading,
                onExercise = viewModel::setExercise,
                onBeatReading = viewModel::startBeatReading,
                onOpenRecentSheet = { showRecentSheet = true }
            )
        }
    }
}