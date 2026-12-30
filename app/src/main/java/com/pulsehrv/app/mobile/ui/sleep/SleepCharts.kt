package com.pulsehrv.app.mobile.ui.sleep

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.insights.NightInsight
import com.pulsehrv.app.mobile.insights.NightShape
import com.pulsehrv.app.mobile.insights.SleepReport
import com.pulsehrv.app.mobile.insights.SleepTrend
import com.pulsehrv.app.mobile.ui.common.AverageLegend
import com.pulsehrv.app.mobile.ui.common.averages
import com.pulsehrv.app.mobile.ui.common.shownAverages
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Writes [s] centred on [x]; [top] is its upper edge. It stays inside the drawing. */
private fun DrawScope.label(t: TextMeasurer, s: String, x: Float, top: Float, style: TextStyle) {
    val l = t.measure(s, style)
    drawText(l, topLeft = Offset((x - l.size.width / 2).coerceIn(0f, (size.width - l.size.width).coerceAtLeast(0f)), top))
}

@Composable
private fun axisStyle() = TextStyle(color = HealthColors.subtitleColor, fontSize = 12.sp)

/** Heart rate as dots and a smoothed wave, over your usual night where there is one. */
@Composable
internal fun HeartWave(r: SleepReport) {
    val t = rememberTextMeasurer(); val small = axisStyle()
    val colors = listOf(good, HealthColors.zones[0], fair, poor); val bandColor = HealthColors.accent
    val from = r.night.start; val span = (r.night.end - from).coerceAtLeast(1L)
    val usual = r.usualLowest
    // Colour by how far above your usual lowest the heart is.
    fun tone(v: Int): Color { val base = usual ?: r.lowest ?: v; return when { v <= base + 3 -> colors[1]; v <= base + 8 -> colors[0]; v <= base + 14 -> colors[2]; else -> colors[3] } }
    val smooth = (0..(span / 60_000L).toInt() step 8).mapNotNull { m ->
        val near = r.heart.filter { kotlin.math.abs((it.first - from) / 60_000L - m) <= 30 }
        if (near.isEmpty()) null else m to near.map { it.second }.average().roundToInt()
    }
    val shown = shownAverages(); val lineColors = averages.map { it.color() }
    val past = r.pastAverages.mapIndexed { i, v -> v?.takeIf { averages[i].short in shown } }
    if (r.pastAverages.any { it != null }) AverageLegend(r.pastAverages.map { it?.toString() }, Modifier.padding(top = 8.dp))
    val lo = minOf(r.heart.minOf { it.second }, r.usualCurve.minOfOrNull { it.second } ?: 999, past.filterNotNull().minOrNull() ?: 999) - 3
    val hi = maxOf(r.heart.maxOf { it.second }, past.filterNotNull().maxOrNull() ?: 0, lo + 15) + 3
    Canvas(Modifier.fillMaxWidth().height(170.dp).padding(top = 8.dp).semantics { contentDescription = "Heart rate wave through the night" }) {
        val left = 28.dp.toPx(); val bottom = size.height - 18.dp.toPx(); val minutes = span / 60_000f
        fun x(m: Float) = left + (m / minutes).coerceIn(0f, 1f) * (size.width - left)
        fun y(v: Int) = bottom - (v - lo).toFloat() / (hi - lo) * bottom
        r.usualCurve.zipWithNext().forEach { (a, b) -> drawLine(bandColor.copy(alpha = 0.25f), Offset(x(a.first.toFloat()), y(a.second)), Offset(x(b.first.toFloat()), y(b.second)), 18.dp.toPx()) }
        r.heart.filterIndexed { i, _ -> i % maxOf(1, r.heart.size / 120) == 0 }.forEach { (at, v) -> drawCircle(tone(v), 2.dp.toPx(), Offset(x((at - from) / 60_000f), y(v))) }
        past.forEachIndexed { i, v ->
            if (v != null) drawLine(lineColors[i], Offset(left, y(v)), Offset(size.width, y(v)), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(averages[i].dash.map { it.dp.toPx() }.toFloatArray()))
        }
        smooth.zipWithNext().forEach { (a, b) -> drawLine(tone(a.second), Offset(x(a.first.toFloat()), y(a.second)), Offset(x(b.first.toFloat()), y(b.second)), 6.dp.toPx(), cap = StrokeCap.Round) }
        listOf(lo + 3, hi - 3).forEach { drawText(t, "$it", Offset(0f, y(it) - 8.dp.toPx()), small) }
        label(t, clock(r.night.start), left, bottom + 3.dp.toPx(), small)
        label(t, clock(r.night.end), size.width, bottom + 3.dp.toPx(), small)
    }
}

