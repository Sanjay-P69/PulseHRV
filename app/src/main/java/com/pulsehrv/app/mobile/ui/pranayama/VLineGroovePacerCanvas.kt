package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.BreathPhase
import com.pulsehrv.app.mobile.pranayama.BreathPhaseType
import com.pulsehrv.app.mobile.pranayama.BreathTimeline
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private const val ANCHOR = 0.45f
private const val SECONDS_ACROSS = 22f

/**
 * The breath line. Each cycle is a trapezoid (up = breathe in, flat top = hold, down = breathe out,
 * flat bottom = empty). It scrolls right to left under a fixed dot, like a chart recorder:
 * behind the dot is done, ahead of it is what's coming. The part of the current phase already
 * breathed wiggles gently (in/out) or lies still (holds).
 */
@Composable
fun VLineGroovePacerCanvas(
    phases: List<BreathPhase>,
    elapsedSec: Double,
    paused: Boolean,
    calming: Boolean,
    modifier: Modifier = Modifier
) {
    val idx = BreathTimeline.indexAt(phases, elapsedSec)
    val active = phases.getOrNull(idx)?.takeIf { elapsedSec >= 0 && elapsedSec < it.endSec }
    val isHold = active?.type == BreathPhaseType.HOLD_IN || active?.type == BreathPhaseType.HOLD_OUT
    val density = LocalDensity.current
    val amplitude by animateFloatAsState(
        targetValue = if (paused || isHold || active == null) 0f else with(density) { 5.dp.toPx() },
        animationSpec = tween(500), label = "groove amplitude"
    )
    val wave = rememberInfiniteTransition(label = "groove")
    val shift by wave.animateFloat(
        0f, (2 * PI).toFloat(),
        infiniteRepeatable(tween(if (calming) 2600 else 1400, easing = LinearEasing), RepeatMode.Restart),
        label = "groove phase"
    )
    val teal = HealthColors.teal
    val coral = HealthColors.strained
    val future = HealthColors.cardBorder
    val core = HealthColors.background
    val activeColor = if (active?.type == BreathPhaseType.EXHALE || active?.type == BreathPhaseType.HOLD_OUT) coral else teal

    fun levelAt(t: Double): Double {
        if (t < 0 || phases.isEmpty() || t >= phases.last().endSec) return 0.0
        return BreathTimeline.levelAt(phases[BreathTimeline.indexAt(phases, t)], t)
    }

    BoxWithConstraints(modifier.fillMaxWidth().height(210.dp)) {
        val w = with(density) { maxWidth.toPx() }
        val h = with(density) { maxHeight.toPx() }
        val topY = h * 0.40f
        val botY = h * 0.90f
        val anchorX = ANCHOR * w
        val pps = w / SECONDS_ACROSS
        fun x(t: Double) = anchorX + ((t - elapsedSec) * pps).toFloat()
        fun y(level: Double) = botY - (level * (botY - topY)).toFloat()
        val currentY = y(levelAt(elapsedSec))
        val activeStart = active?.startSec ?: elapsedSec

        Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Breathing guide line" }) {
            val strokePx = 7.dp.toPx()
            val corner = PathEffect.cornerPathEffect(14.dp.toPx())
            val tMin = elapsedSec - anchorX / pps
            val tMax = elapsedSec + (w - anchorX) / pps

            // Corner times (phase edges) between a and b, so straight segments are exact.
            fun polyline(a: Double, b: Double): Path {
                val ts = buildList {
                    add(a)
                    phases.forEach { if (it.startSec > a && it.startSec < b) add(it.startSec) }
                    phases.lastOrNull()?.endSec?.let { if (it > a && it < b) add(it) }
                    if (0.0 > a && 0.0 < b) add(0.0)
                    add(b)
                }.sorted()
                return Path().apply { ts.forEachIndexed { i, t -> if (i == 0) moveTo(x(t), y(levelAt(t))) else lineTo(x(t), y(levelAt(t))) } }
            }

            // 1. Upcoming: muted straight line from the dot to the right edge.
            drawPath(polyline(elapsedSec, tMax), future,
                style = Stroke(strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = corner))

            // 2. Done: teal → coral, fading out at the left edge.
            val doneEnd = x(activeStart).coerceAtLeast(1f)
            if (activeStart > tMin) {
                drawPath(polyline(tMin, activeStart),
                    Brush.horizontalGradient(0f to teal.copy(alpha = 0f), 0.3f to teal.copy(alpha = 0.8f), 1f to coral, startX = 0f, endX = doneEnd),
                    style = Stroke(strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = corner))
            }

            // 3. Current phase up to the dot: squiggle on in/out, still glowing line on holds.
            if (active != null) {
                val x0 = x(activeStart); val y0 = y(levelAt(activeStart))
                val x1 = anchorX; val y1 = currentY
                val len = hypot(x1 - x0, y1 - y0)
                if (len > 0.5f) {
                    val nx = -(y1 - y0) / len; val ny = (x1 - x0) / len
                    val wl = 26.dp.toPx()
                    val step = 2.dp.toPx()
                    val taper = 6.dp.toPx()
                    val path = Path()
                    var d = 0f
                    while (true) {
                        val f = d / len
                        val env = min(1f, min(d, len - d) / taper)
                        val off = amplitude * env * sin(2 * PI * d / wl - shift).toFloat()
                        val px = x0 + (x1 - x0) * f + nx * off; val py = y0 + (y1 - y0) * f + ny * off
                        if (d == 0f) path.moveTo(px, py) else path.lineTo(px, py)
                        if (d >= len) break
                        d = min(len, d + step)
                    }
                    if (isHold) drawPath(path, activeColor.copy(alpha = 0.25f), style = Stroke(strokePx * 2.4f, cap = StrokeCap.Round))
                    drawPath(path, activeColor, style = Stroke(strokePx * 0.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }

            // Playhead dot
            val dot = Offset(anchorX, currentY)
            drawCircle(activeColor.copy(alpha = 0.22f), radius = 14.dp.toPx(), center = dot)
            drawCircle(core, radius = 7.dp.toPx(), center = dot)
            drawCircle(activeColor, radius = 7.dp.toPx(), center = dot, style = Stroke(3.dp.toPx()))

            // Pointer tip of the cue pill
            if (active != null) {
                val tipY = currentY - 22.dp.toPx(); val baseY = currentY - 29.dp.toPx(); val half = 6.dp.toPx()
                drawPath(Path().apply { moveTo(anchorX - half, baseY); lineTo(anchorX + half, baseY); lineTo(anchorX, tipY); close() },
                    HealthColors.innerSurface)
            }
        }

        // Cue pill: 28 dp above the dot, kept inside the canvas edges.
        if (active != null) {
            val margin = with(density) { Space.s.toPx() }
            val lift = with(density) { 28.dp.toPx() }
            Layout(content = {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = HealthColors.innerSurface,
                    border = BorderStroke(1.dp, activeColor.copy(alpha = 0.5f))
                ) {
                    Row(Modifier.padding(horizontal = Space.m, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CueIcon(active.cue.route, activeColor)
                        Text(cueText(active), color = activeColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                    }
                }
            }) { measurables, constraints ->
                val pl = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    val px = (anchorX - pl.width / 2f).coerceIn(margin, (w - pl.width - margin).coerceAtLeast(margin))
                    val py = (currentY - lift - pl.height).coerceAtLeast(0f)
                    pl.place(px.toInt(), py.toInt())
                }
            }
        }
    }
}

/** "Hhhaa", "Left nostril", "Inhale", "Hold", "Empty"… */
fun cueText(p: BreathPhase): String = p.cue.sound ?: when (p.type) {
    BreathPhaseType.HOLD_IN -> "Hold"
    BreathPhaseType.HOLD_OUT -> "Empty"
    else -> p.cue.label.ifEmpty { p.type.label } + if (p.cue.route == com.pulsehrv.app.mobile.pranayama.CueRoute.MOUTH && p.cue.sound == null) " (mouth)" else ""
}
