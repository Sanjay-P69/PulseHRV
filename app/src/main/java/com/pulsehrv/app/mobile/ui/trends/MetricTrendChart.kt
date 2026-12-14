package com.pulsehrv.app.mobile.ui.trends

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.ChartMath
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.PeriodReport
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.ReadingTrends
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.reportToneColor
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val TREND_CHART_TAG = "trend-chart"

/**
 * One metric's readings over the period as bars (colour + legend symbol = good / watch / low), with a
 * labelled value scale, date marks (first, middle, "Today"), the green personal-baseline band, the
 * period average (dashed) and morning readings joined by a line. Tap or slide along it: a crosshair
 * snaps to the nearest reading and a card shows its time, value, difference from baseline and tags.
 */
@Composable
fun MetricTrendChart(st: PeriodReport.MetricStats, pts: List<PeriodReport.Point>) {
    val band = st.band
    val unit = st.metric.unit
    val name = st.metric.label.substringAfter("· ")
    val axis = rememberAxisText()
    val density = LocalDensity.current
    val ticks = remember(pts, band) { ChartMath.niceTicks(0f, maxOf(pts.maxOf { it.value }, band?.high ?: 0f), 4) }
    val labels = remember(ticks, unit) { yLabels(ticks, unit) }
    val left = yGutterPx(axis, labels)
    val endPad = with(density) { 4.dp.toPx() }
    var widthPx by remember { mutableIntStateOf(0) }
    val scrub = rememberScrubState(pts)
    val pick = rememberUpdatedState { x: Float, w: Int ->
        val slot = (w - endPad - left) / pts.size
        ((x - left) / slot).toInt().coerceIn(0, pts.size - 1)
    }
    val tickFmt = remember { SimpleDateFormat("d MMM", Locale.getDefault()) }
    val timeFmt = remember { SimpleDateFormat("EEE d MMM, HH:mm", Locale.getDefault()) }
    val today = remember { ReadingTrends.dayStart(System.currentTimeMillis()) }
    val desc = "$name: ${pts.size} readings from ${PeriodReport.fmt(pts.minOf { it.value })} to ${PeriodReport.fmt(pts.maxOf { it.value })} $unit" +
        (band?.let { ", personal baseline ${PeriodReport.fmt(it.low)} to ${PeriodReport.fmt(it.high)}" } ?: "")
    val cross = HealthColors.titleColor; val ring = HealthColors.cardBackground

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BaselineLegend(band, unit)
        Box(Modifier.fillMaxWidth().height(170.dp).onSizeChanged { widthPx = it.width }) {
            // Static chart: redrawn only when the data changes, not on every finger move.
            BarsLayer(pts, st, ticks, labels, left, endPad, axis, tickFmt, today)
            // Crosshair layer on top, which also takes the touches.
            Canvas(Modifier.matchParentSize().testTag(TREND_CHART_TAG)
                .scrubSemantics(scrub, desc, pts.size, { true }, "reading")
                .scrubGestures(scrub, pick)) {
                val i = scrub.index ?: return@Canvas
                val g = geometry(size.width, size.height, left, endPad, axis.lineHeight.toFloat(), pts.size, ticks)
                crosshair(g.cx(i), g.y(pts[i].value), g.top, g.bottom, cross, ring)
            }
        }
        scrub.index?.let { i ->
            val p = pts.getOrNull(i) ?: return@let
            val slot = (widthPx - endPad - left) / pts.size
            ChartTooltip(left + (i + 0.5f) * slot, tip(p, st, name, timeFmt), scrub::clear)
        }
        Text("Bars: ● good  ◆ watch  ▲ low against your normal.  ┄ average" + if (pts.count { it.morning } >= 2) "  ━ morning" else "",
            color = HealthColors.captionColor, fontSize = TypeScale.caption)
        Text("Tap or slide along the chart to read any reading. Dot = best, ✕ = worst.",
            color = HealthColors.captionColor, fontSize = TypeScale.caption)
    }
}

/** Shared layout maths so the bars and the crosshair line up exactly. */
private class Geo(val left: Float, val slot: Float, val top: Float, val bottom: Float, val lo: Float, val hi: Float) {
    fun cx(i: Int) = left + (i + 0.5f) * slot
    fun y(v: Float) = bottom - (v - lo) / (hi - lo).coerceAtLeast(0.001f) * (bottom - top)
}

private fun geometry(w: Float, h: Float, left: Float, endPad: Float, labelH: Float, n: Int, ticks: List<Float>) =
    Geo(left, (w - endPad - left) / n, top = 16f + labelH / 2, bottom = h - labelH - 8f, lo = ticks.first(), hi = ticks.last())

