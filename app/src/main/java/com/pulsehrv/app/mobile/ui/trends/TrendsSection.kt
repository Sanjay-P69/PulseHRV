package com.pulsehrv.app.mobile.ui.trends

import com.pulsehrv.app.mobile.ui.charts.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import com.pulsehrv.app.mobile.*

private enum class TrendMetric(val label: String, val unit: String, val pick: (ReadingTrends.DayPoint) -> Float?, val base: (ReadingInsights.Baseline) -> Float, val higherIsBetter: Boolean, val normal: (PersonalNormal.Ranges) -> PersonalNormal.Range? = { null }) {
    RMSSD("RMSSD", "ms", { it.rmssd }, { it.rmssd }, true, { it.rmssd }),
    HR("Heart rate", "bpm", { it.hr }, { it.hr }, false, { it.hr }),
    STRESS("Stress", "%", { it.stress }, { it.stress }, false)
}

/**
 * Trends: 7- or 30-day daily medians of RMSSD, heart rate and stress against the baseline, with sleep
 * and exercise overlays. Draws only what it is given ([sleep] and [workouts] come from Health Connect).
 */
@Composable
fun TrendsSection(
    sessions: List<MeasurementSession>,
    b: ReadingInsights.Baseline,
    sleep: List<HealthConnectRepository.Sleep>,
    workouts: List<HealthConnectRepository.Workout>
) {
    var days by rememberSaveableInt(7)
    var metricIdx by rememberSaveableInt(0)
    var compareIdx by rememberSaveableInt(-1)   // -1 = none
    val metric = TrendMetric.values()[metricIdx]
    val points = remember(sessions, days) { ReadingTrends.daily(sessions, days) }
    // Sleep hours per day (main sleep ending that day) and exercise days (watch or Health Connect).
    val sleepHours = remember(points, sleep) {
        points.map { p -> sleep.filter { it.end in p.dayStart until p.dayStart + 86_400_000L }.maxOfOrNull { it.durationMin / 60f } }
    }
    val exerciseDays = remember(points, workouts, sessions) {
        points.map { p ->
            val end = p.dayStart + 86_400_000L
            workouts.any { it.start in p.dayStart until end } || sessions.any { it.isExercise && it.timestamp in p.dayStart until end }
        }
    }
    val values = points.map(metric.pick)
    val change = ReadingTrends.changePct(values)
    val fmt = remember { SimpleDateFormat("d MMM", Locale.getDefault()) }

    Surface(
        shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder), modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TrendChip("7 days", days == 7) { days = 7 }
                TrendChip("30 days", days == 30) { days = 30 }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TrendMetric.values().forEachIndexed { i, m -> TrendChip(m.label, i == metricIdx) { metricIdx = i } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Compare with", color = HealthColors.captionColor, fontSize = TypeScale.caption)
                TrendChip("None", compareIdx < 0 || compareIdx == metricIdx) { compareIdx = -1 }
                TrendMetric.values().forEachIndexed { k, m -> if (k != metricIdx) TrendChip(m.label, k == compareIdx) { compareIdx = k } }
            }
            val compare = TrendMetric.values().getOrNull(compareIdx)?.takeIf { compareIdx != metricIdx }
            val compareValues = compare?.let { c -> points.map(c.pick) }
            val baseVal = metric.base(b)
            val summary = when {
                values.all { it == null } -> "No readings in the last $days days."
                change == null -> "Not enough days yet to show a direction."
                else -> {
                    val better = if (metric.higherIsBetter) change > 0 else change < 0
                    val dir = if (change > 0) "up" else if (change < 0) "down" else "flat"
                    "${metric.label} is $dir ${kotlin.math.abs(change)}% over the period" +
                        if (change == 0) "." else if (better) " (better)." else " (worse)."
                }
            }
            Text(summary, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
            val band = b.normal?.let(metric.normal)
            val dayTags = remember(points, sessions) {
                points.map { p -> sessions.filter { it.timestamp in p.dayStart until p.dayStart + 86_400_000L }.flatMap { it.tagList }.distinct() }
            }
            val sel = rememberScrubIndex(Pair(days, metricIdx))
            var xs by remember { mutableStateOf(emptyList<Float>()) }
            val i = sel.intValue
            val readout = if (i in values.indices && values[i] != null) {
                val v = values[i]!!
                val ref = band?.let { (it.low + it.high) / 2f } ?: baseVal
                val d = (v - ref).roundToInt()
                listOfNotNull(
                    fmt.format(Date(points[i].dayStart)) + " · ${points[i].count} reading${if (points[i].count == 1) "" else "s"}",
                    "${metric.label}: ${v.roundToInt()} ${metric.unit}" +
                        (compare?.let { c -> compareValues!![i]?.let { " · ${c.label}: ${it.roundToInt()} ${c.unit}" } } ?: ""),
                    "${if (d >= 0) "+$d" else "$d"} ${metric.unit} vs your normal",
                    sleepHours[i]?.let { "Sleep %.1f h".format(it) },
                    dayTags[i].takeIf { it.isNotEmpty() }?.let { "Tags: " + it.joinToString(", ") }
                )
            } else if (i in values.indices) listOf(fmt.format(Date(points[i].dayStart)), "No reading this day") else emptyList()
            ScrubbedChart(xs.getOrNull(i), readout) {
                TrendChart(values, baseVal, band, metric.higherIsBetter, sleepHours, exerciseDays, metric.unit, i, { xs = it }, { sel.intValue = it },
                    compareValues, compare?.unit ?: "")
            }
            Row(Modifier.fillMaxWidth()) {
                Text(fmt.format(Date(points.first().dayStart)), color = HealthColors.captionColor, fontSize = TypeScale.caption, modifier = Modifier.weight(1f))
                Text(fmt.format(Date(points[points.size / 2].dayStart)), color = HealthColors.captionColor, fontSize = TypeScale.caption, modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text("Today", color = HealthColors.captionColor, fontSize = TypeScale.caption, modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
            // Legend uses shapes and words, not colour alone.
            val ref = if (band != null) "░ your normal (${band.low.roundToInt()}–${band.high.roundToInt()} ${metric.unit})"
                else "┄ your baseline (${baseVal.roundToInt()} ${metric.unit})"
            Text("━ daily median   $ref   ▮ sleep hours   ▲ exercise day" + (compare?.let { "   ┅ ${it.label} (right scale)" } ?: ""),
                color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            if (sleep.isEmpty()) Text("Connect Health Connect in Settings to add sleep to this chart.", color = HealthColors.captionColor, fontSize = TypeScale.caption)
        }
    }
}

@Composable
private fun rememberSaveableInt(initial: Int) = androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(initial) }

@Composable
private fun TrendChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (selected) HealthColors.teal else HealthColors.innerSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text((if (selected) "✓ " else "") + text, color = if (selected) HealthColors.onAccent else HealthColors.subtitleColor, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TrendChart(
    values: List<Float?>, baseline: Float, band: PersonalNormal.Range?, higherIsBetter: Boolean, sleepHours: List<Float?>, exercise: List<Boolean>, unit: String,
    selected: Int = -1, onXs: (List<Float>) -> Unit = {}, onSelect: (Int) -> Unit = {},
    compare: List<Float?>? = null, compareUnit: String = ""
) {
    val cmpC = HealthColors.accent
    var widthPx by remember { mutableIntStateOf(0) }
    val xsLocal = remember(widthPx, values.size) {
        val n = values.size
        List(n) { if (n > 1) it * widthPx.toFloat() / (n - 1) else widthPx.toFloat() }
    }
    LaunchedEffect(xsLocal) { onXs(xsLocal) }
    val line = HealthColors.teal; val baseC = HealthColors.subtitleColor
    val sleepC = HealthColors.accent; val exC = HealthColors.moderate
    val bandC = HealthColors.teal.copy(alpha = 0.18f); val offC = HealthColors.moderate
    val present = values.filterNotNull()
    val desc = if (present.isEmpty()) "No data" else "Daily values from ${present.min().roundToInt()} to ${present.max().roundToInt()} $unit, " +
        (band?.let { "your normal ${it.low.roundToInt()} to ${it.high.roundToInt()}" } ?: "baseline ${baseline.roundToInt()}")
    val selC = HealthColors.titleColor
    val labelPx = with(androidx.compose.ui.platform.LocalDensity.current) { TypeScale.caption.toPx() * 0.85f }
    Canvas(Modifier.fillMaxWidth().height(170.dp).semantics { contentDescription = desc }
        .onSizeChanged { widthPx = it.width }
        .scrub({ xsLocal }, onSelect)) {
        val n = values.size
        val step = if (n > 1) size.width / (n - 1) else size.width
        // Sleep bars in the lower third (0–10 h).
        val barW = (size.width / n * 0.5f).coerceAtLeast(2f)
        sleepHours.forEachIndexed { i, h ->
            if (h != null) {
                val bh = (h / 10f).coerceIn(0f, 1f) * size.height * 0.33f
                drawRect(sleepC.copy(alpha = 0.35f), Offset(i * step - barW / 2, size.height - bh), Size(barW, bh))
            }
        }
        if (present.isEmpty()) return@Canvas
        val hi = maxOf(present.max(), band?.high ?: baseline) * 1.1f
        val lo = (minOf(present.min(), band?.low ?: baseline) * 0.9f).coerceAtLeast(0f)
        val top = 14f; val h = size.height * 0.62f
        fun y(v: Float) = top + h - (v - lo) / (hi - lo).coerceAtLeast(0.001f) * h
        yGrid(niceTicks(lo, hi), ::y, { "${it.roundToInt()} $unit" }, labelPx)
        if (selected in 0 until n) drawLine(selC.copy(alpha = 0.6f), Offset(selected * step, 0f), Offset(selected * step, size.height), 1.5f)
        // Your normal as a shaded band (tolerance band); the dashed baseline only until 7 readings exist.
        if (band != null) drawRect(bandC, Offset(0f, y(band.high)), Size(size.width, y(band.low) - y(band.high)))
        else drawLine(baseC, Offset(0f, y(baseline)), Offset(size.width, y(baseline)), 2f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        val path = Path(); var started = false
        values.forEachIndexed { i, v ->
            if (v == null) return@forEachIndexed
            val p = Offset(i * step, y(v))
            if (!started) { path.moveTo(p.x, p.y); started = true } else path.lineTo(p.x, p.y)
            // A day on the worse side of your normal gets the caution colour and a bigger dot.
            val worse = band != null && band.place(v) == (if (higherIsBetter) PersonalNormal.Place.BELOW else PersonalNormal.Place.ABOVE)
            drawCircle(if (worse) offC else line, (if (worse) 5.5f else 4f).dp.toPx(), p)
        }
        drawPath(path, line, style = Stroke(2.5.dp.toPx()))
        // Second metric: dashed line on its own right-hand scale.
        compare?.filterNotNull()?.takeIf { it.isNotEmpty() }?.let { cv ->
            val cLo = cv.min() * 0.9f; val cHi = cv.max() * 1.1f
            fun cy(v: Float) = top + h - (v - cLo) / (cHi - cLo).coerceAtLeast(0.001f) * h
            val cp = Path(); var cs = false
            compare.forEachIndexed { k, v -> if (v != null) { val pt = Offset(k * step, cy(v)); if (!cs) { cp.moveTo(pt.x, pt.y); cs = true } else cp.lineTo(pt.x, pt.y) } }
            drawPath(cp, cmpC, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))))
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = cmpC.toArgb(); textSize = labelPx; textAlign = android.graphics.Paint.Align.RIGHT
            }
            drawContext.canvas.nativeCanvas.drawText("${cHi.roundToInt()} $compareUnit", size.width - 2f, top + labelPx, paint)
            drawContext.canvas.nativeCanvas.drawText("${cLo.roundToInt()} $compareUnit", size.width - 2f, top + h - 3f, paint)
        }
        exercise.forEachIndexed { i, ex ->
            if (ex) {
                val x = i * step; val t = Path().apply { moveTo(x, 0f); lineTo(x - 6f, 11f); lineTo(x + 6f, 11f); close() }
                drawPath(t, exC)
            }
        }
    }
}
