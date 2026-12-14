package com.pulsehrv.app.mobile.ui.charts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import kotlin.math.roundToInt

/** Text tools shared by the chart axes: one measurer, the caption style, and the label gutter width. */
class AxisText(val measurer: TextMeasurer, val style: TextStyle) {
    fun width(s: String) = measurer.measure(s, style).size.width
    /** Height of one label line at the current font size (grows with the phone's text-size setting). */
    val lineHeight: Int by lazy { measurer.measure("0", style).size.height }
}

@Composable
fun rememberAxisText(): AxisText {
    val m = rememberTextMeasurer()
    val color = HealthColors.captionColor
    return remember(m, color) { AxisText(m, TextStyle(color = color, fontSize = TypeScale.caption)) }
}

/** Left gutter (px) wide enough for the widest Y label plus a small gap. */
@Composable
fun yGutterPx(axis: AxisText, labels: List<String>): Float {
    val gap = with(LocalDensity.current) { 6.dp.toPx() }
    return remember(axis, labels) { (labels.maxOfOrNull { axis.width(it) } ?: 0) + gap }
}

/** Y labels: plain numbers, with the unit on the top one ("60 ms") so the scale is never a guess. */
fun yLabels(ticks: List<Float>, unit: String): List<String> =
    ticks.mapIndexed { i, v -> v.roundToInt().toString() + if (i == ticks.lastIndex) " $unit" else "" }

/** Horizontal gridlines with their [labels] right-aligned in the gutter left of [left]. */
fun DrawScope.yGrid(axis: AxisText, ticks: List<Float>, labels: List<String>, y: (Float) -> Float, left: Float, right: Float, grid: Color) {
    val gap = 6.dp.toPx()
    ticks.forEachIndexed { i, t ->
        val yy = y(t)
        drawLine(grid, Offset(left, yy), Offset(right, yy), strokeWidth = 1.dp.toPx())
        val l = axis.measurer.measure(labels[i], axis.style)
        drawText(l, topLeft = Offset(left - gap - l.size.width, yy - l.size.height / 2f))
    }
}

/** A label under the chart centred on [x], kept inside [minX]..[maxX] so it is never cut off. */
fun DrawScope.xLabel(axis: AxisText, text: String, x: Float, top: Float, minX: Float, maxX: Float) {
    val l = axis.measurer.measure(text, axis.style)
    val lx = (x - l.size.width / 2f).coerceIn(minX, (maxX - l.size.width).coerceAtLeast(minX))
    drawText(l, topLeft = Offset(lx, top))
}

/** A short tick mark below the plot at [x]. */
fun DrawScope.xTick(x: Float, y: Float, color: Color) =
    drawLine(color, Offset(x, y), Offset(x, y + 4.dp.toPx()), strokeWidth = 1.dp.toPx())
