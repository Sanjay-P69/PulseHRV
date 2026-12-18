package com.pulsehrv.app.mobile.ui.insight

import com.pulsehrv.app.mobile.ui.charts.revealChip
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import kotlinx.coroutines.launch
import com.pulsehrv.app.mobile.*
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.platform.LocalContext
import com.pulsehrv.app.mobile.ui.reading.*

private enum class Metric(val label: String, val unit: String, val value: (MeasurementSession) -> Float, val base: (ReadingInsights.Baseline) -> Float) {
    RMSSD("Recovery · RMSSD", "ms", { it.rmssdStandard }, { it.rmssd }),
    HR("Heart rate", "bpm", { it.heartRateAvg.toFloat() }, { it.hr }),
    STRESS("Stress", "%", { it.stressBaevsky.toFloat() }, { it.stress }),
    SDNN("SDNN", "ms", { it.sdnnStandard }, { it.sdnn }),
    PNN50("pNN50", "%", { it.pnn50Standard }, { it.pnn50 }),
    BREATH("Breathing", "/min", { it.breathingRateAvg }, { it.breathing })
}

/**
 * Data Insight: one date picker, a Day/Night switch, a metric chart against the personal
 * normal band, the daily briefing, and the readings as plain story cards.
 * Day = 06:00–22:00 of the selected date. Night = 22:00 the evening before to 06:00 of the selected date.
 */
