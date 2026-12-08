package com.pulsehrv.app

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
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

    /** Tile and complication taps open the app with this extra to start a reading at once. */
    private fun handleStartExtra(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_START_READING, false) == true) {
            intent.removeExtra(EXTRA_START_READING)
            startForegroundService(Intent(this, PulseSensorService::class.java).apply {
                action = PulseSensorService.ACTION_START_MANUAL_180S
            })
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
                WearAppScreen(
                    onStartManual180s = {
                        val intent = Intent(this, PulseSensorService::class.java).apply {
                            action = PulseSensorService.ACTION_START_MANUAL_180S
                        }
                        startForegroundService(intent)
                    },
                    onExercise = { start ->
                        val intent = Intent(this, PulseSensorService::class.java).apply {
                            action = if (start) PulseSensorService.ACTION_START_EXERCISE else PulseSensorService.ACTION_STOP_EXERCISE
                        }
                        if (start) startForegroundService(intent) else startService(intent)
                    },
                    onCancel180s = {
                        val intent = Intent(this, PulseSensorService::class.java).apply {
                            action = PulseSensorService.ACTION_CANCEL_180S
                        }
                        startService(intent)
                    },
                    onToggleHourlySync = {
                        val intent = Intent(this, PulseSensorService::class.java).apply {
                            action = PulseSensorService.ACTION_TOGGLE_HOURLY_SYNC
                        }
                        startService(intent)
                    },
                    onToggleMobileConnection = {
                        val intent = Intent(this, PulseSensorService::class.java).apply {
                            action = PulseSensorService.ACTION_TOGGLE_MOBILE_CONNECTION
                        }
                        startService(intent)
                    }
                )
            }
        }
    }
}

@Composable
fun WearAppScreen(
    onStartManual180s: () -> Unit,
    onExercise: (Boolean) -> Unit,
    onCancel180s: () -> Unit,
    onToggleHourlySync: () -> Unit,
    onToggleMobileConnection: () -> Unit
) {
    var hasPermission by remember { mutableStateOf(false) }
    var isMeasuring by remember { mutableStateOf(PulseSensorService.isMeasuring180s) }
    var remainingSec by remember { mutableStateOf(PulseSensorService.remainingSeconds) }
    var currentPacket by remember { mutableStateOf(PulseSensorService.lastPacket) }
    var lastSession by remember { mutableStateOf(PulseSensorService.lastSession) }
    var hourlySyncOn by remember { mutableStateOf(PulseSensorService.hourlySyncEnabled) }
    var isMobileConnected by remember { mutableStateOf(PulseSensorService.isMobileConnected) }
    var intervalMode by remember { mutableStateOf("1H") }
    var exerciseActive by remember { mutableStateOf(PulseSensorService.exerciseActive) }
    var exerciseCoolDown by remember { mutableStateOf(false) }
    var rejectMsg by remember { mutableStateOf("") }
    var showRecentSheet by remember { mutableStateOf(false) }

    val context = androidx.compose.ui.platform.LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.BODY_SENSORS] == true
        hasPermission = granted
        if (granted && !PulseSensorService.isRunning) {
            val initIntent = Intent(context, PulseSensorService::class.java).apply {
                action = PulseSensorService.ACTION_INIT
            }
            context.startForegroundService(initIntent)
        }
    }

    LaunchedEffect(Unit) {
        if (context.checkSelfPermission(Manifest.permission.BODY_SENSORS) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            hasPermission = true
            if (!PulseSensorService.isRunning) {
                val initIntent = Intent(context, PulseSensorService::class.java).apply {
                    action = PulseSensorService.ACTION_INIT
                }
                context.startForegroundService(initIntent)
            }
        }
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.BODY_SENSORS,
                Manifest.permission.POST_NOTIFICATIONS
            )
        )
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(500L)
            isMeasuring = PulseSensorService.isMeasuring180s
            remainingSec = PulseSensorService.remainingSeconds
            currentPacket = PulseSensorService.lastPacket
            lastSession = PulseSensorService.lastSession
            hourlySyncOn = PulseSensorService.hourlySyncEnabled
            isMobileConnected = PulseSensorService.isMobileConnected
            exerciseActive = PulseSensorService.exerciseActive
            exerciseCoolDown = PulseSensorService.exerciseCoolDown
            rejectMsg = if (System.currentTimeMillis() - PulseSensorService.startRejectedAtMs < 3000L) {
                if (PulseSensorService.startRejectedReason == "CHARGING") "Watch charging\nUnplug to measure" else "Not on wrist\nWear the watch snugly"
            } else ""
            intervalMode = context.getSharedPreferences("pulse_prefs", android.content.Context.MODE_PRIVATE)
                .getString(HourlyMeasurementReceiver.PREF_INTERVAL_MODE, "1H") ?: "1H"
        }
    }

    if (rejectMsg.isNotEmpty()) {
        // Blocked or stopped reading: show why for ~3 s, then the home screen returns by itself.
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            Text(rejectMsg, color = Color(0xFFFFB74D), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    } else if (isMeasuring) {
        ActiveMeasurementScreen(
            bpm = currentPacket.heartRate,
            remainingSec = remainingSec,
            onStop = onCancel180s,
            totalSec = PulseSensorService.measurementTotalSec,
            signalWeak = currentPacket.signalWeak
        )
    } else if (showRecentSheet) {
        RecentReadingDetailSheet(
            session = lastSession,
            packet = currentPacket,
            onDismiss = { showRecentSheet = false }
        )
    } else {
        IdleWatchHomeScreen(
            isMobileConnected = isMobileConnected,
            hourlySyncOn = hourlySyncOn,
            intervalMode = intervalMode,
            exerciseActive = exerciseActive,
            exerciseCoolDown = exerciseCoolDown,
            hardwareState = currentPacket.hardwareState,
            lastSession = lastSession,
            lastPacket = currentPacket,
            onToggleMobileConnection = onToggleMobileConnection,
            onToggleHourlySync = onToggleHourlySync,
            onStartManual180s = onStartManual180s,
            onExercise = onExercise,
            onOpenRecentSheet = { showRecentSheet = true }
        )
    }
}