/** Seven nights against the four parts of the score: circle good, diamond fair, triangle poor. */
@Composable
internal fun WeekDots(r: SleepReport) {
    val t = rememberTextMeasurer(); val small = axisStyle()
    val g = good; val f = fair; val p = poor
    val names = listOf("Length", "Timing", "Unbroken", "Heart")
    Canvas(Modifier.fillMaxWidth().height(150.dp).padding(top = 12.dp).semantics { contentDescription = "Seven nights of sleep scores by part" }) {
        val left = 70.dp.toPx(); val col = (size.width - left) / 7; val row = 28.dp.toPx(); val s = 6.dp.toPx()
        names.forEachIndexed { i, n -> drawText(t, n, Offset(0f, i * row + 4.dp.toPx()), small) }
        r.week.forEachIndexed { j, night ->
            val x = left + col * j + col / 2
            night.score?.parts?.forEachIndexed { i, part ->
                val y = i * row + 12.dp.toPx(); val points = part.points
                when {
                    points == null -> drawCircle(small.color.copy(alpha = 0.4f), 2.dp.toPx(), Offset(x, y))
                    points >= 20 -> drawCircle(g, s, Offset(x, y))
                    points >= 12 -> drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(x, y - s * 1.3f); lineTo(x + s * 1.3f, y); lineTo(x, y + s * 1.3f); lineTo(x - s * 1.3f, y); close() }, f)
                    else -> drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(x, y - s * 1.2f); lineTo(x + s * 1.2f, y + s); lineTo(x - s * 1.2f, y + s); close() }, p)
                }
            }
            label(t, dayName(night.day), x, 4 * row + 2.dp.toPx(), small)
        }
    }
}

/** Hours slept each night against the normal range for your age; the shortfall under it is drawn above the bar. */
@Composable
internal fun SleepBalance(r: SleepReport) {
    val t = rememberTextMeasurer(); val small = axisStyle()
    val band = HealthColors.teal; val bar = HealthColors.accent; val short = fair
    val top = maxOf(r.needMaxMin, r.week.maxOf { it.sleep?.let(SleepTrend::asleepMinutes) ?: 0L }) + 40
    Canvas(Modifier.fillMaxWidth().height(170.dp).padding(top = 12.dp).semantics { contentDescription = "Hours slept in the last seven nights" }) {
        val bottom = size.height - 18.dp.toPx(); val col = size.width / 7
        fun y(m: Long) = bottom - m.toFloat() / top * bottom
        drawRect(band.copy(alpha = 0.14f), Offset(0f, y(r.needMaxMin)), Size(size.width, y(r.needMin) - y(r.needMaxMin)))
        r.week.forEachIndexed { i, n ->
            val x = col * i + col / 2; val w = col * 0.55f
            n.sleep?.let { sleep ->
                val asleep = SleepTrend.asleepMinutes(sleep); val alpha = if (i == 6) 1f else 0.6f
                if (asleep < r.needMin) drawRoundRect(short.copy(alpha = alpha), Offset(x - w / 2, y(r.needMin)), Size(w, y(asleep) - y(r.needMin)), CornerRadius(4.dp.toPx()))
                drawRoundRect(bar.copy(alpha = alpha), Offset(x - w / 2, y(asleep)), Size(w, bottom - y(asleep)), CornerRadius(6.dp.toPx()))
                label(t, "${asleep / 60}:${"%02d".format(asleep % 60)}", x, y(maxOf(asleep, r.needMin)) - 16.dp.toPx(), small)
            }
            label(t, dayName(n.day), x, bottom + 3.dp.toPx(), small)
        }
    }
}