@Composable
fun InsightScreen(
    modifier: Modifier = Modifier,
    packet: TelemetryPacket,
    onDeleteSession: (MeasurementSession) -> Unit = {},
    viewModel: InsightViewModel = viewModel(factory = InsightViewModel.Factory)
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current // the PDF's Open / Share dialog needs the screen
    val sessions = state.sessions
    val b = state.baseline
    val today = remember { ReadingTrends.dayStart(System.currentTimeMillis()) }
    val dates = remember(sessions) { insightDates(sessions, today) }
    var selectedDay by remember { mutableLongStateOf(today) }
    var night by remember { mutableStateOf(false) }
    var trends by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val metricPager = androidx.compose.foundation.pager.rememberPagerState(initialPage = Metric.RMSSD.ordinal) { Metric.values().size }
    val metric = Metric.values()[metricPager.currentPage]
    val scope = rememberCoroutineScope()
    var selectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(selectedDay, night) { selectMode = false; selectedIds = emptySet() }

    val day = remember(state, selectedDay, night) { insightDay(state, selectedDay, night) }
    val inWindow = day.readings
    val lowCount = day.lowQualityCount
    val briefing = day.briefing
    val chipFmt = remember { SimpleDateFormat("EEE d", Locale.getDefault()) }
    val monthFmt = remember { SimpleDateFormat("MMM yyyy", Locale.getDefault()) }
    val titleFmt = remember { SimpleDateFormat("EEEE d MMMM", Locale.getDefault()) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 168.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            PageTitle("Data Insights")
            Text(
                if (trends) "Last 7 or 30 days" else if (selectedDay == today) "Today" else titleFmt.format(Date(selectedDay)),
                color = HealthColors.subtitleColor, fontSize = TypeScale.body
            )
        }
        // Days / Trends switch
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(HealthColors.innerSurface).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(false to "Days", true to "Trends").forEach { (isTrends, label) ->
                    val sel = trends == isTrends
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(if (sel) HealthColors.cardBackground else Color.Transparent)
                            .clickable { trends = isTrends }.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (sel) HealthColors.titleColor else HealthColors.subtitleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        if (trends) {
            item { ReportSection(sessions, b, state.sleep, state.workouts, onExportPdf = { days -> viewModel.sharePeriodPdf(context, days) }) }
            item { TagEffectsCard(sessions) }
        } else {
        // Auto readings the watch skipped in the shown window, with the reason.
        item {
            LaunchedEffect(Unit) { viewModel.loadSkippedReadings() }
            if (day.skips.isNotEmpty()) Card { SkippedReadingsCard(day.skips) }
        }
        // Date picker
        item {
            // Days grouped by month: a month label ("Dec 2026") starts each month's run of day chips.
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                var lastMonth = ""
                dates.forEach { d ->
                    val month = monthFmt.format(Date(d))
                    if (month != lastMonth) {
                        if (lastMonth.isNotEmpty()) Spacer(Modifier.width(6.dp))
                        Text(month, color = HealthColors.captionColor, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold)
                        lastMonth = month
                    }
                    Pill(if (d == today) "Today" else chipFmt.format(Date(d)), d == selectedDay) { selectedDay = d }
                }
            }
        }
        // Day / Night switch
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(HealthColors.innerSurface).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(false to "Day  6 AM–10 PM", true to "Night before  10 PM–6 AM").forEach { (isNight, label) ->
                    val sel = night == isNight
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(if (sel) HealthColors.cardBackground else Color.Transparent)
                            .clickable { night = isNight }.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (sel) HealthColors.titleColor else HealthColors.subtitleColor, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        // Summary (night: the full Night Insight; day: the daily briefing)
        if (night) item {
            val n = remember(state, selectedDay) { nightSummary(state, selectedDay) }
            NightInsightSection(n, onExportPdf = if (n.points.isNotEmpty() || n.sleep != null) ({ viewModel.shareNightPdf(context, n) }) else null)
        } else item {
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Daily summary", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.weight(1f))
                    if (day.dayAll.isNotEmpty()) {
                        IconButton(onClick = { viewModel.shareDayPdf(context, day, packet) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Download, contentDescription = "Download day PDF", tint = HealthColors.subtitleColor, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                Text(briefing.headline, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Bold, lineHeight = 24.sp)
                Para("Night recovery", briefing.night)
                Para("Daytime", briefing.day)
                Para("Recommended", briefing.recommended)
            }
        }
        // Key figures (same metrics everywhere: readings, RMSSD, HR, stress); Night Insight has its own
        if (!night) item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("Readings", "${day.goodCount}", Modifier.weight(1f))
                Stat("RMSSD", day.rmssdAvg?.let { "$it ms" } ?: "–", Modifier.weight(1f))
                Stat("Heart rate", day.heartRateAvg?.let { "$it" } ?: "–", Modifier.weight(1f))
                Stat("Stress", day.stressAvg?.let { "$it%" } ?: "–", Modifier.weight(1f))
            }
            if (lowCount > 0) {
                Text(
                    "$lowCount low-quality ${if (lowCount == 1) "reading is" else "readings are"} shown below but left out of these averages.",
                    color = HealthColors.captionColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
        // Metric chips + chart
        item {
            val chipRow = androidx.compose.foundation.lazy.rememberLazyListState()
            LaunchedEffect(metricPager.currentPage) { chipRow.revealChip(metricPager.currentPage) }
            androidx.compose.foundation.lazy.LazyRow(state = chipRow, modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Metric.values().toList()) { m -> Pill(m.label, m == metric) { scope.launch { metricPager.animateScrollToPage(m.ordinal) } } }
            }
        }
        item {
            androidx.compose.foundation.pager.HorizontalPager(metricPager, Modifier.fillMaxWidth(), pageSpacing = 16.dp, verticalAlignment = Alignment.Top) { page ->
                MetricChart(inWindow, Metric.values()[page], b)
            }
            Spacer(Modifier.height(6.dp))
            PagerDots(Metric.values().size, metricPager.currentPage)
        }
        // Readings
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(
                    if (selectMode) "${selectedIds.size} selected" else "Measurements (${inWindow.size})",
                    Modifier.weight(1f)
                )
                if (inWindow.isNotEmpty()) {
                    if (selectMode) {
                        val allSel = inWindow.all { it.id in selectedIds }
                        TextButton(onClick = { selectedIds = if (allSel) emptySet() else inWindow.map { it.id }.toSet() }) {
                            Text(if (allSel) "Clear" else "Select all", color = HealthColors.teal)
                        }
                        TextButton(onClick = { if (selectedIds.isNotEmpty()) confirmDelete = true }, enabled = selectedIds.isNotEmpty()) {
                            Text("Delete", color = if (selectedIds.isNotEmpty()) HealthColors.strained else HealthColors.captionColor)
                        }
                        TextButton(onClick = { selectMode = false; selectedIds = emptySet() }) { Text("Done", color = HealthColors.subtitleColor) }
                    } else {
                        TextButton(onClick = { selectMode = true }) { Text("Select", color = HealthColors.teal) }
                    }
                }
            }
        }
        if (inWindow.isEmpty()) {
            item {
                Card {
                    Text(
                        if (night) "No readings in the night before this day. Turn on automatic readings (30 min, hourly or night mode) in Settings to track overnight recovery."
                        else "No daytime readings on this day.",
                        color = HealthColors.bodyColor, fontSize = TypeScale.body
                    )
                }
            }
        } else {
            item {
                StackedReadings(
                    readings = inWindow,
                    baseline = b,
                    history = state.sessions,
                    onExportPdf = { s -> viewModel.shareReadingPdf(context, s) },
                    onDelete = { s -> onDeleteSession(s) },
                    selectMode = selectMode,
                    selectedIds = selectedIds,
                    onToggleSelect = { s -> selectedIds = if (s.id in selectedIds) selectedIds - s.id else selectedIds + s.id },
                    onLongPress = { s -> selectMode = true; selectedIds = setOf(s.id) }
                )
            }
        }
        } // end Days
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${selectedIds.size} ${if (selectedIds.size == 1) "reading" else "readings"}?") },
            text = { Text("This permanently removes them from your history.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteReadings(selectedIds)
                    selectedIds = emptySet(); selectMode = false; confirmDelete = false
                }) { Text("Delete", color = HealthColors.strained) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder), modifier = Modifier.fillMaxWidth()
    ) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content) }
}

