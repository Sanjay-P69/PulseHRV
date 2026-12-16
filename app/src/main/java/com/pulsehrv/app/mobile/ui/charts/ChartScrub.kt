package com.pulsehrv.app.mobile.ui.charts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Touch-to-inspect for a chart: tap or drag sideways and the nearest point is selected.
 * Only horizontal drags are claimed, so the screen still scrolls up and down normally.
 * [xs] are the points' x positions in px (as drawn); [selected] is the chosen index, or -1.
 */
fun Modifier.scrub(xs: () -> List<Float>, onSelect: (Int) -> Unit): Modifier = this
    .pointerInput(Unit) { detectTapGestures { o -> onSelect(nearest(xs(), o.x)) } }
    .pointerInput(Unit) {
        detectHorizontalDragGestures(
            onDragStart = { o -> onSelect(nearest(xs(), o.x)) },
            onHorizontalDrag = { change, _ -> change.consume(); onSelect(nearest(xs(), change.position.x)) }
        )
    }

private fun nearest(xs: List<Float>, x: Float): Int =
    if (xs.isEmpty()) -1 else xs.indices.minBy { abs(xs[it] - x) }

/** Remembers the selected index and gives a light tick each time it moves to a new point. */
@Composable
fun rememberScrubIndex(key: Any?): MutableIntState {
    val idx = remember(key) { mutableIntStateOf(-1) }
    val haptic = LocalHapticFeedback.current
    var last by remember(key) { mutableIntStateOf(-1) }
    LaunchedEffect(idx.intValue) {
        if (idx.intValue >= 0 && idx.intValue != last) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        last = idx.intValue
    }
    return idx
}

/**
 * The chart with a readout card above it. The card follows the finger but is kept inside the
 * chart's width, so it is never cut off at the screen edge.
 */
@Composable
fun ScrubbedChart(selectedX: Float?, lines: List<String>, chart: @Composable () -> Unit) {
    var width by remember { mutableIntStateOf(0) }
    var cardW by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    Column(Modifier.fillMaxWidth().onSizeChanged { width = it.width }) {
        Box(Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            if (selectedX != null && lines.isNotEmpty()) {
                val x = (selectedX - cardW / 2f).coerceIn(0f, (width - cardW).coerceAtLeast(0).toFloat())
                Surface(
                    shape = RoundedCornerShape(10.dp), color = HealthColors.innerSurface,
                    border = BorderStroke(1.dp, HealthColors.cardBorder),
                    modifier = Modifier.offset { IntOffset(x.roundToInt(), 0) }.onSizeChanged { cardW = it.width }
                        .widthIn(max = with(density) { (width * 0.8f).toDp() })
                ) {
                    Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        lines.forEachIndexed { i, l ->
                            Text(l, color = if (i == 0) HealthColors.subtitleColor else HealthColors.titleColor,
                                fontSize = TypeScale.caption, fontWeight = if (i == 1) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                }
            } else {
                Text("Tap or slide along the chart to see exact values.", color = HealthColors.captionColor, fontSize = TypeScale.caption)
            }
        }
        chart()
    }
}

/** Y-axis labels and faint gridlines at [ticks], drawn inside the plot's left edge. */
fun DrawScope.yGrid(ticks: List<Float>, y: (Float) -> Float, label: (Float) -> String, textPx: Float) {
    val grid = HealthColors.divider
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = HealthColors.captionColor.toArgb(); textSize = textPx
    }
    ticks.forEach { t ->
        val yy = y(t)
        drawLine(grid, androidx.compose.ui.geometry.Offset(0f, yy), androidx.compose.ui.geometry.Offset(size.width, yy), 1f)
        drawContext.canvas.nativeCanvas.drawText(label(t), 2f, yy - 3f, paint)
    }
}

/** Three "nice" tick values spanning lo..hi. */
fun niceTicks(lo: Float, hi: Float): List<Float> {
    val raw = (hi - lo) / 3f
    val steps = listOf(1f, 2f, 5f, 10f, 20f, 25f, 50f, 100f, 200f, 250f, 500f)
    val step = steps.firstOrNull { it >= raw } ?: raw
    val start = kotlin.math.ceil(lo / step) * step
    return generateSequence(start) { it + step }.takeWhile { it <= hi }.toList()
}
