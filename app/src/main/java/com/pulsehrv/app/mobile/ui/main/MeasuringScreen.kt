package com.pulsehrv.app.mobile.ui.main

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.ui.common.*
import com.pulsehrv.app.mobile.ui.today.stateColor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** What the measuring screen shows: the running reading, the wait for its result, or the result. */
internal sealed interface Measuring {
    data class Running(val secondsLeft: Int, val totalSec: Int, val heartRate: Int, val weakSignal: Boolean) : Measuring
    data object Working : Measuring
    data class Done(val reading: MeasurementSession, val baseline: ReadingInsights.Baseline) : Measuring
}

/** A reading with the watch, over the whole screen. Back never stops it: it asks first, and the reading goes on meanwhile. */
@Composable
internal fun MeasuringDialog(state: Measuring, onStop: () -> Unit, onHide: () -> Unit, onSee: (MeasurementSession) -> Unit) {
    var ask by remember { mutableStateOf(false) }
    fun back() { if (state is Measuring.Running) ask = true else onHide() }
    Dialog(onDismissRequest = ::back, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false)) {
        com.pulsehrv.app.mobile.MatchBars()
        Surface(color = HealthColors.background, modifier = Modifier.fillMaxSize()) { MeasuringContent(state, ::back, onSee) }
    }
    if (ask && state is Measuring.Running) StopQuestion(state, onKeep = { ask = false }, onHide = { ask = false; onHide() }, onStop = { ask = false; onStop() })
}

private fun t(sec: Int) = "%d:%02d".format(sec / 60, sec % 60)

@Composable
private fun StopQuestion(s: Measuring.Running, onKeep: () -> Unit, onHide: () -> Unit, onStop: () -> Unit) = AlertDialog(
    onDismissRequest = onKeep, title = { Text("Stop the reading?") },
    text = { Text("It's at ${t(s.totalSec - s.secondsLeft)} of ${t(s.totalSec)} and still measuring. If you stop, it won't be saved.", fontSize = TypeScale.body) },
    confirmButton = {
        Column(horizontalAlignment = Alignment.End) {
            TextButton(onClick = onKeep) { Text("Keep measuring", fontWeight = FontWeight.SemiBold) }
            TextButton(onClick = onHide) { Text("Use the app while it measures") }
            TextButton(onClick = onStop) { Text("Stop", color = HealthColors.danger) }
        }
    })

@Composable
internal fun MeasuringContent(state: Measuring, onBack: () -> Unit = {}, onSee: (MeasurementSession) -> Unit = {}) = Column(Modifier.fillMaxSize().systemBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
    BackBar("Reading with the watch", onBack, strong = true)
    Spacer(Modifier.weight(1f))
    val done = state as? Measuring.Done
    val word = done?.let { ReadingInsights.state(it.reading, it.baseline) }
    Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
        val fill = when (state) { is Measuring.Running -> 1f - state.secondsLeft / state.totalSec.coerceAtLeast(1).toFloat(); else -> 1f }
        SlowShape(moving = state is Measuring.Running, color = if (done != null) HealthColors.teal else HealthColors.measure, fill = fill, water = HealthColors.teal)
        // The water passes behind the time: it keeps its own solid backing, so every digit stays readable.
        val ink = if (done != null) HealthColors.onAccent else HealthColors.onMeasure
        Column(Modifier.clip(RoundedCornerShape(28.dp)).background(if (done != null) HealthColors.teal else HealthColors.measure).padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            val (big, small) = when (state) {
                is Measuring.Running -> t(state.secondsLeft) to "left of ${t(state.totalSec)}"
                Measuring.Working -> "…" to "working it out"
                is Measuring.Done -> if (state.reading.isLowQuality) "–" to "not clear" else "${state.reading.rmssdStandard.roundToInt()}" to "ms HRV"
            }
            Text(big, color = ink, fontSize = if (done != null) TypeScale.count else TypeScale.hero, fontWeight = FontWeight.Medium, style = TextStyle(fontFeatureSettings = "tnum"))
            Text(small, color = ink, fontSize = TypeScale.body, style = TextStyle(fontFeatureSettings = "tnum"))
        }
    }
    Spacer(Modifier.height(32.dp))
    val (title, hint) = when (state) {
        is Measuring.Running -> "Sit still" to "Rest your arm on your lap and breathe normally. The watch is counting your beats."
        Measuring.Working -> "Almost there" to "The watch is sending your reading."
        is Measuring.Done -> if (state.reading.isLowQuality) "Not clear" to "Too many beats were unclear. Wear the watch snugly, keep still and try again."
            else word!!.title to ReadingInsights.placeText(state.reading, state.baseline)
    }
    Text(title, color = if (word != null && !done.reading.isLowQuality) stateColor(word) else HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.Medium)
    Text(hint, color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 24.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 36.dp, vertical = 6.dp))
    if (state is Measuring.Running) Row(Modifier.padding(top = 14.dp, start = 24.dp, end = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        val color = if (state.weakSignal) HealthColors.moderate else HealthColors.subtitleColor
        Icon(AppIcons.heart, null, tint = color, modifier = Modifier.size(20.dp))
        val beat = if (state.heartRate > 0) "Heart rate ${state.heartRate}\u00A0bpm" else "Finding your pulse"
        Text("$beat · " + if (state.weakSignal) "weak signal, tighten the strap" else if (state.heartRate > 0) "good signal" else "keep still", color = color, fontSize = TypeScale.body, modifier = Modifier.padding(start = 8.dp))
    }
    Spacer(Modifier.weight(1.2f))
    if (done != null) MainButton("See the reading", Modifier.padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) { onSee(done.reading) }
}

/**
 * A soft shape that slowly turns and changes, and fills with water from the bottom as the reading goes on ([fill], 0 to 1).
 * The water's surface moves gently; when it is full the reading is done.
 */
@Composable
private fun SlowShape(moving: Boolean, color: androidx.compose.ui.graphics.Color, fill: Float = 0f, water: androidx.compose.ui.graphics.Color = color) {
    val clock = rememberInfiniteTransition(label = "shape")
    val a by clock.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(24_000, easing = LinearEasing)), label = "turn")
    val swell by animateFloatAsState(if (moving) 1f else 0f, tween(800), label = "swell")
    Canvas(Modifier.fillMaxSize()) {
        val r = size.minDimension / 2 * 0.9f
        val p = Path()
        for (i in 0..120) {
            val th = i / 120f * 2 * PI.toFloat()
            val k = 1f + swell * (0.055f * sin(3 * th + a) + 0.045f * cos(2 * th - 2 * a))
            val o = Offset(center.x + r * k * cos(th), center.y + r * k * sin(th))
            if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y)
        }
        p.close(); drawPath(p, color)
        if (fill > 0f && fill < 1f) clipPath(p) {
            val level = size.height * (1f - fill)
            val w = Path().apply {
                moveTo(0f, size.height); lineTo(0f, level)
                for (i in 0..60) { val x = i / 60f * size.width; lineTo(x, level + 6.dp.toPx() * sin(x / size.width * 4 * PI.toFloat() + 3 * a)) }
                lineTo(size.width, size.height); close()
            }
            drawPath(w, water)
        }
    }
}
