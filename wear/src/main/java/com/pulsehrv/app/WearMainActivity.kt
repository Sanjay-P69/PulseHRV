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


    val prefs = remember { context.getSharedPreferences("pulse_prefs", android.content.Context.MODE_PRIVATE) }
    var latest by remember { mutableStateOf(LatestScore.load(context)) }
    var lastSkip by remember { mutableStateOf<Pair<Long, String>?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            latest = LatestScore.load(context)
            lastSkip = WatchState.lastSkip(prefs.getString("skip_log", "") ?: "", System.currentTimeMillis())
            delay(5000L)
        }
    }

    if (rejectMsg.isNotEmpty()) {
        // Blocked or stopped reading: show why for ~3 s, then the home screen returns by itself.
        RefusedScreen(charging = PulseSensorService.startRejectedReason == "CHARGING")
    } else if (isMeasuring) {
        ActiveMeasurementScreen(
            bpm = currentPacket.heartRate,
            remainingSec = remainingSec,
            onStop = onCancel180s,
            totalSec = PulseSensorService.measurementTotalSec,
            signalWeak = currentPacket.signalWeak,
            kind = WatchState.triggerLabel(PulseSensorService.activeTrigger)
        )
    } else if (exerciseActive || exerciseCoolDown) {
        ExerciseScreen(
            coolDown = exerciseCoolDown,
            bpm = currentPacket.heartRate,
            startMs = PulseSensorService.exerciseStartMs,
            onStop = { onExercise(false) }
        )
    } else if (showRecentSheet) {
        RecentReadingDetailSheet(
            session = lastSession,
            latest = latest,
            onDismiss = { showRecentSheet = false }
        )
    } else {
        IdleWatchHomeScreen(
            isMobileConnected = isMobileConnected,
            hourlySyncOn = hourlySyncOn,
            intervalMode = intervalMode,
            hardwareState = currentPacket.hardwareState,
            latest = latest,
            lastSkip = lastSkip,
            onToggleMobileConnection = onToggleMobileConnection,
            onToggleHourlySync = onToggleHourlySync,
            onStartManual180s = onStartManual180s,
            onExercise = onExercise,
            onOpenRecentSheet = { showRecentSheet = true }
        )
    }
}