@Composable
private fun BarsLayer(
    pts: List<PeriodReport.Point>, st: PeriodReport.MetricStats, ticks: List<Float>, labels: List<String>,
    left: Float, endPad: Float, axis: com.pulsehrv.app.mobile.ui.charts.AxisText, tickFmt: SimpleDateFormat, today: Long
) {
    val colors = ReadingInsights.Tone.values().associateWith { reportToneColor(it) }
    val avgC = HealthColors.subtitleColor; val morningC = HealthColors.teal; val markC = HealthColors.titleColor
    val grid = HealthColors.divider; val bandC = HealthColors.optimal.copy(alpha = 0.16f)
    Canvas(Modifier.fillMaxWidth().height(170.dp)) {
        val g = geometry(size.width, size.height, left, endPad, axis.lineHeight.toFloat(), pts.size, ticks)
        val right = size.width - endPad
        yGrid(axis, ticks, labels, g::y, left, right, grid)
        st.band?.let { b ->
            val top = g.y(b.high.coerceAtMost(g.hi)); val bot = g.y(b.low.coerceAtLeast(g.lo))
            drawRect(bandC, Offset(left, top), Size(right - left, bot - top))
        }
        val barW = (g.slot * 0.7f).coerceIn(2f, 28.dp.toPx())
        pts.forEachIndexed { i, p ->
            drawRect(colors.getValue(p.tone), Offset(g.cx(i) - barW / 2, g.y(p.value)), Size(barW, g.bottom - g.y(p.value)))
        }
        st.average?.let { a ->
            drawLine(avgC, Offset(left, g.y(a)), Offset(right, g.y(a)), 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
        }
        // Morning readings joined by a line, so the cleanest trend stands out.
        val morning = pts.withIndex().filter { it.value.morning }
        if (morning.size >= 2) {
            val path = Path()
            morning.forEachIndexed { k, (i, p) -> if (k == 0) path.moveTo(g.cx(i), g.y(p.value)) else path.lineTo(g.cx(i), g.y(p.value)) }
            drawPath(path, morningC, style = Stroke(2.dp.toPx()))
        }
        fun mark(p: PeriodReport.Point?, star: Boolean) {
            val i = pts.indexOf(p); if (i < 0) return
            val cx = g.cx(i); val cy = g.y(p!!.value) - 6.dp.toPx()
            if (star) drawCircle(markC, 3.3.dp.toPx(), Offset(cx, cy))
            else {
                val r = 4.dp.toPx(); val w = 1.5.dp.toPx()
                drawLine(markC, Offset(cx - r, cy - r), Offset(cx + r, cy + r), w); drawLine(markC, Offset(cx - r, cy + r), Offset(cx + r, cy - r), w)
            }
        }
        if (pts.size > 1) { mark(pts.firstOrNull { it == st.best }, true); mark(pts.firstOrNull { it == st.worst }, false) }
        // Date marks: first reading, middle reading, last ("Today" when it is today).
        val n = pts.size
        listOf(0, n / 2, n - 1).distinct().forEach { i ->
            xTick(g.cx(i), g.bottom, grid)
            val d = ReadingTrends.dayStart(pts[i].ts)
            xLabel(axis, if (d == today) "Today" else tickFmt.format(Date(pts[i].ts)), g.cx(i), g.bottom + 6.dp.toPx(), 0f, size.width)
        }
    }
}

/** "Personal baseline" key above the chart: a swatch matching the green band, and its range in words. */
@Composable
private fun BaselineLegend(band: ChartMath.Band?, unit: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (band != null) {
            Box(Modifier.size(width = 18.dp, height = 12.dp).clip(RoundedCornerShape(4.dp))
                .background(HealthColors.optimal.copy(alpha = 0.16f)).border(1.dp, HealthColors.optimal.copy(alpha = 0.5f), RoundedCornerShape(4.dp)))
            Text("Personal baseline: ${PeriodReport.fmt(band.low)}–${PeriodReport.fmt(band.high)} $unit (last 14 days)",
                color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
        } else {
            Text("Personal baseline appears after 7 days of readings.", color = HealthColors.captionColor, fontSize = TypeScale.caption)
        }
    }
}

private fun tip(p: PeriodReport.Point, st: PeriodReport.MetricStats, name: String, fmt: SimpleDateFormat): List<TipLine> {
    val m = st.metric
    val ref = st.band?.mean ?: st.average ?: p.value
    val delta = ChartMath.describeDelta(p.value, st.band, ref, m.higherIsBetter, m.unit)
    val tone = when {
        delta.contains("better") -> HealthColors.optimal
        delta.contains("worse") -> HealthColors.moderate
        else -> null
    }
    return buildList {
        add(TipLine(fmt.format(Date(p.ts)) + if (p.morning) " · morning" else ""))
        add(TipLine("$name: ${PeriodReport.fmt(p.value)} ${m.unit}", TipLine.Style.VALUE))
        add(TipLine(delta, color = tone))
        if (p == st.best) add(TipLine("● Best of the period")) else if (p == st.worst) add(TipLine("✕ Worst of the period"))
        if (p.tags.isNotEmpty()) add(TipLine("Tags: " + p.tags.joinToString(", ")))
    }
}
