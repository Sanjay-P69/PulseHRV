package com.pulsehrv.app.mobile.ui.charts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Tap a point on [chart] to see its values in a small card beside it; tap it again (or empty space
 * far from any point) to hide the card. Taps only, never drags, so a chart inside a pager or a
 * scrolling list still swipes and scrolls normally.
 *
 * [points] gives each data point's position in px for the chart's drawn size, using the same maths
 * the chart draws with. [lines] gives the card's text for a point: first line is the time.
 */
@Composable
fun TapToReadChart(
    key: Any?,
    points: Density.(Size) -> List<Offset>,
    lines: (Int) -> List<String>,
    chart: @Composable () -> Unit
) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var selected by remember(key) { mutableIntStateOf(-1) }
    var cardSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val pts = remember(size, points, density) {
        if (size == IntSize.Zero) emptyList() else with(density) { points(Size(size.width.toFloat(), size.height.toFloat())) }
    }
    val ring = HealthColors.titleColor
    Box(Modifier.fillMaxWidth().onSizeChanged { size = it }) {
        chart()
        Canvas(
            Modifier.matchParentSize().pointerInput(pts) {
                detectTapGestures { o ->
                    if (pts.isEmpty()) return@detectTapGestures
                    val i = pts.indices.minBy { abs(pts[it].x - o.x) }
                    val near = abs(pts[i].x - o.x) <= 32.dp.toPx()
                    selected = if (!near || i == selected) -1 else i
                    if (selected >= 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
        ) {
            pts.getOrNull(selected)?.let { p ->
                drawLine(ring.copy(alpha = 0.35f), Offset(p.x, 0f), Offset(p.x, size.height.toFloat()), 1.dp.toPx())
                drawCircle(ring, 6.dp.toPx(), p, style = Stroke(2.dp.toPx()))
            }
        }
        val p = pts.getOrNull(selected)
        val text = if (p != null) lines(selected) else emptyList()
        if (p != null && text.isNotEmpty()) {
            val gap = with(density) { 10.dp.toPx() }
            val x = (p.x - cardSize.width / 2f).coerceIn(0f, (size.width - cardSize.width).coerceAtLeast(0).toFloat())
            // Above the point when it fits, otherwise below it.
            val y = if (p.y - gap - cardSize.height >= 0f) p.y - gap - cardSize.height else p.y + gap
            Surface(
                shape = RoundedCornerShape(10.dp), color = HealthColors.innerSurface,
                border = BorderStroke(1.dp, HealthColors.cardBorder), shadowElevation = 3.dp,
                modifier = Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.onSizeChanged { cardSize = it }
            ) {
                Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    text.forEachIndexed { i, l ->
                        Text(l, color = if (i == 0) HealthColors.subtitleColor else HealthColors.titleColor,
                            fontSize = TypeScale.caption, fontWeight = if (i == 1) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

/** A value for a readout: whole numbers from 10 up, one decimal below. */
fun fmtValue(v: Float): String = if (v >= 10f) "${v.roundToInt()}" else "%.1f".format(v)
