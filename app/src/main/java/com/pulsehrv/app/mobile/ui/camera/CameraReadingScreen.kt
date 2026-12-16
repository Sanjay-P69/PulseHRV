package com.pulsehrv.app.mobile.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementHistoryRepository
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.camera.CameraPulse

/**
 * Full-screen camera reading: fingertip over the back camera and flash. [onStartWatch] starts the
 * watch's 3-minute reading at the same moment for a paired (side-by-side) comparison.
 */
@Composable
fun CameraReadingScreen(
    onStartWatch: () -> Unit,
    onClose: () -> Unit,
    viewModel: CameraReadingViewModel = viewModel(),
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val state by viewModel.state.collectAsState()
    val sessions by MeasurementHistoryRepository.sessions.collectAsState()
    var pendingPaired by remember { mutableStateOf<Boolean?>(null) }
    var cameraError by remember { mutableStateOf("") }

    fun begin(paired: Boolean) {
        cameraError = ""
        viewModel.start(paired)
        if (paired) onStartWatch()
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val p = pendingPaired
        pendingPaired = null
        if (ok && p != null) begin(p)
        else if (!ok) cameraError = "PulseHRV needs the camera to see your pulse in your fingertip. Nothing is recorded or saved."
    }

    fun request(paired: Boolean) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) begin(paired)
        else { pendingPaired = paired; permission.launch(Manifest.permission.CAMERA) }
    }

    val running = state.phase in setOf(CameraPhase.WAITING_FOR_FINGER, CameraPhase.WARM_UP, CameraPhase.MEASURING)

    // Camera and flash are on only while a reading runs; the screen stays on meanwhile.
    DisposableEffect(running) {
        val camera = FingerCamera(context)
        val window = (context as? ComponentActivity)?.window
        if (running) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            camera.start(owner, viewModel::onFrame) { msg -> cameraError = msg; viewModel.cancel() }
        }
        onDispose {
            camera.stop()
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    BackHandler {
        if (running) viewModel.cancel() else onClose()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HealthColors.background)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.m)
    ) {
        Text("Camera reading", fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold, color = HealthColors.titleColor)
        when (state.phase) {
            CameraPhase.READY, CameraPhase.FAILED -> {
                if (state.phase == CameraPhase.FAILED) Text(state.failReason, fontSize = TypeScale.body, color = HealthColors.strained)
                Text(
                    "Sit still and rest a fingertip lightly over the back camera and flash. Don't press: a firm press squeezes out the pulse. " +
                        "The first 10 seconds settle the camera, then it measures.",
                    fontSize = TypeScale.body, color = HealthColors.bodyColor
                )
                Button(onClick = { request(paired = false) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text("Camera only · 2 min", fontSize = TypeScale.body)
                }
                OutlinedButton(onClick = { request(paired = true) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text("Camera and watch together · 3 min", fontSize = TypeScale.body)
                }
                Text(
                    "Together: wear the watch on one wrist and use a finger of the other hand, so you can compare the two.",
                    fontSize = TypeScale.caption, color = HealthColors.captionColor
                )
                if (cameraError.isNotEmpty()) Text(cameraError, fontSize = TypeScale.body, color = HealthColors.strained)
                CameraComparisonList(CameraReadingViewModel.cameraReadings(sessions), sessions)
                TextButton(onClick = onClose) { Text("Close", fontSize = TypeScale.body) }
            }
            CameraPhase.WAITING_FOR_FINGER, CameraPhase.WARM_UP, CameraPhase.MEASURING -> {
                val status = when {
                    state.finger == CameraPulse.Finger.TOO_BRIGHT -> "Cover the camera and flash fully with your fingertip"
                    state.finger == CameraPulse.Finger.NO_FINGER -> "Place your fingertip over the camera and flash"
                    state.pulseWeak -> "Pulse is faint: press more lightly and keep still"
                    state.phase == CameraPhase.WARM_UP -> "Hold still, settling…"
                    else -> "Measuring, keep still"
                }
                Text(status, fontSize = TypeScale.title, color = HealthColors.titleColor)
                PulseWave(state.wave)
                if (state.phase == CameraPhase.MEASURING) {
                    val left = state.secondsLeft
                    Text("${left / 60}:${(left % 60).toString().padStart(2, '0')}", fontSize = TypeScale.display, fontWeight = FontWeight.SemiBold, color = HealthColors.titleColor)
                    LinearProgressIndicator(
                        progress = { 1f - left.toFloat() / state.totalSeconds.coerceAtLeast(1) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("${state.beats} beats", fontSize = TypeScale.body, color = HealthColors.subtitleColor)
                }
                if (state.paired) Text("The watch is measuring too.", fontSize = TypeScale.caption, color = HealthColors.captionColor)
                OutlinedButton(onClick = { viewModel.cancel() }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text("Stop", fontSize = TypeScale.body)
                }
            }
            CameraPhase.SAVING -> Text("Working out your reading…", fontSize = TypeScale.body, color = HealthColors.bodyColor)
            CameraPhase.DONE -> {
                val camera = sessions.firstOrNull { it.id == state.resultId }
                if (camera != null) {
                    val watch = CameraPulse.pairedWatchReading(camera, sessions)
                    ComparisonCard(camera, watch, waitingForWatch = state.paired && watch == null)
                }
                Text(
                    "Saved as a \"Phone camera\" reading. It is not used for your personal normal yet.",
                    fontSize = TypeScale.caption, color = HealthColors.captionColor
                )
                Button(onClick = onClose, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Done", fontSize = TypeScale.body) }
            }
        }
    }
    LaunchedEffect(Unit) { if (state.phase == CameraPhase.DONE) viewModel.cancel() }
}

/** The last ~5 seconds of the fingertip's red level, upside down so each beat is a peak. */
@Composable
private fun PulseWave(values: List<Float>) {
    val color = HealthColors.strained
    val grid = HealthColors.divider
    Canvas(modifier = Modifier.fillMaxWidth().height(120.dp)) {
        drawLine(grid, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = 1f)
        if (values.size < 2) return@Canvas
        val lo = values.min(); val hi = values.max()
        val span = (hi - lo).takeIf { it > 0f } ?: 1f
        val step = size.width / (values.size - 1)
        for (i in 1 until values.size) {
            fun y(v: Float) = (v - lo) / span * size.height * 0.9f + size.height * 0.05f
            drawLine(color, Offset((i - 1) * step, y(values[i - 1])), Offset(i * step, y(values[i])), strokeWidth = 4f, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun Row2(label: String, a: String, b: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.weight(1.2f), fontSize = TypeScale.body, color = HealthColors.subtitleColor)
        Text(a, modifier = Modifier.weight(1f), fontSize = TypeScale.body, color = HealthColors.titleColor)
        Text(b, modifier = Modifier.weight(1f), fontSize = TypeScale.body, color = HealthColors.titleColor)
    }
}

@Composable
fun ComparisonCard(
    camera: com.pulsehrv.app.mobile.MeasurementSession,
    watch: com.pulsehrv.app.mobile.MeasurementSession?,
    waitingForWatch: Boolean = false,
) {
    val time = remember(camera.timestamp) {
        java.text.SimpleDateFormat("d MMM, h:mm a", java.util.Locale.getDefault()).format(java.util.Date(camera.timestamp))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(HealthColors.cardBackground, com.pulsehrv.app.mobile.Corners.large)
            .padding(Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.s)
    ) {
        Text(time, fontSize = TypeScale.title, color = HealthColors.titleColor)
        val w = watch
        Row2("", "Camera", if (w != null) "Watch" else "")
        Row2("RMSSD", "${camera.rmssdStandard.toInt()} ms", w?.let { "${it.rmssdStandard.toInt()} ms" } ?: "")
        Row2("Heart rate", "${camera.heartRateAvg} bpm", w?.let { "${it.heartRateAvg} bpm" } ?: "")
        Row2("Stress", "${camera.stressBaevsky} %", w?.let { "${it.stressBaevsky} %" } ?: "")
        Row2("Energy", "${camera.energyWelltory}", w?.let { "${it.energyWelltory}" } ?: "")
        Row2("Clean beats", "${camera.validIbiCount}", w?.let { "${it.validIbiCount}" } ?: "")
        if (camera.isLowQuality) Text("Camera reading marked low quality (many unclear beats).", fontSize = TypeScale.caption, color = HealthColors.moderate)
        if (w == null && waitingForWatch) Text("Waiting for the watch reading…", fontSize = TypeScale.caption, color = HealthColors.captionColor)
        if (w != null && w.rmssdStandard > 0f) {
            val diff = camera.rmssdStandard - w.rmssdStandard
            val pct = (diff / w.rmssdStandard * 100).toInt()
            Text(
                "Camera RMSSD is ${if (diff >= 0) "$pct % higher" else "${-pct} % lower"} than the watch.",
                fontSize = TypeScale.body, color = HealthColors.bodyColor
            )
        }
    }
}

/** Every camera reading, newest first, beside the watch reading taken with it (if any). */
@Composable
private fun CameraComparisonList(
    cameraReadings: List<com.pulsehrv.app.mobile.MeasurementSession>,
    all: List<com.pulsehrv.app.mobile.MeasurementSession>,
) {
    if (cameraReadings.isEmpty()) return
    Spacer(Modifier.height(Space.s))
    Text("Camera and watch compared", fontSize = TypeScale.section, fontWeight = FontWeight.SemiBold, color = HealthColors.titleColor)
    cameraReadings.take(10).forEach { c -> ComparisonCard(c, CameraPulse.pairedWatchReading(c, all)) }
}
