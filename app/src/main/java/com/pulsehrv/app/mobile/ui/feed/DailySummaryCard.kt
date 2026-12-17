package com.pulsehrv.app.mobile.ui.feed

import com.pulsehrv.app.mobile.ui.charts.revealChip
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt
import com.pulsehrv.app.mobile.ui.reading.NoteLine
import com.pulsehrv.app.mobile.ui.reading.PagerDots
import com.pulsehrv.app.mobile.*

@Composable
private fun BriefPara(label: String, text: String) = NoteLine(label, text)

/** Two parameters charted together; the progress view lets the user pick a pair. */
private data class MetricPair(val label: String, val a: Series, val b: Series)
private data class Series(val name: String, val unit: String, val value: (MeasurementSession) -> Float, val base: (ReadingInsights.Baseline) -> Float)

private val metricPairs = listOf(
    MetricPair("RMSSD & SDNN", Series("RMSSD", "ms", { it.rmssdStandard }, { it.rmssd }), Series("SDNN", "ms", { it.sdnnStandard }, { it.sdnn })),
    MetricPair("Heart rate & Breathing", Series("Heart rate", "bpm", { it.heartRateAvg.toFloat() }, { it.hr }), Series("Breathing", "/min", { it.breathingRateAvg }, { it.breathing })),
    MetricPair("Stress & Stress index", Series("Stress", "%", { it.stressBaevsky.toFloat() }, { it.stress }), Series("Baevsky SI", "", { it.baevskySi }, { it.si })),
    MetricPair("pNN50 & LF/HF", Series("pNN50", "%", { it.pnn50Standard }, { it.pnn50 }), Series("LF/HF", "", { it.lfHfRatio }, { 0f })),
    MetricPair("Energy & Coherence", Series("Energy", "/100", { it.energyWelltory.toFloat() }, { 0f }), Series("Coherence", "", { it.coherenceScore.toFloat() }, { 0f }))
)

/** Daily summary text and progress charts in one section. */
@Composable
fun DailySummaryProgressCard(
    todayMeasurements: List<MeasurementSession>,
    briefing: ReadingInsights.Briefing,
    baseline: ReadingInsights.Baseline,
    onExportDayPdf: () -> Unit,
    week: List<ReadingTrends.DayPoint> = emptyList(),
    footer: @Composable () -> Unit = {}
) {
    val b = baseline
    val brief = briefing
    val pager = androidx.compose.foundation.pager.rememberPagerState { metricPairs.size }
    val pairIdx = pager.currentPage
    val scope = rememberCoroutineScope()
    val pts = remember(todayMeasurements) { todayMeasurements.sortedBy { it.timestamp } }
    val date = remember { SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date()) }

    Surface(
        shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder), modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(date, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.weight(1f))
                IconButton(onClick = onExportDayPdf, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Download, contentDescription = "Export day PDF", tint = HealthColors.subtitleColor, modifier = Modifier.size(20.dp))
                }
            }
            Text(brief.headline, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Bold, lineHeight = 23.sp)
            BriefPara("Night recovery", brief.night)
            BriefPara("Daytime", brief.day)
            BriefPara("Recommended", brief.recommended)
            if (week.any { it.rmssd != null }) {
                HorizontalDivider(color = HealthColors.divider)
                WeekStrip(week, b.normal?.rmssd)
            }
            HorizontalDivider(color = HealthColors.divider)
            Text("Progress", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Bold)
            val chipRow = androidx.compose.foundation.lazy.rememberLazyListState()
            LaunchedEffect(pairIdx) { chipRow.revealChip(pairIdx) }
            androidx.compose.foundation.lazy.LazyRow(
                state = chipRow, modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(metricPairs.size) { i -> val p = metricPairs[i]
                    val sel = i == pairIdx
                    Box(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(if (sel) HealthColors.teal else HealthColors.innerSurface)
                            .clickable { scope.launch { pager.animateScrollToPage(i) } }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(p.label, color = if (sel) HealthColors.onAccent else HealthColors.subtitleColor, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
            androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxWidth(), pageSpacing = 16.dp, verticalAlignment = Alignment.Top) { page ->
                val pair = metricPairs[page]
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MiniSeriesChart(pts, pair.a, b, HealthColors.teal)
                    MiniSeriesChart(pts, pair.b, b, HealthColors.neutral)
                }
            }
            PagerDots(metricPairs.size, pairIdx)
            Text("Swipe the chart for the next pair. Shaded band = your normal range. Grey dots = low-quality readings.", color = HealthColors.captionColor, fontSize = TypeScale.caption)
            HorizontalDivider(color = HealthColors.divider)
            footer()
        }
    }
}

