package com.pulsehrv.app.mobile.ui.reading

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.ChartMath
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.ui.charts.ChartTooltip
import com.pulsehrv.app.mobile.ui.charts.TipLine
import com.pulsehrv.app.mobile.ui.charts.crosshair
import com.pulsehrv.app.mobile.ui.charts.rememberAxisText
import com.pulsehrv.app.mobile.ui.charts.rememberScrubState
import com.pulsehrv.app.mobile.ui.charts.scrubGestures
import com.pulsehrv.app.mobile.ui.charts.scrubSemantics
import com.pulsehrv.app.mobile.ui.charts.xLabel
import com.pulsehrv.app.mobile.ui.charts.xTick
import com.pulsehrv.app.mobile.ui.charts.yGrid
import com.pulsehrv.app.mobile.ui.charts.yGutterPx
import com.pulsehrv.app.mobile.ui.charts.yLabels
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Beat intervals over the reading (tachogram): kept beats as a line, removed beats as grey dots,
 * RR interval (ms) up the side and elapsed time (0s, 60s, 120s…) along the bottom.
 * Tap or drag across it to read any single beat.
 */
const val TACHOGRAM_TAG = "tachogram"

@Composable
fun Tachogram(beats: List<Pair<Int, Int>>, kept: Set<Int>, tags: List<String>) {
    if (beats.size < 2) return
    val line = HealthColors.teal; val grey = HealthColors.captionColor
    val grid = HealthColors.divider; val cross = HealthColors.titleColor; val ring = HealthColors.cardBackground
    val axis = rememberAxisText()
    val density = LocalDensity.current
    val times = remember(beats) { ChartMath.elapsedSeconds(beats.map { it.second }) }
    val total = times.last().coerceAtLeast(1f)
    // Scale fitted to the clean beats, so one artefact (e.g. a missed beat at 1450 ms) doesn't flatten the trace.
    val ticks = remember(beats, kept) {
        val scaleOn = beats.filter { it.first in kept }.ifEmpty { beats }.map { it.second }
        ChartMath.niceTicks(scaleOn.min().toFloat(), scaleOn.max().toFloat(), 4)
    }
    val labels = remember(ticks) { yLabels(ticks, "ms") }
    val timeTicks = remember(total) { ChartMath.timeTicks(total) }
    val keptMean = remember(beats, kept) { beats.filter { it.first in kept }.map { it.second }.average().takeIf { !it.isNaN() }?.toFloat() }
    val left = yGutterPx(axis, labels)
    val endPad = with(density) { 8.dp.toPx() }
    var widthPx by remember { mutableIntStateOf(0) }
    val scrub = rememberScrubState(beats, kept)
    val pick = rememberUpdatedState { x: Float, w: Int ->
        ChartMath.nearestByValue((x - left) / (w - endPad - left).coerceAtLeast(1f) * total, times)
    }
    val desc = "Beat-to-beat intervals, mostly ${ticks.first().roundToInt()} to ${ticks.last().roundToInt()} ms, over " +
        "${total.toInt() / 60} minutes ${total.toInt() % 60} seconds. ${beats.size - kept.size} beats removed by the filter."
    val chartH = 170.dp

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth().height(chartH).onSizeChanged { widthPx = it.width }) {
            // Static trace: redrawn only when the beats change, not on every finger move.
            Canvas(Modifier.matchParentSize()) {
                val g = TachoGeo(size.width, size.height, left, endPad, axis.lineHeight.toFloat(), total, ticks)
                yGrid(axis, ticks, labels, g::y, left, g.right, grid)
                timeTicks.forEach { s ->
                    val tx = g.xAt(s.toFloat())
                    xTick(tx, g.bottom, grid)
                    xLabel(axis, "${s}s", tx, g.bottom + 6.dp.toPx(), 0f, size.width)
                }
                val path = Path()
                var started = false
                var prevSeq = Int.MIN_VALUE
                beats.forEachIndexed { i, (seq, ms) ->
                    val p = Offset(g.xAt(times[i]), g.y(ms.toFloat()))
                    if (seq in kept) {
                        // A gap in sequence numbers (beat dropped by the sensor) breaks the line, as it breaks RMSSD pairs.
                        if (!started || seq != prevSeq + 1) {
                            path.moveTo(p.x, p.y); started = true
                            drawCircle(line, 1.5.dp.toPx(), p)
                        } else path.lineTo(p.x, p.y)
                        prevSeq = seq
                    } else {
                        // Removed beats off the scale sit on its edge, so they stay visible.
                        drawCircle(grey, 3.dp.toPx(), Offset(p.x, p.y.coerceIn(g.top, g.bottom)))
                        started = false
                    }
                }
                drawPath(path, line, style = Stroke(1.5.dp.toPx()))
            }
            // Crosshair layer on top, which also takes the touches.
            Canvas(Modifier.matchParentSize().testTag(TACHOGRAM_TAG)
                .scrubSemantics(scrub, desc, beats.size, { true }, "beat")
                .scrubGestures(scrub, pick)) {
                val i = scrub.index ?: return@Canvas
                val g = TachoGeo(size.width, size.height, left, endPad, axis.lineHeight.toFloat(), total, ticks)
                crosshair(g.xAt(times[i]), g.y(beats[i].second.toFloat()).coerceIn(g.top, g.bottom), g.top, g.bottom, cross, ring)
            }
        }
        scrub.index?.let { i ->
            val (seq, ms) = beats.getOrNull(i) ?: return@let
            val xPx = left + times[i] / total * (widthPx - endPad - left)
            ChartTooltip(xPx, beatTip(i, beats.size, times[i], ms, seq in kept, keptMean, tags), scrub::clear)
        }
        Text("Tap or slide along the chart to read any beat.",
            color = HealthColors.captionColor, fontSize = TypeScale.caption)
    }
}

/** Shared layout maths so the trace and the crosshair line up exactly. */
private class TachoGeo(w: Float, h: Float, val left: Float, endPad: Float, labelH: Float, val total: Float, ticks: List<Float>) {
    val right = w - endPad
    val top = labelH / 2 + 4f
    val bottom = h - labelH - 8f
    private val lo = ticks.first(); private val hi = ticks.last().coerceAtLeast(lo + 1f)
    fun xAt(sec: Float) = left + sec / total * (right - left)
    fun y(v: Float) = bottom - (v - lo) / (hi - lo) * (bottom - top)
}

private fun beatTip(i: Int, n: Int, sec: Float, ms: Int, kept: Boolean, mean: Float?, tags: List<String>): List<TipLine> = buildList {
    add(TipLine("Beat ${i + 1} of $n · at ${ChartMath.clock(sec)}"))
    add(TipLine("RR interval: $ms ms", TipLine.Style.VALUE))
    add(TipLine("≈ ${(60_000f / ms).roundToInt()} bpm for this beat"))
    mean?.let {
        val d = (ms - it).roundToInt()
        add(TipLine(if (d == 0) "Same as average (${it.roundToInt()} ms)"
            else "${if (d > 0) "+" else "−"}${abs(d)} ms vs average (${it.roundToInt()} ms)"))
    }
    if (!kept) add(TipLine("Removed by the beat filter", color = HealthColors.moderate))
    if (tags.isNotEmpty()) add(TipLine("Tags: " + tags.joinToString(", ")))
}
