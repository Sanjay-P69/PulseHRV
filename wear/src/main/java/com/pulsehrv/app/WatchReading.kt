package com.pulsehrv.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.Text

private val big = TextStyle(fontSize = 30.sp, lineHeight = 33.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
private val line = TextStyle(fontSize = 14.sp, lineHeight = 17.sp, fontFeatureSettings = "tnum")
private val strapInk = WatchTheme.stateBusy

/** The HRV line of a reading: one point every few seconds, once there is enough of the reading to mean something. Pure. */
object ReadingLine {
    private const val AFTER_SEC = 30
    private const val EVERY_MS = 4_000L
    private const val KEEP = 75

    fun add(list: List<Pair<Long, Int>>, t: Long, rmssd: Float, elapsedSec: Int): List<Pair<Long, Int>> =
        if (rmssd < 1f || elapsedSec < AFTER_SEC || (list.isNotEmpty() && t - list.last().first < EVERY_MS)) list
        else (list + (t to rmssd.toInt())).takeLast(KEEP)
}

/** What a breathing practice adds to the reading screen: a second ring, its time left, Pause and its own Stop. */
data class Breathing(val word: String?, val leftSec: Int, val totalSec: Int, val paused: Boolean, val onPause: () -> Unit, val onStop: () -> Unit,
    /** False when the practice is all that runs: the big time and the outer ring are then its own. */
    val beside: Boolean = true)

/**
 * The one screen for every HRV reading on the watch: by itself, automatic, with the strap, or with breathing.
 * The outer ring is the reading's progress; while breathing a second ring inside it is the practice time left.
 */
@Composable
internal fun ReadingScreen(
    progress: Float,
    time: String,
    status: String,
    bpm: Int,
    watch: List<Pair<Long, Int>>,
    strap: List<Pair<Long, Int>> = emptyList(),
    now: Long,
    signalWeak: Boolean = false,
    breathing: Breathing? = null,
    onStop: (() -> Unit)? = null
) {
    val teal = WatchTheme.primary
    val grey = WatchTheme.surfaceContainerHigh
    // Large text leaves no room for the clock and the line; the numbers stay.
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
    // Two rings need the buttons a little higher and closer, so the inner one stays readable.
    val two = breathing?.beside == true
    Box(Modifier.fillMaxSize().background(WatchTheme.background)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 5.dp.toPx()
            fun ring(inset: Float, done: Float, color: Color) {
                val box = Size(size.width - 2 * inset, size.height - 2 * inset)
                drawArc(grey, -90f, 360f, false, Offset(inset, inset), box, style = Stroke(w))
                if (done > 0f) drawArc(color, -90f, 360f * done.coerceAtMost(1f), false, Offset(inset, inset), box, style = Stroke(w, cap = StrokeCap.Round))
            }
            ring(w / 2 + 2.dp.toPx(), progress, teal)
            breathing?.takeIf { it.beside }?.let { ring(w * 1.5f + 4.dp.toPx(), if (it.totalSec > 0) it.leftSec.toFloat() / it.totalSec else 0f, WatchTheme.breath) }
        }
        Column(Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = if (two) 23.dp else 19.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!large) ClockText()
            Text(time, style = big, color = WatchTheme.onSurface)
            // Beside a reading the breath takes the place of the reading's own words, to leave room for the line.
            val beside = breathing?.takeIf { it.beside }
            val words = beside?.let { "${if (it.paused) "Paused" else it.word ?: "Breathe"} ${mmss(it.leftSec)}" } ?: status
            Text(listOfNotNull(bpm.takeIf { it > 0 }?.let { "\u2661 $it" }, if (signalWeak) "Weak signal" else words).joinToString("  "),
                style = line, color = if (signalWeak) WatchTheme.stateBusy else if (beside != null) WatchTheme.breath else WatchTheme.onSurfaceVariant, maxLines = 1)
            if (large) Spacer(Modifier.weight(1f)) else HrvGraph(watch, strap, teal, Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = if (two) 1.dp else 4.dp))
            HrvNumbers(watch, strap, now)
            Row(horizontalArrangement = Arrangement.spacedBy(if (two) 8.dp else 12.dp), modifier = Modifier.padding(top = 2.dp)) {
                if (breathing != null) {
                    Round(if (breathing.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (breathing.paused) "Resume" else "Pause", breathing.onPause)
                    // Stop shows only while paused, so a stray touch cannot end the practice.
                    if (breathing.paused) Round(Icons.Rounded.Stop, "Stop breathing", breathing.onStop)
                } else if (onStop != null) Round(Icons.Rounded.Stop, "Stop", onStop)
            }
        }
    }
}

/** The watch solid teal, the strap dashed amber; the strap only while the phone sends it. */
@Composable
private fun HrvGraph(watch: List<Pair<Long, Int>>, strap: List<Pair<Long, Int>>, teal: Color, modifier: Modifier) = Canvas(modifier) {
    val all = watch + strap
    if (all.size < 2) return@Canvas
    val from = all.minOf { it.first }; val span = (all.maxOf { it.first } - from).coerceAtLeast(1L)
    val lo = all.minOf { it.second }; val range = (all.maxOf { it.second } - lo).coerceAtLeast(10)
    listOf(Triple(watch, teal, null), Triple(strap, strapInk, PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())))).forEach { (points, color, dash) ->
        val path = Path()
        points.forEachIndexed { i, (t, v) ->
            val o = Offset((t - from).toFloat() / span * size.width, size.height - (v - lo).toFloat() / range * size.height)
            if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
        }
        drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash))
    }
}

@Composable
private fun HrvNumbers(watch: List<Pair<Long, Int>>, strap: List<Pair<Long, Int>>, now: Long) {
    fun fresh(list: List<Pair<Long, Int>>) = list.lastOrNull()?.takeIf { now - it.first < 20_000 }?.second
    val w = fresh(watch); val s = fresh(strap)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (w == null && s == null) Text("HRV in a moment", style = line, color = WatchTheme.onSurfaceVariant)
        else {
            w?.let { Text(if (s == null) "HRV $it ms" else "HRV $it", style = line, color = WatchTheme.primary) }
            s?.let { Text("Strap $it", style = line, color = strapInk) }
        }
    }
}

@Composable
private fun Round(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) =
    Box(Modifier.size(52.dp).clip(CircleShape).background(WatchTheme.primaryContainer).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = WatchTheme.primary, modifier = Modifier.size(28.dp))
    }