/** When each night began and ended, with a line at your usual times. */
@Composable
internal fun BedTimes(r: SleepReport) {
    val t = rememberTextMeasurer(); val small = axisStyle()
    val bar = HealthColors.accent; val band = HealthColors.teal
    val nights = r.week.map { n -> n.sleep?.let { NightInsight.eveningMinutes(it.start, n.day) to NightInsight.eveningMinutes(it.end, n.day) } }
    val lo = (nights.mapNotNull { it?.first }.minOrNull() ?: 240) / 60 * 60
    val hi = ((nights.mapNotNull { it?.second }.maxOrNull() ?: 780) + 59) / 60 * 60
    Canvas(Modifier.fillMaxWidth().height(180.dp).padding(top = 12.dp).semantics { contentDescription = "Bed and wake times for the last seven nights" }) {
        val left = 46.dp.toPx(); val bottom = size.height - 18.dp.toPx(); val col = (size.width - left) / 7
        fun y(m: Int) = (m - lo).toFloat() / (hi - lo).coerceAtLeast(60) * bottom
        (lo..hi step 180).forEach { m -> drawText(t, eveningClock(m).replace(":00", ""), Offset(0f, (y(m) - 8.dp.toPx()).coerceAtLeast(0f)), small) }
        listOfNotNull(r.usualBedMin, r.usualWakeMin).forEach {
            drawLine(band, Offset(left, y(it)), Offset(size.width, y(it)), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
        }
        nights.forEachIndexed { i, n ->
            val x = left + col * i + col / 2; val w = col * 0.5f
            if (n != null) drawRoundRect(bar.copy(alpha = if (i == 6) 1f else 0.55f), Offset(x - w / 2, y(n.first)), Size(w, y(n.second) - y(n.first)), CornerRadius(8.dp.toPx()))
            label(t, dayName(r.week[i].day), x, bottom + 3.dp.toPx(), small)
        }
    }
}

/** Each night as a column with its wake-ups marked: brief under 3 minutes, medium under 8, long from 8. */
@Composable
internal fun BrokenSleep(r: SleepReport) {
    val t = rememberTextMeasurer(); val small = axisStyle()
    val bar = HealthColors.accent; val g = good; val f = fair; val p = poor
    val longest = r.week.maxOf { it.sleep?.durationMin ?: 0L }.coerceAtLeast(1L)
    Canvas(Modifier.fillMaxWidth().height(170.dp).padding(top = 12.dp).semantics { contentDescription = "Wake-ups in the last seven nights" }) {
        val bottom = size.height - 18.dp.toPx(); val col = size.width / 7
        r.week.forEachIndexed { i, n ->
            val x = col * i + col / 2; val w = col * 0.6f
            n.sleep?.let { s ->
                val h = s.durationMin.toFloat() / longest * bottom
                drawRect(bar.copy(alpha = if (i == 6) 0.75f else 0.4f), Offset(x - w / 2, bottom - h), Size(w, h))
                NightShape.wakeUps(s).forEach { wake ->
                    val minutes = (wake.to - wake.from) / 60_000L
                    val at = (wake.from - s.start).toFloat() / (s.end - s.start).coerceAtLeast(1L)
                    drawRect(if (minutes >= 8) p else if (minutes >= 3) f else g, Offset(x - w / 2, bottom - h + at * h),
                        Size(w, ((wake.to - wake.from).toFloat() / (s.end - s.start) * h).coerceAtLeast(2.dp.toPx())))
                }
            }
            label(t, dayName(n.day), x, bottom + 3.dp.toPx(), small)
        }
    }
}

/** Stress of the first reading after waking, on a half dial. */
@Composable
internal fun StressDial(percent: Int) {
    val g = good; val f = fair; val p = poor; val ink = HealthColors.titleColor
    Canvas(Modifier.fillMaxWidth().height(96.dp).padding(top = 12.dp).semantics { contentDescription = "Morning stress $percent percent" }) {
        val radius = minOf(size.width / 2, size.height) - 10.dp.toPx(); val centre = Offset(size.width / 2, size.height - 6.dp.toPx())
        val box = Offset(centre.x - radius, centre.y - radius); val s = Size(radius * 2, radius * 2)
        listOf(g, f, p).forEachIndexed { i, c -> drawArc(c, 180f + i * 60f, 58f, false, box, s, style = Stroke(14.dp.toPx())) }
        val a = PI * (1 - percent.coerceIn(0, 100) / 100.0)
        drawLine(ink, centre, Offset(centre.x + (radius * 0.75f * cos(a)).toFloat(), centre.y - (radius * 0.75f * sin(a)).toFloat()), 4.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(ink, 6.dp.toPx(), centre)
    }
}

/** Night HRV of the last seven nights as bars. */
@Composable
internal fun HrvWeek(bars: List<NightInsight.NightBar>) {
    val t = rememberTextMeasurer(); val small = axisStyle()
    val g = good; val f = fair; val p = poor
    val top = bars.maxOf { maxOf(it.rmssd ?: 0f, it.watch ?: 0f) }.coerceAtLeast(1f)
    val ring = HealthColors.titleColor
    Canvas(Modifier.fillMaxWidth().height(150.dp).padding(top = 12.dp)
        .semantics { contentDescription = "Night HRV: " + bars.joinToString { "${dayName(it.day)} ${it.rmssd?.roundToInt() ?: "none"}" + (if (it.strap) " strap" else "") + (it.watch?.let { w -> ", watch ${w.roundToInt()}" } ?: "") } }) {
        val bottom = size.height - 18.dp.toPx(); val col = size.width / bars.size
        bars.forEachIndexed { i, b ->
            val x = col * i + col / 2; val w = col * 0.55f
            b.rmssd?.let { v ->
                val y = bottom - v / top * (bottom - 18.dp.toPx())
                val c = when (b.tone) { NightInsight.Tone.LOW -> p; NightInsight.Tone.MID -> f; else -> g }
                drawRoundRect(c, Offset(x - w / 2, y), Size(w, bottom - y), CornerRadius(6.dp.toPx()))
                label(t, "${v.roundToInt()}", x, y - 16.dp.toPx(), small)
            }
            b.watch?.let { drawCircle(ring, 5.dp.toPx(), Offset(x, bottom - it / top * (bottom - 18.dp.toPx())), style = Stroke(2.dp.toPx())) }
            label(t, dayName(b.day), x, bottom + 3.dp.toPx(), small)
        }
    }
}