@Composable
private fun IdleWatchHomeScreen(
    isMobileConnected: Boolean,
    hourlySyncOn: Boolean,
    intervalMode: String,
    exerciseActive: Boolean,
    exerciseCoolDown: Boolean,
    hardwareState: String,
    lastSession: MeasurementSession?,
    lastPacket: TelemetryPacket,
    onToggleMobileConnection: () -> Unit,
    onToggleHourlySync: () -> Unit,
    onExercise: (Boolean) -> Unit,
    onStartManual180s: () -> Unit,
    onOpenRecentSheet: () -> Unit
) {
    val isCharging = hardwareState == "CHARGING"
    val isOffBody = hardwareState == "OFF_BODY"
    val canMeasure = !isCharging && !isOffBody

    val latestBpm = lastSession?.heartRateAvg ?: lastPacket.heartRate
    val latestSdnn = lastSession?.sdnnStandard ?: lastPacket.sdnnStandard
    val latestTs = lastSession?.timestamp ?: lastPacket.timestamp
    val timeText = remember(latestTs) {
        if (latestTs > 0L) SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(latestTs))
        else "--"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
        ) {
            // 1. Connection Pill + Toggle (Top)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF1A1F26))
                    .border(
                        1.dp,
                        if (isMobileConnected) Color(0xFF238636) else Color(0xFF484F58),
                        RoundedCornerShape(50)
                    )
                    .clickable { onToggleMobileConnection() }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (isMobileConnected) Color(0xFF3FB950) else Color(0xFF8B949E))
                )
                Text(
                    text = if (isMobileConnected) "Connected" else "Disconnected",
                    color = if (isMobileConnected) Color(0xFFE6EDF3) else Color(0xFF8B949E),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 2. Auto-reading toggle, labelled with the interval chosen on the phone
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF161B22))
                    .border(1.dp, Color(0xFF2D3643), RoundedCornerShape(50))
                    .clickable { onToggleHourlySync() }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = when (intervalMode) {
                        "30M" -> "Auto · 30 min"
                        "2H" -> "Auto · 2 hr"
                        "NIGHT" -> "Auto · Night"
                        else -> "Auto · 1 hr"
                    },
                    color = Color(0xFFE6EDF3),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (hourlySyncOn) Color(0xFF1F6F5B) else Color(0xFF30363D))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (hourlySyncOn) "ON" else "OFF",
                        color = if (hourlySyncOn) Color(0xFF56D364) else Color(0xFF8B949E),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // 3. Manual Reading Button (Center Hero)
            Box(
                modifier = Modifier
                    .size(86.dp)
                    .alpha(if (canMeasure) 1f else 0.38f)
                    .clip(CircleShape)
                    .background(Color(0xFFD32F2F))
                    .border(2.dp, Color(0xFFFF6659), CircleShape)
                    .clickable(enabled = canMeasure) { onStartManual180s() },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Measure",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "Now 3m",
                        color = Color(0xFFFFCDD2),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Exercise mode: continuous measuring until stopped, then a 1-minute cool-down.
            // Follows the service, so a session started or stopped from the phone shows here too.
            var pending by remember { mutableStateOf<Boolean?>(null) }
            LaunchedEffect(exerciseActive, exerciseCoolDown) { pending = null }
            LaunchedEffect(pending) { if (pending != null) { delay(8000L); pending = null } }
            val exercising = pending ?: exerciseActive
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (exercising) Color(0xFF8E1B22) else Color(0xFF1F2933))
                    .clickable(enabled = (canMeasure || exercising) && !exerciseCoolDown) {
                        pending = !exercising
                        onExercise(!exercising)
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when {
                        exerciseCoolDown && pending == null -> "Cooling down…"
                        exercising -> "Stop exercise"
                        else -> "Start exercise"
                    },
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (!canMeasure) {
                Text(
                    text = if (isCharging) "Charging • Unplug to measure" else "Wear watch on wrist",
                    color = Color(0xFFFFB74D),
                    fontSize = 10.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 4. Recent Reading Card (Bottom)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF161B22))
                    .border(1.dp, Color(0xFF2D3643), RoundedCornerShape(14.dp))
                    .clickable { onOpenRecentSheet() }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val summaryLine = if (latestBpm > 0) {
                    "$latestBpm BPM • SDNN ${latestSdnn.toInt()} ms • $timeText"
                } else {
                    "No reading yet • Tap for info"
                }
                Text(
                    text = summaryLine,
                    color = Color(0xFFE6EDF3),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ActiveMeasurementScreen(
    bpm: Int,
    remainingSec: Int,
    onStop: () -> Unit,
    totalSec: Int = 180,
    signalWeak: Boolean = false
) {
    val progress = ((totalSec - remainingSec).coerceIn(0, totalSec)) / totalSec.toFloat()
    val mins = (remainingSec.coerceAtLeast(0)) / 60
    val secs = (remainingSec.coerceAtLeast(0)) % 60
    val countdownText = String.format(Locale.US, "%02d:%02d", mins, secs)

    val infiniteTransition = rememberInfiniteTransition(label = "heart_pulse")
    val heartScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "heart_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            val strokeWidth = 6.dp.toPx()
            drawArc(
                color = Color(0xFF1C2B2D),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawArc(
                color = Color(0xFF2DD4BF),
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "♥",
                    color = Color(0xFFEF4444),
                    fontSize = 24.sp,
                    modifier = Modifier.scale(heartScale)
                )
                Text(
                    text = if (bpm > 0) "$bpm" else "--",
                    color = Color.White,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "BPM",
                    color = Color(0xFF9CA3AF),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Text(
                text = countdownText,
                color = Color(0xFF2DD4BF),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )

            if (signalWeak) {
                Text(
                    text = "⚠ Signal weak — tighten strap",
                    color = Color(0xFFFFB74D),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF2B1414))
                    .border(1.dp, Color(0xFFEF4444), RoundedCornerShape(50))
                    .clickable { onStop() }
                    .padding(horizontal = 18.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "Stop",
                    color = Color(0xFFFCA5A5),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun RecentReadingDetailSheet(
    session: MeasurementSession?,
    packet: TelemetryPacket,
    onDismiss: () -> Unit
) {
    val bpm = session?.heartRateAvg ?: packet.heartRate
    val sdnn = session?.sdnnStandard ?: packet.sdnnStandard
    val rmssd = session?.rmssdStandard ?: packet.rmssdStandard
    val stress = session?.stressBaevsky?.toFloat() ?: packet.stressBaevsky.toFloat()

    val explanation = when {
        bpm <= 0 -> "No completed 3-minute reading is stored yet. Tap Measure Now 3m while wearing your watch."
        rmssd >= 40 && stress < 50 -> "Your nervous system is well-regulated with strong parasympathetic recovery and low strain."
        stress >= 50 -> "Elevated sympathetic load detected. A few minutes of slow breathing can help restore vagal balance."
        else -> "Steady autonomic baseline. Continue regular hourly or manual 3-minute checks."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 16.dp, vertical = 18.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Recent Reading",
            color = Color(0xFF2DD4BF),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
        if (bpm > 0) {
            Text(
                text = "$bpm BPM • SDNN ${sdnn.toInt()} ms",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "RMSSD ${rmssd.toInt()} ms • Stress ${stress.toInt()}%",
                color = Color(0xFF9CA3AF),
                fontSize = 11.sp,
                maxLines = 1,
                softWrap = false
            )
        }
        Text(
            text = explanation,
            color = Color(0xFFD1D5DB),
            fontSize = 11.sp,
            textAlign = TextAlign.Center
        )
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF1F2937))
                .clickable { onDismiss() }
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Text(
                text = "Close",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
