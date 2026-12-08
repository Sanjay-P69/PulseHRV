package com.pulsehrv.app.mobile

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

private fun toneColor(t: ReadingInsights.Tone) = when (t) {
    ReadingInsights.Tone.GOOD -> HealthColors.optimal
    ReadingInsights.Tone.MID -> HealthColors.moderate
    ReadingInsights.Tone.LOW -> HealthColors.strained
}

@Composable
fun rememberBaseline(): ReadingInsights.Baseline {
    val all by MeasurementHistoryRepository.sessions.collectAsState()
    return remember(all) { ReadingInsights.baseline(all) }
}

@Composable
private fun Chip(text: String, color: Color) {
    Box(
        Modifier.clip(RoundedCornerShape(99.dp)).background(color.copy(alpha = 0.16f))
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) { Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
}

/** Reading card, option D: a plain sentence first, numbers underneath, full write-up on "Read more". */
@Composable
fun StoryReadingCardContent(
    session: MeasurementSession,
    onExportPdf: () -> Unit,
    onDelete: () -> Unit
) {
    val b = rememberBaseline()
    val state = remember(session, b) { ReadingInsights.state(session, b) }
    val color = toneColor(state.tone)
    var expanded by remember(session.id) { mutableStateOf(false) }
    val time = remember(session.timestamp) { SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(session.timestamp)) }
    val headline = when (state) {
        ReadingInsights.State.CALM -> "Calm and recovered. Your nervous system is in rest mode."
        ReadingInsights.State.BALANCED -> "Balanced. Calm and alert systems are in step."
        ReadingInsights.State.BUSY -> "Mildly busy. A little more alert than your usual."
        ReadingInsights.State.STRAINED -> "Strained. Your body is in fight-or-flight mode."
        ReadingInsights.State.LOW_RECOVERY -> "Low recovery. Your system is still catching up."
    }

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$time · ${session.getTriggerLabel()}" + if (session.isLowQuality) " · Low quality" else "",
                color = HealthColors.subtitleColor, fontSize = 13.sp, modifier = Modifier.weight(1f)
            )
            Chip(state.title, color)
            IconButton(onClick = onExportPdf, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Download, contentDescription = "Export PDF", tint = HealthColors.subtitleColor, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete reading", tint = HealthColors.subtitleColor, modifier = Modifier.size(18.dp))
            }
        }
        Text(headline, color = HealthColors.titleColor, fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 23.sp)
        Text(
            "RMSSD ${session.rmssdStandard.roundToInt()} ms · HR ${session.heartRateAvg} · Stress ${session.stressBaevsky}%",
            color = HealthColors.bodyColor, fontSize = 14.sp
        )
        TextButton(onClick = { expanded = true }, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp)) {
            Text("Read more", color = HealthColors.teal, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
        if (expanded) {
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { expanded = false },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp), color = HealthColors.cardBackground,
                    modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.88f)
                ) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("$time · ${session.getTriggerLabel()}", color = HealthColors.subtitleColor, fontSize = 13.sp)
                                Text(state.title, color = color, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            }
                            TextButton(onClick = { expanded = false }) { Text("Close", color = HealthColors.teal) }
                        }
                        ReadingWriteUp(session, b)
                    }
                }
            }
        }
    }
}

