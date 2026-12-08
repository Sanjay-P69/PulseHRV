package com.pulsehrv.app.mobile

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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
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

/** Daily medians for the Trends view (pure, unit-tested). */
object ReadingTrends {
    private const val DAY_MS = 24L * 60 * 60 * 1000

    data class DayPoint(val dayStart: Long, val rmssd: Float?, val hr: Float?, val stress: Float?, val count: Int)

    fun dayStart(ts: Long): Long = Calendar.getInstance().apply {
        timeInMillis = ts
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** One point per calendar day for the last [days] days (oldest first); days without clean readings have nulls. */
    fun daily(sessions: List<MeasurementSession>, days: Int, now: Long = System.currentTimeMillis()): List<DayPoint> {
        val today = dayStart(now)
        val clean = sessions.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }
            .groupBy { dayStart(it.timestamp) }
        return (days - 1 downTo 0).map { back ->
            // Calendar arithmetic, so a daylight-saving day still lands on midnight.
            val d = Calendar.getInstance().apply { timeInMillis = today; add(Calendar.DAY_OF_YEAR, -back) }.timeInMillis
            val list = clean[d].orEmpty()
            fun med(sel: (MeasurementSession) -> Float): Float? {
                val v = list.map(sel).sorted()
                return if (v.isEmpty()) null else v[v.size / 2]
            }
            DayPoint(d, med { it.rmssdStandard }, med { it.heartRateAvg.toFloat() }, med { it.stressBaevsky.toFloat() }, list.size)
        }
    }

    /** Average of the non-null values in the later half minus the earlier half, as a percentage of the earlier. */
    fun changePct(values: List<Float?>): Int? {
        val half = values.size / 2
        val a = values.take(half).filterNotNull(); val b = values.drop(half).filterNotNull()
        if (a.isEmpty() || b.isEmpty()) return null
        val ea = a.average(); if (ea <= 0.0) return null
        return ((b.average() - ea) / ea * 100).roundToInt()
    }
}

private enum class TrendMetric(val label: String, val unit: String, val pick: (ReadingTrends.DayPoint) -> Float?, val base: (ReadingInsights.Baseline) -> Float, val higherIsBetter: Boolean) {
    RMSSD("RMSSD", "ms", { it.rmssd }, { it.rmssd }, true),
    HR("Heart rate", "bpm", { it.hr }, { it.hr }, false),
    STRESS("Stress", "%", { it.stress }, { it.stress }, false)
}

/** Trends: 7- or 30-day daily medians of RMSSD, heart rate and stress against the baseline, with sleep and exercise overlays. */
@Composable
fun TrendsSection(sessions: List<MeasurementSession>, b: ReadingInsights.Baseline) {
    var days by rememberSaveableInt(7)
    var metricIdx by rememberSaveableInt(0)
    val metric = TrendMetric.values()[metricIdx]
    val points = remember(sessions, days) { ReadingTrends.daily(sessions, days) }
    val sleep by HealthConnectRepository.sleep.collectAsState()
    val workouts by HealthConnectRepository.workouts.collectAsState()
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
            Text(summary, color = HealthColors.titleColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            TrendChart(values, baseVal, sleepHours, exerciseDays, metric.unit)
            Row(Modifier.fillMaxWidth()) {
                Text(fmt.format(Date(points.first().dayStart)), color = HealthColors.captionColor, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(fmt.format(Date(points.last().dayStart)), color = HealthColors.captionColor, fontSize = 12.sp)
            }
            // Legend uses shapes and words, not colour alone.
            Text("━ daily median   ┄ your baseline (${baseVal.roundToInt()} ${metric.unit})   ▮ sleep hours   ▲ exercise day",
                color = HealthColors.subtitleColor, fontSize = 12.sp)
            if (sleep.isEmpty()) Text("Connect Health Connect in Settings to add sleep to this chart.", color = HealthColors.captionColor, fontSize = 12.sp)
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
        Text((if (selected) "✓ " else "") + text, color = if (selected) HealthColors.onAccent else HealthColors.subtitleColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TrendChart(values: List<Float?>, baseline: Float, sleepHours: List<Float?>, exercise: List<Boolean>, unit: String) {
    val line = HealthColors.teal; val baseC = HealthColors.subtitleColor
    val sleepC = HealthColors.accent; val exC = HealthColors.moderate
    val present = values.filterNotNull()
    val desc = if (present.isEmpty()) "No data" else "Daily values from ${present.min().roundToInt()} to ${present.max().roundToInt()} $unit, baseline ${baseline.roundToInt()}"
    Canvas(Modifier.fillMaxWidth().height(170.dp).semantics { contentDescription = desc }) {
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
        val hi = maxOf(present.max(), baseline) * 1.1f
        val lo = (minOf(present.min(), baseline) * 0.9f).coerceAtLeast(0f)
        val top = 14f; val h = size.height * 0.62f
        fun y(v: Float) = top + h - (v - lo) / (hi - lo).coerceAtLeast(0.001f) * h
        drawLine(baseC, Offset(0f, y(baseline)), Offset(size.width, y(baseline)), 2f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        val path = Path(); var started = false
        values.forEachIndexed { i, v ->
            if (v == null) return@forEachIndexed
            val p = Offset(i * step, y(v))
            if (!started) { path.moveTo(p.x, p.y); started = true } else path.lineTo(p.x, p.y)
            drawCircle(line, 4.dp.toPx(), p)
        }
        drawPath(path, line, style = Stroke(2.5.dp.toPx()))
        exercise.forEachIndexed { i, ex ->
            if (ex) {
                val x = i * step; val t = Path().apply { moveTo(x, 0f); lineTo(x - 6f, 11f); lineTo(x + 6f, 11f); close() }
                drawPath(t, exC)
            }
        }
    }
}
