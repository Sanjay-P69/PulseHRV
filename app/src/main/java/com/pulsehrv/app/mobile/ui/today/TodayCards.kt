package com.pulsehrv.app.mobile.ui.today

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.pulsehrv.app.mobile.insights.NightInsight
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.insights.TodaySummary
import com.pulsehrv.app.mobile.pranayama.BreathTimeline
import com.pulsehrv.app.mobile.pranayama.PranayamaRecommender
import com.pulsehrv.app.mobile.pranayama.RecommendInput
import com.pulsehrv.app.mobile.pranayama.SessionConfig
import com.pulsehrv.app.mobile.ui.pranayama.MudraPicture
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private fun fmt(pattern: String, t: Long): String = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(t))
private val tabular = TextStyle(fontFeatureSettings = "tnum")

/** Words in the state's colour: green-teal, plain grey, amber or red; the word and symbol always carry it too. */
internal fun stateColor(s: ReadingInsights.State): Color = when (s) {
    ReadingInsights.State.RECOVERED -> HealthColors.optimal
    ReadingInsights.State.BALANCED -> HealthColors.subtitleColor
    ReadingInsights.State.BUSY -> HealthColors.moderate
    ReadingInsights.State.STRAINED -> HealthColors.strained
}

@Composable
internal fun RowSurface(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = HealthColors.row, content = content)

/** Date, one line about the watch, and the gear that opens Settings. */
@Composable
internal fun TodayHeader(now: Long, watch: WatchStatus, sessions: List<MeasurementSession>, onStop: () -> Unit, onReconnect: () -> Unit, onSettings: () -> Unit) {
    val last = sessions.maxByOrNull { it.timestamp }?.timestamp
    val line = when {
        watch.measuringSecondsLeft != null -> "Reading now, ${watch.measuringSecondsLeft / 60}:${"%02d".format(watch.measuringSecondsLeft % 60)} left"
        !watch.connected -> "Watch not connected" + (last?.let { ", last reading ${if (ReadingTrends.dayStart(it) == ReadingTrends.dayStart(now)) fmt("h:mm a", it) else fmt("EEE h:mm a", it)}" } ?: "")
        watch.charging -> "Watch is charging"
        !watch.onWrist -> "Watch is not on your wrist"
        else -> "Watch connected"
    }
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = Space.s, top = 20.dp, bottom = Space.s)) {
        Column(Modifier.weight(1f)) {
            Text(fmt("EEEE, d MMM", now), color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.Medium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (watch.connected && watch.onWrist && !watch.charging) Box(Modifier.padding(end = 6.dp).size(8.dp).clip(CircleShape).background(HealthColors.teal))
                Text(line, color = HealthColors.subtitleColor, fontSize = TypeScale.body, style = tabular)
            }
            val action = when { watch.measuringSecondsLeft != null -> "Stop reading" to onStop; !watch.connected -> "Reconnect" to onReconnect; else -> null }
            action?.let { (label, act) ->
                TextButton(onClick = act, contentPadding = PaddingValues(horizontal = 12.dp), modifier = Modifier.offset(x = (-12).dp).heightIn(min = 48.dp)) {
                    Text(label, color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                }
            }
        }
        FilledIconButton(onClick = onSettings, modifier = Modifier.size(48.dp),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = HealthColors.innerSurface, contentColor = HealthColors.subtitleColor)) {
            Icon(Icons.Outlined.Settings, contentDescription = "Settings")
        }
    }
}

/** "This morning at 7:00", "Today at 1:15 PM", "Last reading, Wed 16 Dec at 9:10 PM". */
internal fun mainResultTime(s: MeasurementSession, now: Long): String = when {
    ReadingTrends.dayStart(s.timestamp) != ReadingTrends.dayStart(now) -> "Last reading, ${fmt("EEE d MMM", s.timestamp)} at ${fmt("h:mm a", s.timestamp)}"
    s.isMorning -> "This morning at ${fmt("h:mm", s.timestamp)}"
    else -> "Today at ${fmt("h:mm a", s.timestamp)}"
}