@Composable
private fun MiniSeriesChart(all: List<MeasurementSession>, series: Series, b: ReadingInsights.Baseline, lineColor: Color) {
    val pts = all.filter { series.value(it) > 0f }
    val fmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val base = series.base(b)
    val (bandLo, bandHi) = ReadingInsights.normalBand(series.name, base)
    val latest = pts.lastOrNull()?.let(series.value)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text(series.name, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(
                (latest?.let { if (it >= 10f) "${it.roundToInt()}" else "%.1f".format(it) } ?: "–") + " ${series.unit}" +
                    if (base > 0f) "  ·  normal ${(bandLo).roundToInt()}–${(bandHi).roundToInt()}" else "",
                color = HealthColors.subtitleColor, fontSize = TypeScale.caption
            )
        }
        if (pts.size < 2) {
            Text("Two or more readings today will draw this chart.", color = HealthColors.captionColor, fontSize = TypeScale.caption)
            return@Column
        }
        val vals = pts.map(series.value)
        val hi = maxOf(vals.max(), bandHi) * 1.08f
        val lo = (minOf(vals.min(), if (base > 0f) bandLo else vals.min()) * 0.92f).coerceAtLeast(0f)
        val t0 = pts.first().timestamp
        val t1 = maxOf(pts.last().timestamp, t0 + 1)
        val labelColor = HealthColors.captionColor.toArgb()
        com.pulsehrv.app.mobile.ui.charts.TapToReadChart(
            key = pts.size,
            points = { sz ->
                val plotH = sz.height - 18.dp.toPx()
                pts.map { s ->
                    Offset((s.timestamp - t0).toFloat() / (t1 - t0) * sz.width,
                        plotH - (series.value(s) - lo) / (hi - lo).coerceAtLeast(0.001f) * plotH)
                }
            },
            lines = { i ->
                val s = pts[i]
                listOfNotNull(
                    fmt.format(java.util.Date(s.timestamp)),
                    "${series.name} ${com.pulsehrv.app.mobile.ui.charts.fmtValue(series.value(s))} ${series.unit}",
                    if (s.isLowQuality) "Low quality" else null
                )
            }
        ) {
        Canvas(Modifier.fillMaxWidth().height(114.dp)) {
            val plotH = size.height - 18.dp.toPx()
            fun x(t: Long) = (t - t0).toFloat() / (t1 - t0) * size.width
            fun y(v: Float) = plotH - (v - lo) / (hi - lo).coerceAtLeast(0.001f) * plotH
            if (base > 0f) drawRect(HealthColors.optimal.copy(alpha = 0.14f), Offset(0f, y(bandHi)), Size(size.width, y(bandLo) - y(bandHi)))
            val path = Path()
            pts.forEachIndexed { i, s -> if (i == 0) path.moveTo(x(s.timestamp), y(series.value(s))) else path.lineTo(x(s.timestamp), y(series.value(s))) }
            drawPath(path, lineColor, style = Stroke(width = 2.5.dp.toPx()))
            pts.forEach { s -> drawCircle(if (s.isLowQuality) HealthColors.captionColor else lineColor, 3.5.dp.toPx(), Offset(x(s.timestamp), y(series.value(s)))) }
            // Time under every reading so the scrolled chart stays readable
            val paint = android.graphics.Paint().apply { color = labelColor; textSize = 11.sp.toPx(); textAlign = android.graphics.Paint.Align.CENTER; isAntiAlias = true }
            val tf = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
            var lastX = -1000f
            var lastHalf = 0f
            pts.forEach { s ->
                val label = tf.format(java.util.Date(s.timestamp))
                val half = paint.measureText(label) / 2f
                val xx = x(s.timestamp).coerceIn(half, size.width - half)
                // Skip a label that would touch the previous one
                if (xx - half > lastX + lastHalf + 8.dp.toPx()) { drawContext.canvas.nativeCanvas.drawText(label, xx, size.height - 2.dp.toPx(), paint); lastX = xx; lastHalf = half }
            }
        }
        }
    }
}
