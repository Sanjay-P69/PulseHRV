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