/** The one main thing on the screen: a word, one sentence, HRV on its normal range, and the last 7 mornings. */
@Composable
internal fun MainResultCard(state: TodayUiState, now: Long, onOpen: (MeasurementSession) -> Unit, onOpenNight: () -> Unit = {}) {
    val s = state.summary.main
    val shape = RoundedCornerShape(28.dp)
    if (s == null) {
        Surface(Modifier.padding(horizontal = Space.l, vertical = Space.s).fillMaxWidth(), shape = shape, color = HealthColors.cardBackground) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text("No readings yet", color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold)
                Text("Wear your watch snugly and tap the Measure button below for a 3-minute reading.", color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 22.sp)
            }
        }
        return
    }
    val b = state.baseline
    val st = ReadingInsights.state(s, b)
    Surface(onClick = { onOpen(s) }, modifier = Modifier.padding(start = Space.l, end = Space.l, top = Space.s).fillMaxWidth(), shape = shape, color = HealthColors.cardBackground) {
        Column(Modifier.padding(20.dp)) {
            Text(mainResultTime(s, now), color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            Text(st.title, color = stateColor(st), fontSize = TypeScale.display, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = Space.xs))
            Text(st.sentence, color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 23.sp, modifier = Modifier.padding(top = Space.xs))
            Row(Modifier.fillMaxWidth().padding(top = Space.m), verticalAlignment = Alignment.Bottom) {
                Text("${s.rmssdStandard.roundToInt()}", color = HealthColors.titleColor, fontSize = 36.sp, fontWeight = FontWeight.Medium, style = tabular, modifier = Modifier.alignByBaseline())
                Text(" ms HRV", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.alignByBaseline().weight(1f))
                Text("Energy ${s.energyWelltory}", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.alignByBaseline())
            }
            NormalStrip(s.rmssdStandard, b.referenceFor(s).range, stateColor(st), HealthColors.cardBackground, Modifier.fillMaxWidth().padding(top = Space.s))
            Text(ReadingInsights.placeText(s, b), color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp))
            state.summary.night?.let { LastNight(it, onOpenNight) }
            val week = state.summary.week
            if (week.days.count { it.rmssd != null } >= 2) {
                HorizontalDivider(Modifier.padding(top = if (state.summary.night == null) Space.l else 0.dp, bottom = 14.dp), color = HealthColors.divider)
                Text(if (week.mornings) "Last 7 morning HRVs" else "HRV, last 7 days", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                WeekChart(week, Modifier.fillMaxWidth().height(140.dp).padding(top = Space.xs))
            }
        }
    }
}

private fun hm(min: Long) = if (min < 60) "$min min" else "${min / 60} h ${"%02d".format(min % 60)} m"

/** Last night in a few lines: times, hours slept, and deep, REM and light sleep. A tap opens the night in History. */
@Composable
private fun LastNight(n: NightInsight.SleepInfo, onOpen: () -> Unit) {
    HorizontalDivider(Modifier.padding(top = Space.l), color = HealthColors.divider)
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Open the night", onClick = onOpen).padding(vertical = 14.dp)) {
        Text("Last night", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
        Text("${fmt("h:mm a", n.start)} to ${fmt("h:mm a", n.end)}", color = HealthColors.subtitleColor, fontSize = TypeScale.body, style = tabular)
        val awake = n.stages["Awake"] ?: 0L
        Text("Slept ${hm(n.asleepMinutes)}" + if (awake > 0) ", awake ${hm(awake)}" else "", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(top = 2.dp))
        val parts = listOf("Deep" to 1f, "REM" to 0.6f, "Light" to 0.3f).mapNotNull { (k, a) -> n.stages[k]?.takeIf { it > 0 }?.let { Triple(k, it, a) } }
        if (parts.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(12.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                parts.forEach { (_, min, a) -> Box(Modifier.weight(min.toFloat()).fillMaxHeight().background(HealthColors.teal.copy(alpha = a))) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                parts.forEach { (k, min, a) ->
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.padding(end = 6.dp).size(10.dp).clip(CircleShape).background(HealthColors.teal.copy(alpha = a)))
                            Text(k, color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                        }
                        Text(hm(min), color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, style = tabular)
                    }
                }
            }
        }
        Text("Sleep from Samsung Health", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = 8.dp))
    }
}

/**
 * HRV on a strip: your normal range shaded (with edge marks on the large one), the reading as a dot.
 * The scale runs from half of the range's bottom to one and a half times its top, so every reading fits.
 */
