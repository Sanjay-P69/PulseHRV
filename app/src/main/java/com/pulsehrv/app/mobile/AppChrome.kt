package com.pulsehrv.app.mobile

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt

/** Title plus a single status chip. Connection details live in Settings. */
@Composable
fun SlimHeader(
    isConnected: Boolean,
    isMeasuring: Boolean,
    remainingSeconds: Int,
    isOnBody: Boolean,
    isCharging: Boolean,
    onStopMeasuring: () -> Unit,
    onConnect: () -> Unit
) {
    val (label, color) = when {
        isMeasuring -> "Measuring · ${remainingSeconds / 60}:${"%02d".format(remainingSeconds % 60)}" to HealthColors.teal
        !isConnected -> "Watch offline" to HealthColors.captionColor
        isCharging -> "Watch charging" to HealthColors.moderate
        !isOnBody -> "Watch off wrist" to HealthColors.moderate
        else -> "Watch connected" to HealthColors.optimal
    }
    Row(Modifier.fillMaxWidth().padding(vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) {
        PageTitle("PulseHRV", Modifier.weight(1f))
        Surface(
            onClick = if (isMeasuring) onStopMeasuring else onConnect,
            shape = RoundedCornerShape(50), color = color.copy(alpha = 0.14f),
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = if (isMeasuring) "$label. Tap to stop" else label }
        ) {
            Row(Modifier.padding(horizontal = Space.m, vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
                // The words carry the state; the dot is decoration, so colour is never the only cue.
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(color))
                Spacer(Modifier.width(Space.s))
                Text(label, color = color, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun OfflineBanner(onReconnect: () -> Unit) {
    Surface(shape = Corners.large, color = HealthColors.innerSurface, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = Space.l, end = Space.s, top = Space.s, bottom = Space.s), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Watch not connected", color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold, fontSize = TypeScale.body)
                Text("Numbers below are from your last sync.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            }
            TextButton(onClick = onReconnect, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Reconnect", color = HealthColors.teal, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** One hero number: latest Energy score with its state, compared with the personal baseline. */
@Composable
fun ScoreHeroCard(lastSession: MeasurementSession?, baseline: ReadingInsights.Baseline) {
    val b = baseline
    Surface(shape = Corners.large, color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        if (lastSession == null) {
            Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text("No readings yet", color = HealthColors.titleColor, fontWeight = FontWeight.Bold, fontSize = TypeScale.title)
                Text("Wear the watch snugly and tap the heart button to take a 3‑minute reading.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            }
            return@Surface
        }
        val state = ReadingInsights.scoreState(lastSession.energyWelltory.coerceIn(0, 100))
        val color = when (state.tone) {
            ReadingInsights.Tone.GOOD -> HealthColors.optimal
            ReadingInsights.Tone.MID -> HealthColors.moderate
            ReadingInsights.Tone.LOW -> HealthColors.strained
        }
        val score = lastSession.energyWelltory.coerceIn(0, 100)
        val sweep by animateFloatAsState(score / 100f * 300f, spring(), label = "score")
        val d = ReadingInsights.pct(lastSession.rmssdStandard, b.rmssd)
        Row(Modifier.padding(Space.l), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                val track = HealthColors.innerSurface
                Canvas(Modifier.fillMaxSize()) {
                    val st = Stroke(10.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(track, 120f, 300f, false, style = st)
                    drawArc(color, 120f, sweep, false, style = st)
                }
                Text("$score", color = HealthColors.titleColor, fontSize = TypeScale.display, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(Space.l))
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text("${toneSymbol(state.tone)} Energy · ${state.title}", color = color, fontWeight = FontWeight.Bold, fontSize = TypeScale.title)
                Text(
                    "RMSSD ${lastSession.rmssdStandard.roundToInt()} ms (${if (d >= 0) "+" else ""}$d% vs normal) · HR ${lastSession.heartRateAvg}",
                    color = HealthColors.bodyColor, fontSize = TypeScale.body
                )
                Text(ReadingInsights.recommendation(state), color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            }
        }
    }
}

/** Full-screen progress while a 3-minute reading runs, with live heart rate and Cancel. */
@Composable
fun MeasuringOverlay(remainingSeconds: Int, heartRate: Int, rmssd: Float, onCancel: () -> Unit, onHide: () -> Unit = {}, signalWeak: Boolean = false) {
    val trace = remember { mutableStateListOf<Float>() }
    LaunchedEffect(remainingSeconds) { if (rmssd > 0f) trace.add(rmssd) }
    Dialog(onDismissRequest = onHide, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, dismissOnBackPress = true)) {
        Surface(color = HealthColors.background, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.padding(Space.xl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("Measuring HRV", color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(Space.s))
                Text("Sit still, breathe normally and keep the watch snug.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
                Spacer(Modifier.height(Space.xl))
                // Scale by the reading's own length (180 s manual, 120 s morning): the first countdown seen is the total.
                var totalSec by remember { mutableIntStateOf(0) }
                if (remainingSeconds > totalSec) totalSec = if (remainingSeconds > 120) 180 else 120
                val total = totalSec.coerceAtLeast(1).toFloat()
                val progress by animateFloatAsState(1f - (remainingSeconds.coerceIn(0, totalSec) / total), spring(), label = "progress")
                Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
                    val track = HealthColors.innerSurface; val c = HealthColors.teal
                    Canvas(Modifier.fillMaxSize()) {
                        val st = Stroke(14.dp.toPx(), cap = StrokeCap.Round)
                        drawArc(track, -90f, 360f, false, style = st)
                        drawArc(c, -90f, 360f * progress, false, style = st)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${remainingSeconds / 60}:${"%02d".format(remainingSeconds % 60)}", color = HealthColors.titleColor, fontSize = TypeScale.hero, fontWeight = FontWeight.Bold)
                        Text(if (heartRate > 0) "$heartRate bpm" else "Finding pulse…", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
                    }
                }
                if (signalWeak) {
                    Spacer(Modifier.height(Space.s))
                    Surface(shape = RoundedCornerShape(12.dp), color = HealthColors.moderate.copy(alpha = 0.15f)) {
                        Text("⚠ Signal weak — tighten strap and keep your arm still",
                            color = HealthColors.moderate, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
                Spacer(Modifier.height(Space.l))
                // Live RMSSD: settles as beats accumulate; the final value is computed when the reading ends.
                Text(
                    if (trace.isEmpty()) "RMSSD appears after the first beats" else "RMSSD now ${trace.last().roundToInt()} ms",
                    color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold
                )
                if (trace.size >= 2) {
                    val line = HealthColors.teal
                    Canvas(Modifier.fillMaxWidth().height(90.dp).padding(horizontal = Space.s)) {
                        val hi = trace.max() * 1.1f; val lo = (trace.min() * 0.9f).coerceAtLeast(0f)
                        val step = size.width / 179f
                        val path = androidx.compose.ui.graphics.Path()
                        trace.forEachIndexed { i, v ->
                            val x = i * step; val y = size.height - (v - lo) / (hi - lo).coerceAtLeast(0.001f) * size.height
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, line, style = Stroke(2.5.dp.toPx()))
                    }
                    Text("Early values swing; they steady after about a minute.", color = HealthColors.captionColor, fontSize = TypeScale.caption)
                }
                Spacer(Modifier.height(Space.xl))
                OutlinedButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp).fillMaxWidth(0.6f)) {
                    Text("Cancel reading", color = HealthColors.strained)
                }
            }
        }
    }
}

/** One title style per level, used on every screen. */
@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.Bold, modifier = modifier)

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, color = HealthColors.titleColor, fontSize = TypeScale.section, fontWeight = FontWeight.Bold, modifier = modifier.padding(top = Space.s))

/** Shape that goes with each tone, so status never depends on colour alone. */
fun toneSymbol(t: ReadingInsights.Tone) = when (t) {
    ReadingInsights.Tone.GOOD -> "●"
    ReadingInsights.Tone.MID -> "◆"
    ReadingInsights.Tone.LOW -> "▲"
}