@Composable
fun ReadingWriteUp(session: MeasurementSession, b: ReadingInsights.Baseline) {
    val state = ReadingInsights.state(session, b)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val q = ReadingInsights.quality(session)
        Text("Reading precision · ${q.label}", color = HealthColors.titleColor, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(q.explain, color = HealthColors.bodyColor, fontSize = 14.sp, lineHeight = 20.sp)
        Text("Summary", color = HealthColors.titleColor, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(ReadingInsights.executiveSummary(session, b), color = HealthColors.bodyColor, fontSize = 14.sp, lineHeight = 20.sp)
        Text("Recommended", color = HealthColors.titleColor, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(ReadingInsights.recommendation(state), color = HealthColors.bodyColor, fontSize = 14.sp, lineHeight = 20.sp)
        HorizontalDivider(color = HealthColors.divider)
        ReadingInsights.parameterNotes(session, b).forEach { p ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(HealthColors.innerSurface).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row {
                    Text(p.name, color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(p.value, color = HealthColors.teal, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
                NoteLine("What it is", p.whatItIs)
                NoteLine("Physiology", p.physiology)
                NoteLine("Objective", p.objective)
                NoteLine("If low or off", p.ifOff)
            }
        }
        Text(
            if (b.isPersonal) "Compared with your own 7‑day normal." else "Compared with typical adult values until 7 days of readings exist.",
            color = HealthColors.captionColor, fontSize = 12.sp
        )
        Text("Wellness guidance, not a medical device. See a doctor about symptoms.", color = HealthColors.captionColor, fontSize = 12.sp)
    }
}

@Composable
private fun NoteLine(label: String, text: String) {
    Text(
        androidx.compose.ui.text.buildAnnotatedString {
            pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold, color = HealthColors.titleColor))
            append("$label. ")
            pop()
            append(text)
        },
        color = HealthColors.bodyColor, fontSize = 13.sp, lineHeight = 18.sp
    )
}

/** Progress status, option A: RMSSD through the day against the normal band. */
@Composable
fun ProgressDayCurveCard(todayMeasurements: List<MeasurementSession>) {
    val b = rememberBaseline()
    val pts = remember(todayMeasurements) {
        todayMeasurements.filter { it.rmssdStandard > 0f }.sortedBy { it.timestamp }
    }
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val bandLo = b.rmssd * 0.9f
    val bandHi = b.rmssd * 1.1f

    Surface(
        shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder), modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Progress status", color = HealthColors.titleColor, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                "Recovery (RMSSD) through the day. Shaded band = your normal range (${bandLo.roundToInt()}–${bandHi.roundToInt()} ms). Grey dots = low-quality readings.",
                color = HealthColors.subtitleColor, fontSize = 13.sp
            )
            if (pts.size < 2) {
                Text("Two or more readings today will draw your curve.", color = HealthColors.bodyColor, fontSize = 14.sp)
                return@Column
            }
            val maxV = maxOf(pts.maxOf { it.rmssdStandard }, bandHi) * 1.1f
            val minV = minOf(pts.minOf { it.rmssdStandard }, bandLo) * 0.9f
            val t0 = pts.first().timestamp
            val t1 = maxOf(pts.last().timestamp, t0 + 1)
            Canvas(Modifier.fillMaxWidth().height(150.dp)) {
                fun x(t: Long) = (t - t0).toFloat() / (t1 - t0) * size.width
                fun y(v: Float) = size.height - (v - minV) / (maxV - minV) * size.height
                drawRect(HealthColors.optimal.copy(alpha = 0.14f), Offset(0f, y(bandHi)), Size(size.width, y(bandLo) - y(bandHi)))
                val path = Path()
                pts.forEachIndexed { i, s -> if (i == 0) path.moveTo(x(s.timestamp), y(s.rmssdStandard)) else path.lineTo(x(s.timestamp), y(s.rmssdStandard)) }
                drawPath(path, HealthColors.titleColor, style = Stroke(width = 3.dp.toPx()))
                pts.forEach { s ->
                    val c = when {
                        s.isLowQuality -> HealthColors.captionColor
                        s.rmssdStandard < bandLo -> HealthColors.strained
                        s.rmssdStandard > bandHi -> HealthColors.optimal
                        else -> HealthColors.moderate
                    }
                    drawCircle(c, 4.dp.toPx(), Offset(x(s.timestamp), y(s.rmssdStandard)))
                }
            }
            Row {
                Text(fmt.format(Date(t0)), color = HealthColors.captionColor, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("Latest: " + fmt.format(Date(t1)), color = HealthColors.captionColor, fontSize = 12.sp)
            }
            val low = pts.minBy { it.rmssdStandard }
            val last = pts.last()
            val where = when {
                last.rmssdStandard < bandLo -> "below your normal band. Take a recovery break."
                last.rmssdStandard > bandHi -> "above your normal band. Well recovered."
                else -> "inside your normal band. Keep it steady."
            }
            val story = if (low.rmssdStandard < bandLo && low != last)
                "Dip at ${fmt.format(Date(low.timestamp))} (${low.rmssdStandard.roundToInt()} ms). Latest reading is $where"
            else "Latest reading (${last.rmssdStandard.roundToInt()} ms) is $where"
            Text(story, color = HealthColors.bodyColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Daily executive summary, option A: a text briefing that opens with overnight recovery. */
@Composable
fun DailyBriefingCard(todayMeasurements: List<MeasurementSession>, onExportDayPdf: () -> Unit) {
    val all by MeasurementHistoryRepository.sessions.collectAsState()
    val b = remember(all) { ReadingInsights.baseline(all) }
    val brief = remember(all, todayMeasurements, b) { ReadingInsights.dailyBriefing(todayMeasurements, all, b) }
    val date = remember { SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date()) }

    Surface(
        shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder), modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Daily summary · $date", color = HealthColors.subtitleColor, fontSize = 13.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = onExportDayPdf, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Download, contentDescription = "Export day PDF", tint = HealthColors.subtitleColor, modifier = Modifier.size(18.dp))
                }
            }
            Text(brief.headline, color = HealthColors.titleColor, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 25.sp)
            BriefPara("Night recovery", brief.night)
            BriefPara("Daytime", brief.day)
            BriefPara("Recommended", brief.recommended)
        }
    }
}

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
fun DailySummaryProgressCard(todayMeasurements: List<MeasurementSession>, onExportDayPdf: () -> Unit) {
    val all by MeasurementHistoryRepository.sessions.collectAsState()
    val b = remember(all) { ReadingInsights.baseline(all) }
    val brief = remember(all, todayMeasurements, b) { ReadingInsights.dailyBriefing(todayMeasurements, all, b) }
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
                Text("Daily summary · $date", color = HealthColors.subtitleColor, fontSize = 13.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = onExportDayPdf, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Download, contentDescription = "Export day PDF", tint = HealthColors.subtitleColor, modifier = Modifier.size(20.dp))
                }
            }
            Text(brief.headline, color = HealthColors.titleColor, fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 23.sp)
            BriefPara("Night recovery", brief.night)
            BriefPara("Daytime", brief.day)
            BriefPara("Recommended", brief.recommended)
            HorizontalDivider(color = HealthColors.divider)
            Text("Progress", color = HealthColors.titleColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            val chipRow = androidx.compose.foundation.lazy.rememberLazyListState()
            LaunchedEffect(pairIdx) { chipRow.animateScrollToItem((pairIdx - 1).coerceAtLeast(0)) }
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
                        Text(p.label, color = if (sel) HealthColors.onAccent else HealthColors.subtitleColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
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
            Text("Swipe the chart for the next pair. Shaded band = your normal range. Grey dots = low-quality readings.", color = HealthColors.captionColor, fontSize = 12.sp)
        }
    }
}