@Composable
private fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (selected) HealthColors.teal else HealthColors.innerSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(text, color = if (selected) HealthColors.onAccent else HealthColors.subtitleColor, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(HealthColors.cardBackground).padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        // Shrinks slightly instead of clipping ("Readings" was cut to "Reading" on narrow phones).
        Text(label, color = HealthColors.captionColor, maxLines = 1, softWrap = false,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = TypeScale.caption))
        Text(value, color = HealthColors.titleColor, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = TypeScale.title))
    }
}

@Composable
private fun Para(label: String, text: String) {
    Text(
        androidx.compose.ui.text.buildAnnotatedString {
            pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold, color = HealthColors.titleColor))
            append("$label. "); pop(); append(text)
        },
        color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 20.sp
    )
}

@Composable
private fun MetricChart(readings: List<MeasurementSession>, metric: Metric, b: ReadingInsights.Baseline) {
    val pts = readings.filter { metric.value(it) > 0f }.sortedBy { it.timestamp }
    val fmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val base = metric.base(b)
    val (bandLo, bandHi) = ReadingInsights.normalBand(metric.label, base, b)
    Card {
        Text(
            "${metric.label}" + if (base > 0f) "  ·  normal ${(bandLo).roundToInt()}–${(bandHi).roundToInt()} ${metric.unit}" else "",
            color = HealthColors.subtitleColor, fontSize = TypeScale.caption
        )
        if (pts.isEmpty()) {
            Text("No readings to chart.", color = HealthColors.bodyColor, fontSize = TypeScale.body)
            return@Card
        }
        val vals = pts.map(metric.value)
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
                    Offset(if (pts.size == 1) sz.width / 2 else (s.timestamp - t0).toFloat() / (t1 - t0) * sz.width,
                        plotH - (metric.value(s) - lo) / (hi - lo).coerceAtLeast(0.001f) * plotH)
                }
            },
            lines = { i ->
                val s = pts[i]
                listOfNotNull(
                    fmt.format(java.util.Date(s.timestamp)),
                    "${metric.label} ${com.pulsehrv.app.mobile.ui.charts.fmtValue(metric.value(s))} ${metric.unit}",
                    if (s.isLowQuality) "Low quality" else null
                )
            }
        ) {
        Canvas(Modifier.fillMaxWidth().height(178.dp)) {
            val plotH = size.height - 18.dp.toPx()
            fun x(t: Long) = if (pts.size == 1) size.width / 2 else (t - t0).toFloat() / (t1 - t0) * size.width
            fun y(v: Float) = plotH - (v - lo) / (hi - lo).coerceAtLeast(0.001f) * plotH
            if (base > 0f) drawRect(HealthColors.optimal.copy(alpha = 0.14f), Offset(0f, y(bandHi)), Size(size.width, y(bandLo) - y(bandHi)))
            val path = Path()
            pts.forEachIndexed { i, s -> if (i == 0) path.moveTo(x(s.timestamp), y(metric.value(s))) else path.lineTo(x(s.timestamp), y(metric.value(s))) }
            drawPath(path, HealthColors.titleColor, style = Stroke(width = 2.5.dp.toPx()))
            pts.forEach { s ->
                drawCircle(if (s.isLowQuality) HealthColors.captionColor else HealthColors.teal, 4.dp.toPx(), Offset(x(s.timestamp), y(metric.value(s))))
            }
            // Time under every reading so the scrolled chart stays readable
            val paint = android.graphics.Paint().apply { color = labelColor; textSize = 11.sp.toPx(); textAlign = android.graphics.Paint.Align.CENTER; isAntiAlias = true }
            val tf = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
            var lastX = -1000f
            pts.forEach { s -> val xx = x(s.timestamp).coerceIn(18.dp.toPx(), size.width - 18.dp.toPx()); if (xx - lastX > 44.dp.toPx()) { drawContext.canvas.nativeCanvas.drawText(tf.format(java.util.Date(s.timestamp)), xx, size.height - 2.dp.toPx(), paint); lastX = xx } }
        }
        }
        Text("Shaded band = your normal range. Grey dots = low-quality readings.", color = HealthColors.captionColor, fontSize = TypeScale.caption)
    }
}
