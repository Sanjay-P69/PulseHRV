package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.BreathPhase
import com.pulsehrv.app.mobile.pranayama.BreathPhaseType
import com.pulsehrv.app.mobile.pranayama.BreathTimeline
import com.pulsehrv.app.mobile.pranayama.CueRoute
import com.pulsehrv.app.mobile.ui.common.AppIcons

/** The dot stands at this share of the width; the line moves past it. */
private const val ANCHOR = 0.385f
private const val SECONDS_ACROSS = 19.5f

/** The breath line's height at [t], 0 (empty) to 1; short breaths stay small. */
internal fun heightAt(phases: List<BreathPhase>, t: Double): Double {
    if (t <= 0 || phases.isEmpty() || t >= phases.last().endSec) return 0.0
    val p = phases[BreathTimeline.indexAt(phases, t)]
    return BreathTimeline.levelAt(p, t) * BreathTimeline.peakOf(p)
}

/**
 * The times where the line between [a] and [b] turns: both ends, each phase end, and the start of the first
 * breath. Without that last one the line slants from the left edge straight to the top of the first in-breath.
 */
internal fun lineCorners(phases: List<BreathPhase>, a: Double, b: Double): List<Double> =
    (listOf(a, 0.0) + phases.map { it.endSec } + b).filter { it in a..b }.distinct().sorted()

/** What the cue shows: one word, a picture of the nostrils or of the mouth's shape, and the sound (Hmm, Haa) if there is one. */
internal data class Cue(val word: String, val sound: String?, val icon: ImageVector, val spoken: String)

internal fun cueOf(p: BreathPhase): Cue {
    val side = when (p.cue.route) { CueRoute.LEFT_NOSTRIL -> "left"; CueRoute.RIGHT_NOSTRIL -> "right"; else -> null }
    val sound = p.cue.sound.orEmpty()
    val (icon, how) = when {
        p.type == BreathPhaseType.HOLD_IN || p.type == BreathPhaseType.HOLD_OUT || p.type == BreathPhaseType.REST -> AppIcons.hold to ""
        side == "left" -> CueIcons.noseLeft to " through the left nostril, right one closed with the thumb"
        side == "right" -> CueIcons.noseRight to " through the right nostril, left one closed with the ring finger"
        sound.startsWith("Hm") -> CueIcons.hum to " humming with the lips closed"
        p.cue.route != CueRoute.MOUTH -> CueIcons.nose to " through the nose"
        p.cue.tongueOut -> CueIcons.lion to " with the mouth wide open and tongue out"
        sound.startsWith("Om") -> CueIcons.om to " with a round mouth"
        sound.startsWith("Ss") -> CueIcons.curledTongue to " through a curled tongue"
        sound.startsWith("Whoosh") -> CueIcons.blow to " blowing through pursed lips"
        sound.startsWith("Ha") || sound.startsWith("Hh") -> CueIcons.sigh to " with the mouth open"
        else -> CueIcons.mouth to " through softly parted lips"
    }
    val shown = side ?: p.cue.sound?.takeIf { it != "In" && it != "Out" }
    return Cue(p.type.label, shown, icon, p.type.label + how + (p.cue.sound?.let { ", $it" } ?: ""))
}
/**
 * The breath line moves slowly from right to left under a dot that rides it: up is in, flat is a hold, down
 * is out. The cue sits on the dot and goes up and down with it, always naming the present action.
 */
@Composable
fun BreathWave(phases: List<BreathPhase>, elapsedSec: Double, paused: Boolean, modifier: Modifier = Modifier,
               /** False when the word already stands large above the line: the cue then shows only the picture and the sound. */
               showWord: Boolean = true) {
    val now = elapsedSec.coerceAtLeast(0.0)
    val active = phases.getOrNull(BreathTimeline.indexAt(phases, now))
    val done = HealthColors.teal; val ahead = HealthColors.divider; val paper = HealthColors.background
    val cue = active?.let(::cueOf)
    val word = when { elapsedSec < 0 -> "Get ready"; paused -> "Paused"; else -> cue?.word ?: "" }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val w = with(density) { maxWidth.toPx() }; val h = with(density) { maxHeight.toPx() }
        val pill = with(density) { 76.dp.toPx() }; val gap = with(density) { 20.dp.toPx() }
        val bottom = h - with(density) { 14.dp.toPx() }
        // On a short screen the line keeps room to move rather than turning flat or upside down.
        val top = (pill + gap).coerceAtMost(bottom - with(density) { 48.dp.toPx() })
        val anchor = w * ANCHOR; val pps = w / SECONDS_ACROSS
        fun x(t: Double) = anchor + ((t - elapsedSec) * pps).toFloat()
        fun y(level: Double) = (bottom - level * (bottom - top)).toFloat()
        val dotY = y(heightAt(phases, elapsedSec))
        Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
            val stroke = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val from = elapsedSec - anchor / pps - 1; val to = elapsedSec + (w - anchor) / pps + 1
            fun line(a: Double, b: Double) = Path().apply {
                moveTo(x(a), y(heightAt(phases, a)))
                // Each phase ends at its own height, so stages of different size join without a jump.
                lineCorners(phases, a, b).drop(1).forEach { t -> lineTo(x(t), y(heightAt(phases, if (t < b) t - 1e-6 else t))) }
            }
            // The line stops with the last breath: no flat tail after the final set.
            val end = (phases.lastOrNull()?.endSec ?: 0.0) - 1e-6
            if (elapsedSec < end) drawPath(line(elapsedSec, minOf(to, end)), ahead, style = stroke)
            drawPath(line(from, minOf(elapsedSec, end)), done, style = stroke)
            val dot = Offset(anchor, dotY)
            drawCircle(paper, 14.dp.toPx(), dot)
            drawCircle(done, 11.dp.toPx(), dot, style = Stroke(5.dp.toPx()))
        }
        Layout(content = {
            Surface(shape = CircleShape, color = done, contentColor = HealthColors.onAccent, modifier = Modifier.clearAndSetSemantics { contentDescription = if (paused || elapsedSec < 0) word else cue?.spoken ?: "" }) {
                val sound = cue?.sound?.takeIf { !paused && elapsedSec >= 0 }
                Row(Modifier.height(76.dp).padding(start = 3.dp, end = if (showWord || sound != null) 20.dp else 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(70.dp).clip(CircleShape).background(HealthColors.onAccent), contentAlignment = Alignment.Center) {
                        Icon(if (paused || cue == null) AppIcons.hold else cue.icon, null, tint = done, modifier = Modifier.size(58.dp))
                    }
                    if (showWord) Text(word, fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(start = 10.dp))
                    sound?.let { Text(it, fontSize = TypeScale.headline, maxLines = 1, modifier = Modifier.padding(start = if (showWord) 8.dp else 10.dp)) }
                }
            }
        }) { items, limits ->
            val p = items.first().measure(limits.copy(minWidth = 0, minHeight = 0))
            layout(limits.maxWidth, limits.maxHeight) {
                val left = (anchor - 38.dp.toPx()).coerceIn(8.dp.toPx(), (w - p.width - 8.dp.toPx()).coerceAtLeast(8.dp.toPx()))
                p.place(left.toInt(), (dotY - gap - p.height).coerceAtLeast(0f).toInt())
            }
        }
    }
}
