package com.pulsehrv.app.mobile.ui.today

import com.pulsehrv.app.mobile.insights.PracticeReadings
import com.pulsehrv.app.mobile.insights.NewerReading
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import com.pulsehrv.app.mobile.HealthConnectRepository
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import com.pulsehrv.app.mobile.insights.NightInsight
import com.pulsehrv.app.mobile.insights.TodaySummary
import com.pulsehrv.app.mobile.insights.nightSummary
import com.pulsehrv.app.mobile.ReadingTrends
import com.pulsehrv.app.mobile.PersonalNormal
import com.pulsehrv.app.mobile.pranayama.BreathTimeline
import com.pulsehrv.app.mobile.pranayama.ForYouNow
import com.pulsehrv.app.mobile.pranayama.PracticeStats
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

/** "Latest reading, 3:18 PM", "Last reading, Wed 16 Dec at 9:10 PM". */
internal fun mainResultTime(s: MeasurementSession, now: Long): String = when {
    ReadingTrends.dayStart(s.timestamp) != ReadingTrends.dayStart(now) -> "Last reading, ${fmt("EEE d MMM", s.timestamp)} at ${fmt("h:mm a", s.timestamp)}"
    else -> "Latest reading, ${fmt("h:mm a", s.timestamp)}"
}

/** The one main thing on the screen: a word, one sentence, HRV on its normal range, then 3, 7 and 30 days at that hour. */
@Composable
internal fun MainResultCard(state: TodayUiState, now: Long, onOpen: (MeasurementSession) -> Unit) {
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
    // Breathing on purpose raises HRV, so such a reading is shown without a verdict.
    val during = s.id in state.during
    Surface(onClick = { onOpen(s) }, modifier = Modifier.padding(start = Space.l, end = Space.l, top = Space.s).fillMaxWidth(), shape = shape, color = HealthColors.cardBackground) {
        Column(Modifier.padding(20.dp)) {
            val newer = NewerReading.note(s, state.allSessions, state.summary.notTaken.filter { it.why != TodaySummary.Why.POOR }.map { it.timestamp to it.why.word },
                now, ReadingTrends.dayStart(now)) { fmt("h:mm a", it) }
            val note = com.pulsehrv.app.mobile.ui.common.rememberReadingNote()(s)
            // A newer reading taken while breathing is in the list below, not up here.
            val skipped = state.summary.readings.firstOrNull { it.id in state.during && it.timestamp > s.timestamp }
            val words = listOfNotNull(
                skipped?.let { "The ${fmt("h:mm a", it.timestamp)} reading was taken during breathing, which raises HRV, so it is not judged. The one before it is shown." },
                // "Nothing newer" would contradict the breathing line above it.
                newer?.takeUnless { skipped != null && it.startsWith("nothing newer") }?.let { it.replaceFirstChar(Char::uppercase) + "." },
                note?.full,
                if (during) PracticeReadings.NO_VERDICT else ReadingInsights.sentence(s, b)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(mainResultTime(s, now), color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 21.sp, modifier = Modifier.weight(1f))
                Mark("About this reading", alert = skipped != null || note != null || newer?.startsWith("nothing newer") == false) { words.forEach { MarkLine(it) } }
            }
            val usual = com.pulsehrv.app.mobile.ui.common.rememberHourAverages(state.allSessions, state.during).at(s.timestamp)
            val watch = com.pulsehrv.app.mobile.ui.common.rememberWatchBeside()[s.id]
            if (watch != null) {
                Row(Modifier.fillMaxWidth().padding(top = Space.s)) {
                    Spacer(Modifier.weight(1f))
                    Text("Strap", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.width(96.dp))
                    Text("Watch", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, textAlign = TextAlign.End, modifier = Modifier.width(96.dp))
                }
                listOf(Triple("HRV (ms)", "${s.rmssdStandard.roundToInt()}" to "${watch.rmssdStandard.roundToInt()}", 40.sp),
                    Triple("Heart (bpm)", "${s.heartRateAvg}" to "${watch.heartRateAvg}", 22.sp)).forEach { (name, v, size) ->
                    Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$name: strap ${v.first}, watch ${v.second}" }, verticalAlignment = Alignment.CenterVertically) {
                        Text(name, color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
                        Text(v.first, color = HealthColors.titleColor, fontSize = size, fontWeight = FontWeight.SemiBold, style = tabular, textAlign = TextAlign.End, modifier = Modifier.width(96.dp))
                        Text(v.second, color = HealthColors.subtitleColor, fontSize = size, style = tabular, textAlign = TextAlign.End, modifier = Modifier.width(96.dp))
                    }
                }
                if (!during) com.pulsehrv.app.mobile.ui.common.HourAverageColumns(usual, Modifier.padding(top = Space.m), caption = "Strap usual at this time, ms", now = s.rmssdStandard.roundToInt())
            } else Row(Modifier.fillMaxWidth().padding(top = Space.s), verticalAlignment = Alignment.CenterVertically) {
                // One under the other: the device the figure came from, then the watch read at the same moment.
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.m)) {
                    com.pulsehrv.app.mobile.ui.common.SourceStamp(s)
                }
                ReadingRing(s.rmssdStandard, if (during) null else b.referenceFor(s).range, stateColor(st))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    if (!during) com.pulsehrv.app.mobile.ui.common.HourAverageSide(usual, s.rmssdStandard.roundToInt())
                }
            }
            Text(if (during) "During breathing" else st.title, color = if (during) HealthColors.titleColor else stateColor(st), fontSize = TypeScale.headline, lineHeight = 30.sp,
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            if (!during) Text("Energy ${s.energyWelltory}", color = HealthColors.subtitleColor, fontSize = TypeScale.body, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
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

/** One breathing practice that fits now; on top while HRV is low. */
@Composable
internal fun NextStepCard(sessions: List<MeasurementSession>, now: Long, low: Boolean, onStart: (String) -> Unit) {
    val context = LocalContext.current
    val pressure by HealthConnectRepository.bloodPressure.collectAsState()
    val rec = remember(sessions, pressure) {
        ForYouNow.suggest(now, sessions, PracticeStore(context).data.value.history, pressure, lowReading = low)
    }
    val saved = PracticeStore(context).data.collectAsState().value.settings[rec.practice.id]
    val length = remember(rec.practice.id, saved) { BreathTimeline.durationText(BreathTimeline.totalSec(PracticeStats.configFor(rec.practice, saved))) }
    Surface(Modifier.padding(start = Space.l, end = Space.l, top = Space.s).fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = HealthColors.cardBackground,
        border = if (low) androidx.compose.foundation.BorderStroke(2.dp, HealthColors.moderate) else null) {
        Row(Modifier.padding(Space.m), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            rec.mudras.firstOrNull()?.let { Box(Modifier.clip(RoundedCornerShape(16.dp))) { MudraPicture(it, Modifier.size(56.dp), corner = 16.dp) } }
            Column(Modifier.weight(1f)) {
                Text(if (low) "Your HRV is low. A few slow breaths may help." else "A practice that fits now", color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 18.sp)
                Text("${rec.practice.name}, $length", color = HealthColors.titleColor, fontSize = TypeScale.title, lineHeight = 23.sp, fontWeight = FontWeight.Medium)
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

/** The same for a row of boxes: big corners only on the outer sides. */
internal fun listShapeH(i: Int, n: Int, big: Dp = 24.dp, small: Dp = 8.dp) = RoundedCornerShape(
    topStart = if (i == 0) big else small, bottomStart = if (i == 0) big else small,
    topEnd = if (i == n - 1) big else small, bottomEnd = if (i == n - 1) big else small
)

/** "Morning, good signal", "Auto, fair signal". */
internal fun rowDetail(s: MeasurementSession): String {
    val source = when { s.isMorning -> "Morning"; s.isCamera -> "Phone camera"; s.sensorSource == com.pulsehrv.app.mobile.strap.StrapPairs.SOURCE -> "Polar H10"; s.triggerType.contains("HOURLY") -> "Auto"; else -> "Manual" }
    return when (ReadingInsights.quality(s).label) {
        "High", "Good" -> "$source, good signal"
        "Fair" -> "$source, fair signal"
        "Low" -> "$source, poor signal"
        else -> source
    }
}