@Composable
private fun MiniSeriesChart(all: List<MeasurementSession>, series: Series, b: ReadingInsights.Baseline, lineColor: Color) {
    val pts = all.filter { series.value(it) > 0f }
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val base = series.base(b)
    val (bandLo, bandHi) = ReadingInsights.normalBand(series.name, base)
    val latest = pts.lastOrNull()?.let(series.value)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text(series.name, color = HealthColors.titleColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(
                (latest?.let { if (it >= 10f) "${it.roundToInt()}" else "%.1f".format(it) } ?: "–") + " ${series.unit}" +
                    if (base > 0f) "  ·  normal ${(bandLo).roundToInt()}–${(bandHi).roundToInt()}" else "",
                color = HealthColors.subtitleColor, fontSize = 13.sp
            )
        }
        if (pts.size < 2) {
            Text("Two or more readings today will draw this chart.", color = HealthColors.captionColor, fontSize = 13.sp)
            return@Column
        }
        val vals = pts.map(series.value)
        val hi = maxOf(vals.max(), bandHi) * 1.08f
        val lo = (minOf(vals.min(), if (base > 0f) bandLo else vals.min()) * 0.92f).coerceAtLeast(0f)
        val t0 = pts.first().timestamp
        val t1 = maxOf(pts.last().timestamp, t0 + 1)
        val labelColor = HealthColors.captionColor.toArgb()
        Box(Modifier.fillMaxWidth()) {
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
            val tf = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
            var lastX = -1000f
            pts.forEach { s -> val xx = x(s.timestamp).coerceIn(18.dp.toPx(), size.width - 18.dp.toPx()); if (xx - lastX > 44.dp.toPx()) { drawContext.canvas.nativeCanvas.drawText(tf.format(java.util.Date(s.timestamp)), xx, size.height - 2.dp.toPx(), paint); lastX = xx } }
        }
        }
    }
}

@Composable
internal fun PagerDots(count: Int, current: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        repeat(count) { i ->
            Box(Modifier.padding(horizontal = 3.dp).size(if (i == current) 8.dp else 6.dp).clip(RoundedCornerShape(50))
                .background(if (i == current) HealthColors.teal else HealthColors.captionColor.copy(alpha = 0.4f)))
        }
    }
}