@Composable
internal fun NormalStrip(value: Float, range: PersonalNormal.Range, dot: Color, ring: Color, modifier: Modifier = Modifier, small: Boolean = false) {
    val track = HealthColors.track; val band = HealthColors.normalBand; val edge = HealthColors.teal
    Canvas(modifier.height(if (small) 12.dp else 20.dp)) {
        val lo = range.low * 0.5f; val hi = range.high * 1.5f
        val h = (if (small) 6.dp else 12.dp).toPx(); val top = (size.height - h) / 2
        val r = (if (small) 6.dp else 10.dp).toPx()
        fun x(v: Float) = (r + (v - lo) / (hi - lo).coerceAtLeast(1f) * (size.width - 2 * r)).coerceIn(r, size.width - r)
        drawRoundRect(track, Offset(0f, top), Size(size.width, h), CornerRadius(h / 2))
        drawRect(band, Offset(x(range.low), top), Size(x(range.high) - x(range.low), h))
        if (!small) listOf(range.low, range.high).forEach { drawRect(edge, Offset(x(it) - 1.dp.toPx(), top - 3.dp.toPx()), Size(2.dp.toPx(), h + 6.dp.toPx())) }
        val c = Offset(x(value), size.height / 2)
        if (!small) drawCircle(ring, r, c)
        drawCircle(dot, if (small) r else r - 3.dp.toPx(), c)
    }
}

