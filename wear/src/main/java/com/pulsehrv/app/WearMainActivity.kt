package com.pulsehrv.app

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

    // Result after a manual reading: shown when measuring ends with a new session, until Done.
    var resultSession by remember { mutableStateOf<MeasurementSession?>(null) }
    var measureStartedAt by remember { mutableLongStateOf(0L) }
    var measuredManual by remember { mutableStateOf(false) }
    LaunchedEffect(service.isMeasuring) {
        if (service.isMeasuring) {
            measureStartedAt = System.currentTimeMillis() - (service.measurementTotalSec - service.remainingSec) * 1000L
            measuredManual = service.activeTrigger == "MANUAL_180S"
            resultSession = null
        } else if (measuredManual && measureStartedAt > 0) {
            // The service stores the session a moment after measuring stops.
            repeat(10) {
                val s = viewModel.state.value.service.lastSession
                if (s != null && s.timestamp >= measureStartedAt - 5_000L) { resultSession = s; return@LaunchedEffect }
                delay(500L)
            }
        }
    }

    // A refused start stays on screen until OK (it used to vanish after 3 s).
    var refusedAckAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val showRefused = service.startRejectedAtMs > refusedAckAt

    androidx.activity.compose.BackHandler(enabled = showRecentSheet || resultSession != null || showRefused) {
        when {
            showRefused -> refusedAckAt = System.currentTimeMillis()
            resultSession != null -> resultSession = null
            else -> showRecentSheet = false
        }
    }

    val canMeasure = service.packet.hardwareState != "CHARGING" && service.packet.hardwareState != "OFF_BODY"
    when {
        showRefused -> RefusedScreen(
            charging = state.refusedCharging,
            onOk = { refusedAckAt = System.currentTimeMillis() }
        )
        state.screen == WearScreen.MEASURING -> ActiveMeasurementScreen(
            bpm = service.packet.heartRate,
            remainingSec = service.remainingSec,
            onStop = { measuredManual = false; viewModel.cancelReading() },
            totalSec = service.measurementTotalSec,
            signalWeak = service.packet.signalWeak,
            kind = WatchState.triggerLabel(service.activeTrigger)
        )
        state.screen == WearScreen.EXERCISE -> ExerciseScreen(
            coolDown = service.exerciseCoolDown,
            bpm = service.packet.heartRate,
            startMs = service.exerciseStartMs,
            onStop = { viewModel.setExercise(false) }
        )
        resultSession != null -> ResultScreen(
            session = resultSession!!,
            onDone = { resultSession = null },
            onRetry = { resultSession = null; viewModel.startReading() }
        )
        showRecentSheet -> LatestReadingScreen(
            latest = state.latest,
            onTakeReading = { showRecentSheet = false; viewModel.startReading() },
            canMeasure = canMeasure
        )
        else -> IdleWatchHomeScreen(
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
            onOpenRecentSheet = { showRecentSheet = true }
        )
    }
}