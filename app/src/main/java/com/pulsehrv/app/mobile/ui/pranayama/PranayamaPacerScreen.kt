package com.pulsehrv.app.mobile.ui.pranayama

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.BreathPhaseType
import com.pulsehrv.app.mobile.pranayama.BreathTimeline
import com.pulsehrv.app.mobile.pranayama.Mudra
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import com.pulsehrv.app.mobile.pranayama.SessionConfig
import kotlin.math.ceil
import kotlin.math.max

private const val LEAD_IN_SEC = 3.0

/**
 * The live guide. A frame clock moves the breath line; phase changes give a light buzz and, unless
 * muted, a soft beep. The screen stays on until the session ends.
 */
@Composable
fun PranayamaPacerScreen(
    config: SessionConfig,
    mudras: List<Mudra>,
    startMudra: Int,
    onClose: () -> Unit,
    onCheckHrv: () -> Unit
) {
    val practice = config.practice
    val phases = remember(config) { BreathTimeline.build(config) }
    val total = phases.lastOrNull()?.endSec ?: 0.0
    var elapsed by remember { mutableDoubleStateOf(-LEAD_IN_SEC) }
    var paused by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf<PracticeRecord?>(null) }
    var mudraIndex by remember { mutableIntStateOf(startMudra.coerceIn(0, max(0, mudras.size - 1))) }
    var showMudraSteps by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val store = remember { PracticeStore(context) }

    fun finish(completed: Boolean) {
        if (finished != null) return
        val t = elapsed.coerceIn(0.0, total)
        val idx = BreathTimeline.indexAt(phases, t)
        val cycles = if (completed) config.cycles else (phases.getOrNull(idx)?.cycle ?: 1) - 1
        val record = PracticeRecord(practice.id, cycles, t.toInt(), config.baseInhaleSec,
            mudras.getOrNull(mudraIndex)?.name, System.currentTimeMillis(), completed)
        if (t >= 10.0) store.save(record)
        finished = record
    }

    // Keep the display on while the guide runs (same as FLAG_KEEP_SCREEN_ON).
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(paused, finished) {
        if (paused || finished != null) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (elapsed < total) {
            withFrameNanos { now -> elapsed += (now - last) / 1e9; last = now }
        }
        finish(completed = true)
    }

    val idx = BreathTimeline.indexAt(phases, elapsed.coerceAtLeast(0.0))
    val phase = phases.getOrNull(idx)
    val haptics = LocalHapticFeedback.current
    val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 35) }.getOrNull() }
    DisposableEffect(Unit) { onDispose { tone?.release() } }
    LaunchedEffect(idx, elapsed >= 0) {
        if (elapsed >= 0 && finished == null) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            if (!muted) tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
        }
    }

    BackHandler { finish(completed = false) }

    finished?.let { rec ->
        PracticeSummary(practice.name, rec, onCheckHrv = onCheckHrv, onDone = onClose)
        return
    }

    Column(Modifier.fillMaxSize().background(HealthColors.background).statusBarsPadding().navigationBarsPadding()) {
        // Top bar
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.s, vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { finish(completed = false) }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Stop and go back", tint = HealthColors.titleColor)
            }
            Text(practice.name, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold,
                maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(Space.s))
            Surface(shape = RoundedCornerShape(50), color = HealthColors.optimal.copy(alpha = 0.15f)) {
                Text("Cycle ${phase?.cycle ?: 1} of ${config.cycles}", color = HealthColors.optimal, fontSize = TypeScale.caption,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = Space.m, vertical = Space.xs))
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { showInfo = true }) {
                Icon(Icons.Outlined.Info, contentDescription = "About this practice", tint = HealthColors.subtitleColor)
            }
        }
        HorizontalDivider(color = HealthColors.divider)

        // Countdown + phase name (no rings around it)
        Spacer(Modifier.weight(1f))
        val color = if (phase?.type == BreathPhaseType.EXHALE || phase?.type == BreathPhaseType.HOLD_OUT) HealthColors.strained else HealthColors.teal
        val secondsLeft = if (elapsed < 0) ceil(-elapsed).toInt() else phase?.let { ceil(it.endSec - elapsed).toInt() } ?: 0
        Text(secondsLeft.toString().padStart(2, '0'), color = color, fontSize = 96.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"))
        Text(if (elapsed < 0) "Get ready" else if (paused) "Paused" else phase?.type?.label ?: "", color = color,
            fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(Space.xl))

        VLineGroovePacerCanvas(phases, elapsed, paused, practice.calming)

        Row(Modifier.fillMaxWidth().padding(horizontal = Space.xl, vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
            Text("Ratio ${phase?.let { BreathTimeline.ratioText(it.cycleSec) } ?: ""}", color = HealthColors.subtitleColor,
                fontSize = TypeScale.body, modifier = Modifier.weight(1f))
            Icon(Icons.Outlined.Timer, contentDescription = null, tint = HealthColors.subtitleColor, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Space.xs))
            val left = (total - elapsed.coerceAtLeast(0.0)).coerceAtLeast(0.0).toInt()
            Text("Time remaining: %02d:%02d".format(left / 60, left % 60), color = HealthColors.subtitleColor, fontSize = TypeScale.body,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
        }
        Spacer(Modifier.weight(1f))

        // Active mudra card
        mudras.getOrNull(mudraIndex)?.let { m ->
            Surface(onClick = { showMudraSteps = true }, shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground,
                border = BorderStroke(1.dp, HealthColors.cardBorder), modifier = Modifier.fillMaxWidth().padding(horizontal = Space.l)) {
                Row(Modifier.padding(Space.l), verticalAlignment = Alignment.CenterVertically) {
                    MudraIcon(m, HealthColors.bodyColor, size = 64.dp)
                    Spacer(Modifier.width(Space.l))
                    Column(Modifier.weight(1f)) {
                        Text("Active mudra (#${mudraIndex + 1}): ${m.name}", color = HealthColors.titleColor, fontSize = TypeScale.title,
                            fontWeight = FontWeight.SemiBold)
                        if (mudras.size > 1) {
                            val next = (mudraIndex + 1) % mudras.size
                            Spacer(Modifier.height(Space.s))
                            OutlinedButton(onClick = { mudraIndex = next }, contentPadding = PaddingValues(horizontal = Space.m),
                                border = BorderStroke(1.dp, HealthColors.cardBorder)) {
                                Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = HealthColors.subtitleColor, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(Space.xs))
                                Text("Tap for #${next + 1} ${mudras[next].name}", color = HealthColors.bodyColor, fontSize = TypeScale.caption, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(Space.l))

        // Controls
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.m), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            FilledTonalIconButton(onClick = { muted = !muted }, modifier = Modifier.size(56.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = HealthColors.innerSurface, contentColor = HealthColors.titleColor)) {
                Icon(if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (muted) "Sound off. Tap to turn on" else "Sound on. Tap to mute")
            }
            Button(onClick = { paused = !paused }, modifier = Modifier.height(56.dp).widthIn(min = 160.dp),
                colors = ButtonDefaults.buttonColors(containerColor = HealthColors.innerSurface, contentColor = HealthColors.titleColor)) {
                Icon(if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, contentDescription = null)
                Spacer(Modifier.width(Space.s))
                Text(if (paused) "Resume" else "Pause", fontSize = TypeScale.title)
            }
            FilledIconButton(onClick = { finish(completed = false) }, modifier = Modifier.size(56.dp), shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = HealthColors.danger, contentColor = androidx.compose.ui.graphics.Color.White)) {
                Icon(Icons.Filled.Stop, contentDescription = "Stop session")
            }
        }
    }

    if (showMudraSteps) mudras.getOrNull(mudraIndex)?.let { m -> MudraStepsDialog(m) { showMudraSteps = false } }
    if (showInfo) AlertDialog(
        onDismissRequest = { showInfo = false },
        confirmButton = { TextButton(onClick = { showInfo = false }) { Text("OK") } },
        title = { Text(practice.name) },
        text = {
            Text(practice.subtitle + ". Follow the dot: line going up = breathe in, flat on top = hold, going down = breathe out, " +
                "flat at the bottom = rest empty. If you feel dizzy or short of breath, stop and breathe normally.")
        }
    )
}

@Composable
fun MudraStepsDialog(m: Mudra, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    icon = { MudraIcon(m, HealthColors.teal, size = 72.dp) },
    title = { Text(m.name) },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Text(m.focus, color = HealthColors.subtitleColor)
            m.steps.forEachIndexed { i, s -> Text("${i + 1}. $s") }
        }
    }
)