@Composable
private fun WeekChart(week: TodaySummary.Week, modifier: Modifier) {
    val line = HealthColors.teal; val band = HealthColors.teal.copy(alpha = 0.16f); val bg = HealthColors.cardBackground
    val ink = HealthColors.titleColor; val sub = HealthColors.subtitleColor
    val measurer = rememberTextMeasurer()
    val words = week.days.filter { it.rmssd != null }.joinToString { "${fmt("EEEE", it.dayStart)} ${it.rmssd!!.roundToInt()}" }
    Canvas(modifier.semantics { contentDescription = "HRV in ms: $words. Normal ${week.normal.low.roundToInt()} to ${week.normal.high.roundToInt()}." }) {
        val v = week.days.map { it.rmssd }
        val lo = minOf(v.filterNotNull().min(), week.normal.low); val hi = maxOf(v.filterNotNull().max(), week.normal.high)
        val top = 24.dp.toPx(); val bottom = size.height - 46.dp.toPx()
        val step = size.width / 7f
        fun x(i: Int) = step * (i + 0.5f)
        fun y(k: Float) = bottom - (k - lo) / (hi - lo).coerceAtLeast(1f) * (bottom - top)
        drawRect(band, Offset(0f, y(week.normal.high)), Size(size.width, y(week.normal.low) - y(week.normal.high)))
        val pts = v.mapIndexedNotNull { i, k -> k?.let { i to Offset(x(i), y(it)) } }
        val path = Path().apply { pts.forEachIndexed { n, (_, p) -> if (n == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
        drawPath(path, line, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        fun label(text: String, cx: Float, topY: Float, color: Color, bold: Boolean) {
            val m = measurer.measure(text, TextStyle(color = color, fontSize = 14.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal))
            drawText(m, topLeft = Offset(cx - m.size.width / 2f, topY))
        }
        pts.forEachIndexed { n, (i, p) ->
            val r = (if (i == 6) 7.dp else 4.5.dp).toPx()
            drawCircle(bg, r + 1.dp.toPx(), p); drawCircle(line, r - 1.dp.toPx(), p)
            // Under the dot at the bottom of a dip, so the line never crosses the number.
            val dip = pts.size > 1 && listOfNotNull(pts.getOrNull(n - 1), pts.getOrNull(n + 1)).all { it.second.y < p.y }
            label("${v[i]!!.roundToInt()}", p.x, if (dip) p.y + 6.dp.toPx() else p.y - 27.dp.toPx(), ink, i == 6)
        }
        week.days.forEachIndexed { i, d -> label(fmt("EEE", d.dayStart), x(i), size.height - 19.dp.toPx(), sub, i == 6) }
    }
}

/** Shown only while the latest clean reading is below normal: one breathing practice that fits now. */
@Composable
internal fun NextStepCard(sessions: List<MeasurementSession>, now: Long, onStart: (String) -> Unit) {
    val rec = remember(sessions) {
        val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
        PranayamaRecommender.recommend(RecommendInput.from(sessions, now, hour))
    }
    val minutes = remember(rec.practice.id) { (BreathTimeline.totalSec(SessionConfig(rec.practice)) / 60).roundToInt().coerceAtLeast(1) }
    Surface(Modifier.padding(start = Space.l, end = Space.l, top = Space.m).fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = HealthColors.cardBackground) {
        Row(Modifier.padding(Space.m), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            rec.mudras.firstOrNull()?.let { Box(Modifier.clip(RoundedCornerShape(16.dp))) { MudraPicture(it, Modifier.size(56.dp), corner = 16.dp) } }
            Column(Modifier.weight(1f)) {
                Text("Last reading below normal", color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 18.sp)
                Text("${rec.practice.name}, $minutes\u00A0min", color = HealthColors.titleColor, fontSize = TypeScale.title, lineHeight = 23.sp, fontWeight = FontWeight.Medium)
            }
            Button(onClick = { onStart(rec.practice.id) }, modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = HealthColors.teal, contentColor = HealthColors.onAccent)) {
                Text("Start", fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** A connected list: big round corners only at its two ends. */
internal fun listShape(i: Int, n: Int, big: Dp = 24.dp, small: Dp = 4.dp) = RoundedCornerShape(
    topStart = if (i == 0) big else small, topEnd = if (i == 0) big else small,
    bottomStart = if (i == n - 1) big else small, bottomEnd = if (i == n - 1) big else small
)

/** Plain list, newest first: time, word and detail, a small strip, HRV in ms. Tap opens the reading. */
@Composable
internal fun ReadingRows(readings: List<MeasurementSession>, b: ReadingInsights.Baseline, onOpen: (MeasurementSession) -> Unit) {
    if (readings.isEmpty()) {
        RowSurface(Modifier.padding(horizontal = Space.l)) {
            Text("No readings yet today.", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(horizontal = Space.l, vertical = 18.dp))
        }
        return
    }
    var all by rememberSaveable { mutableStateOf(false) }
    val more = readings.size - FIRST_READINGS
    val shown = if (all || more <= 0) readings else readings.take(FIRST_READINGS)
    val rows = shown.size + if (more > 0) 1 else 0
    Column(Modifier.padding(horizontal = Space.l), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        shown.forEachIndexed { i, s ->
            val st = ReadingInsights.state(s, b)
            // A poor reading gets no verdict: its number can't be trusted.
            val color = if (s.isLowQuality) HealthColors.subtitleColor else stateColor(st)
            Row(
                Modifier.fillMaxWidth().clip(listShape(i, rows)).background(HealthColors.row).clickable { onOpen(s) }
                    .heightIn(min = 64.dp).padding(horizontal = Space.l, vertical = Space.s),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(fmt("h:mm a", s.timestamp), color = HealthColors.titleColor, fontSize = TypeScale.body, style = tabular, maxLines = 1, modifier = Modifier.widthIn(min = 64.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (s.isLowQuality) "Not clear" else "${toneSymbol(st.tone)} ${st.title}", color = color, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                    Text(rowDetail(s), color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 18.sp)
                }
                if (!s.isLowQuality) NormalStrip(s.rmssdStandard, b.referenceFor(s).range, color, HealthColors.row, Modifier.width(44.dp), small = true)
                Text(if (s.isLowQuality) "–" else "${s.rmssdStandard.roundToInt()}", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, style = tabular,
                    textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 28.dp))
            }
        }
        if (more > 0) Box(Modifier.fillMaxWidth().clip(listShape(rows - 1, rows)).background(HealthColors.row).clickable { all = !all }.heightIn(min = 52.dp), contentAlignment = Alignment.Center) {
            Text(if (all) "Show less" else "Show $more more", color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
        }
    }
}

/** How many of today's readings show before "Show more". */
private const val FIRST_READINGS = 5

/** "Morning, good signal", "Auto, fair signal". */
internal fun rowDetail(s: MeasurementSession): String {
    val source = when { s.isMorning -> "Morning"; s.isCamera -> "Phone camera"; s.triggerType.contains("HOURLY") -> "Auto"; else -> "Manual" }
    return when (ReadingInsights.quality(s).label) {
        "High", "Good" -> "$source, good signal"
        "Fair" -> "$source, fair signal"
        "Low" -> "$source, poor signal"
        else -> source
    }
}