/** Teal ring filled to the Energy score, with the score and its state (symbol + word) inside. */
@Composable
private fun EnergyRing(energy: Int?, size: androidx.compose.ui.unit.Dp) {
    val st = energy?.let { WatchState.of(it) }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 7.dp.toPx()
            drawArc(WatchState.Border, -90f, 360f, false, style = Stroke(w, cap = StrokeCap.Round))
            if (energy != null) drawArc(st!!.color, -90f, 360f * energy.coerceIn(0, 100) / 100f, false, style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(energy?.toString() ?: "--", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text("Energy", color = WatchState.TextDim, fontSize = 12.sp)
        }
    }
    if (st != null) {
        Text("${st.symbol} ${st.title}", color = st.color, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun IdleWatchHomeScreen(
    isMobileConnected: Boolean,
    hourlySyncOn: Boolean,
    intervalMode: String,
    hardwareState: String,
    latest: LatestScore.Score?,
    lastSkip: Pair<Long, String>?,
    onToggleMobileConnection: () -> Unit,
    onToggleHourlySync: () -> Unit,
    onExercise: (Boolean) -> Unit,
    onStartManual180s: () -> Unit,
    onOpenRecentSheet: () -> Unit
) {
    val isCharging = hardwareState == "CHARGING"
    val isOffBody = hardwareState == "OFF_BODY"
    val canMeasure = !isCharging && !isOffBody
    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    // Generous side and top/bottom padding keeps every row inside the round screen.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 26.dp, vertical = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Phone link in words + symbol, not colour alone. Tap toggles it (battery saver), as before.
        Text(
            text = if (isMobileConnected) "✓ Phone connected" else "✕ Phone offline",
            color = if (isMobileConnected) WatchState.Teal else WatchState.TextDim,
            fontSize = 14.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onToggleMobileConnection() }
                .padding(horizontal = 10.dp, vertical = 6.dp)
        )

        // Latest Energy score and state, like the phone's score card. Tap for details.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable { onOpenRecentSheet() }.padding(4.dp)
        ) {
            EnergyRing(latest?.energy, 104.dp)
            Text(
                if (latest != null) "RMSSD ${latest.rmssd} ms · ${timeFmt.format(Date(latest.timestamp))}" else "No reading yet",
                color = WatchState.TextDim, fontSize = 14.sp, textAlign = TextAlign.Center
            )
        }

        // Teal heart "Take reading" button, as on the phone. Red is kept for Stop only.
        Row(
            modifier = Modifier
                .alpha(if (canMeasure) 1f else 0.4f)
                .clip(RoundedCornerShape(50))
                .background(WatchState.Teal)
                .clickable(enabled = canMeasure) { onStartManual180s() }
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("♥", color = Color(0xFF042F2E), fontSize = 18.sp)
            Text("Take reading · 3 min", color = Color(0xFF042F2E), fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        if (!canMeasure) {
            Text(
                text = if (isCharging) "▲ Charging · unplug to measure" else "▲ Wear the watch to measure",
                color = WatchState.Amber, fontSize = 14.sp, textAlign = TextAlign.Center
            )
        }

        // Exercise: start here; while running, the exercise screen takes over.
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF1F2933))
                .clickable(enabled = canMeasure) { onExercise(true) }
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Text("Start exercise", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }

        // Auto readings: the interval in words (chosen on the phone) and a separate on/off switch.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(WatchState.Surface)
                .clickable { onToggleHourlySync() }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text("Auto readings", color = WatchState.TextMain, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(
                    if (hourlySyncOn) WatchState.intervalLabel(intervalMode) else "off",
                    color = WatchState.TextDim, fontSize = 13.sp
                )
            }
            Text(
                if (hourlySyncOn) "ON" else "OFF",
                color = if (hourlySyncOn) Color(0xFF042F2E) else WatchState.TextDim,
                fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(if (hourlySyncOn) WatchState.Teal else Color(0xFF30363D))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        Text("Change the interval in the phone app", color = WatchState.TextDim, fontSize = 12.sp, textAlign = TextAlign.Center)

        // Last skipped auto reading (last 24 h), matching the phone's Data Insight card.
        if (lastSkip != null) {
            Text(
                "▲ ${timeFmt.format(Date(lastSkip.first))} auto reading skipped: ${WatchState.skipReason(lastSkip.second)}",
                color = WatchState.Amber, fontSize = 13.sp, textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
internal fun ActiveMeasurementScreen(
    bpm: Int,
    remainingSec: Int,
    onStop: () -> Unit,
    totalSec: Int = 180,
    signalWeak: Boolean = false,
    kind: String = "Manual reading"
) {
    val progress = ((totalSec - remainingSec).coerceIn(0, totalSec)) / totalSec.toFloat()
    val mins = (remainingSec.coerceAtLeast(0)) / 60
    val secs = (remainingSec.coerceAtLeast(0)) % 60
    val countdownText = String.format(Locale.US, "%d:%02d", mins, secs)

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
        modifier = Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            val strokeWidth = 6.dp.toPx()
            drawArc(Color(0xFF1C2B2D), -90f, 360f, false, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
            drawArc(WatchState.Teal, -90f, 360f * progress, false, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
        }

        Column(
            modifier = Modifier.padding(horizontal = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
        ) {
            Text(kind, color = WatchState.TextDim, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("♥", color = WatchState.Teal, fontSize = 24.sp, modifier = Modifier.scale(heartScale))
                Text(if (bpm > 0) "$bpm" else "--", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text("BPM", color = WatchState.TextDim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(countdownText, color = WatchState.Teal, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            if (signalWeak) {
                Text("▲ Weak signal · tighten the strap", color = WatchState.Amber, fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            } else {
                Text("Sit still, breathe normally", color = WatchState.TextDim, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF2B1414))
                    .border(1.dp, WatchState.StopRed, RoundedCornerShape(50))
                    .clickable { onStop() }
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text("■ Stop", color = Color(0xFFFCA5A5), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Reading refused or stopped: a large symbol and one short line, shown ~3 s. */
@Composable
internal fun RefusedScreen(charging: Boolean) {
    Column(
        Modifier.fillMaxSize().background(Color.Black).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
    ) {
        Text(if (charging) "⚡" else "⌚", fontSize = 40.sp, color = WatchState.Amber)
        Text(if (charging) "▲ Watch charging" else "▲ Not on wrist", color = WatchState.Amber,
            fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(if (charging) "Unplug it to measure" else "Wear the watch snugly to measure",
            color = WatchState.TextMain, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

/** Exercise in progress: elapsed time, segments saved and live heart rate; cool-down shows a 60 s ring. */
@Composable
internal fun ExerciseScreen(coolDown: Boolean, bpm: Int, startMs: Long, onStop: () -> Unit) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var coolStart by remember(coolDown) { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000L); now = System.currentTimeMillis() } }
    val elapsed = ((now - startMs) / 1000).coerceAtLeast(0)
    val coolLeft = (PulseSensorService.EXERCISE_COOLDOWN_SECONDS - (now - coolStart) / 1000).coerceIn(0, 60)

    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        if (coolDown) {
            Canvas(Modifier.fillMaxSize().padding(8.dp)) {
                val w = 6.dp.toPx()
                drawArc(Color(0xFF1C2B2D), -90f, 360f, false, style = Stroke(w, cap = StrokeCap.Round))
                drawArc(WatchState.Teal, -90f, 360f * (60 - coolLeft) / 60f, false, style = Stroke(w, cap = StrokeCap.Round))
            }
        }
        Column(
            Modifier.padding(horizontal = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
        ) {
            Text(if (coolDown) "Cool-down" else "Exercise", color = WatchState.TextDim, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (coolDown) {
                Text("${coolLeft}s", color = WatchState.Teal, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text("Stay still: heart-rate recovery", color = WatchState.TextDim, fontSize = 13.sp, textAlign = TextAlign.Center)
            } else {
                Text(String.format(Locale.US, "%d:%02d", elapsed / 60, elapsed % 60), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text("${elapsed / PulseSensorService.EXERCISE_SEGMENT_SECONDS} segments saved", color = WatchState.TextDim, fontSize = 13.sp)
            }
            Text("♥ ${if (bpm > 0) bpm else "--"} BPM", color = WatchState.Teal, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (!coolDown) {
                Box(
                    Modifier.padding(top = 4.dp).clip(RoundedCornerShape(50)).background(Color(0xFF2B1414))
                        .border(1.dp, WatchState.StopRed, RoundedCornerShape(50)).clickable { onStop() }
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) { Text("■ Stop exercise", color = Color(0xFFFCA5A5), fontSize = 14.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** Latest reading: Energy and state first, then RMSSD and heart rate, as on the phone. */
@Composable
private fun RecentReadingDetailSheet(
    session: MeasurementSession?,
    latest: LatestScore.Score?,
    onDismiss: () -> Unit
) {
    val energy = latest?.energy ?: session?.energyWelltory
    val rmssd = latest?.rmssd ?: session?.rmssdStandard?.toInt()
    // Heart rate only from the same reading as the score (not e.g. a later exercise cool-down).
    val bpm = session?.takeIf { latest == null || it.timestamp == latest.timestamp }?.heartRateAvg ?: 0
    val ts = latest?.timestamp ?: session?.timestamp
    val st = energy?.let { WatchState.of(it) }
    val explanation = when (st?.tone) {
        null -> "No reading yet. Tap Take reading while wearing the watch."
        WatchState.Tone.GOOD -> "Your body looks recovered. A good time for focus or training."
        WatchState.Tone.MID -> "A little busy. Short breaks and slow breathing help."
        WatchState.Tone.LOW -> "Signs of strain. Go easy and rest if you can."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 26.dp, vertical = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Latest reading", color = WatchState.Teal, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        if (ts != null) Text(SimpleDateFormat("EEE h:mm a", Locale.getDefault()).format(Date(ts)), color = WatchState.TextDim, fontSize = 13.sp)
        EnergyRing(energy, 96.dp)
        if (rmssd != null) {
            Text("RMSSD $rmssd ms" + if (bpm > 0) " · ♥ $bpm BPM" else "", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        }
        Text(explanation, color = WatchState.TextMain, fontSize = 14.sp, textAlign = TextAlign.Center)
        Text("More detail in the phone app", color = WatchState.TextDim, fontSize = 13.sp, textAlign = TextAlign.Center)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF1F2937))
                .clickable { onDismiss() }
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text("Back", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
