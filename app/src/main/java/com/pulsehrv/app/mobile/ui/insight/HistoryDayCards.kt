package com.pulsehrv.app.mobile.ui.insight

import com.pulsehrv.app.mobile.strap.ReadingSource
import com.pulsehrv.app.mobile.ui.common.asPoint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.data.AppSetup
import com.pulsehrv.app.mobile.fitify.FitifyStore
import com.pulsehrv.app.mobile.insights.DayCards
import com.pulsehrv.app.mobile.insights.HistoryMetric
import com.pulsehrv.app.mobile.insights.SleepTrend
import com.pulsehrv.app.mobile.ui.common.*
import com.pulsehrv.app.mobile.ui.fitify.WorkoutsCard
import com.pulsehrv.app.mobile.ui.today.DayProgressCard
import com.pulsehrv.app.mobile.ui.workout.WorkoutReportDialog
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** The cards under the chosen day's note: all of them in the order of the hour, or the one the drop-down asks for. */
@Composable
internal fun DayCardList(
    state: InsightUiState, day: Long, now: Long, kind: HistoryKind,
    onOpen: (MeasurementSession) -> Unit, onDelete: (Set<String>) -> Unit, source: ReadingSource, onSleep: () -> Unit
) = Column {
    val isToday = day == ReadingTrends.dayStart(now)
    val cards = when (kind) {
        HistoryKind.HRV -> listOf(DayCards.Card.HRV)
        HistoryKind.BREATHING -> listOf(DayCards.Card.BREATHING)
        HistoryKind.EXERCISE -> listOf(DayCards.Card.EXERCISE)
        else -> DayCards.order(isToday, Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY))
    }
    cards.forEach { card ->
        key(card) {
            when (card) {
                DayCards.Card.SLEEP -> {
                    SleepCard(state, day, onSleep)
                    if (SleepTrend.nightFor(state.sleep, day) == null) com.pulsehrv.app.mobile.ui.common.StrapSleepLine(day)
                }
                DayCards.Card.EXERCISE -> {
                    ExerciseCard(day, alone = kind == HistoryKind.EXERCISE)
                    com.pulsehrv.app.mobile.ui.common.StrapExerciseCard(day)
                }
                DayCards.Card.PREVIOUS_HEART -> {
                    val before = ReadingTrends.dayStart(day - 12 * 3_600_000L)
                    Box(Modifier.padding(top = 12.dp)) {
                        DayHeart(state, before, now, compact = true, title = (if (isToday) "Heart rate yesterday, " else "Heart rate, ") + SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(before)))
                    }
                }
                DayCards.Card.HRV -> {
                    HrvDayCard(state, day, now, onOpen, onDelete, source)
                    if (source != ReadingSource.WATCH) com.pulsehrv.app.mobile.ui.common.StrapRecordingList(day, Modifier.padding(top = 12.dp))
                }
                DayCards.Card.BREATHING -> BreathingDay(day, alone = kind == HistoryKind.BREATHING)
            }
        }
    }
}

/** The day's HRV in one card: on the heart line or as RMSSD and SDNN, then the latest readings. */
@Composable
private fun HrvDayCard(state: InsightUiState, day: Long, now: Long, onOpen: (MeasurementSession) -> Unit, onDelete: (Set<String>) -> Unit, source: ReadingSource) {
    val b = state.baseline
    val readings = remember(state, day) { state.sessions.filter { it.timestamp in day until day + 24 * 3_600_000L && !it.isExercise }.sortedBy { it.timestamp } }
    val latest = readings.lastOrNull { !it.isLowQuality && it.rmssdStandard > 0f }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // The list also shows readings taken during breathing; the numbers and graphs above leave them out.
    val during = remember(state) { state.during.map { it.id }.toSet() }
    val listed = remember(state, day) { state.listed.filter { it.timestamp in day until day + 24 * 3_600_000L && !it.isExercise }.sortedBy { it.timestamp } }
    Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (day == ReadingTrends.dayStart(now)) "HRV today" else "HRV that day", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                latest?.let { Text("${HistoryMetric.HRV.show(it.rmssdStandard)} · ${ReadingInsights.state(it, b).title}", color = HealthColors.titleColor, fontSize = TypeScale.body) }
            }
            latest?.let { last ->
                val at = if (day == ReadingTrends.dayStart(now)) now else last.timestamp
                com.pulsehrv.app.mobile.ui.common.HourAverageColumns(com.pulsehrv.app.mobile.ui.common.rememberHourAverages(during).at(at), Modifier.padding(top = 10.dp))
            }
            Segments(listOf(0 to "On heart rate", 1 to "RMSSD, SDNN"), tab, Modifier.padding(top = 10.dp, bottom = 10.dp)) { tab = it }
            if (tab == 0) DayHeart(state, day, now, compact = true, bare = true)
            else {
                val everything by com.pulsehrv.app.mobile.MeasurementHistoryRepository.allSessions.collectAsState()
                val recorded = if (source == ReadingSource.WATCH) emptyList() else com.pulsehrv.app.mobile.ui.common.strapRecordings(day).mapNotNull { it.asPoint() }
                // In Both, the watch readings that only compare with a strap one are drawn too.
                val watch = if (source != ReadingSource.BOTH) emptyList() else everything.filter { it.timestamp in day until day + 24 * 3_600_000L && !it.isExercise && it.id !in during && ReadingSource.isWatch(it) }
                DayProgressCard(readings.filter { it.id !in during }, b, framed = false, watch = watch, recorded = recorded, chips = false,
                    history = everything.filter { it.id !in during && it.timestamp < day + 24 * 3_600_000L })
            }
            HorizontalDivider(Modifier.padding(top = 12.dp), color = HealthColors.divider)
            DayTable(listed.reversed(), b, during, onOpen, onDelete)
            val skipped = SkippedReadings.inRange(state.skips, day, day + 24 * 3_600_000L)
            if (skipped.isNotEmpty()) ClosedReadings("Skipped readings", emptyList(), skipped, b, onOpen, null, during = during)
        }
    }
}

/** That day's readings in the same table as Today, with Select to delete. */
@Composable
private fun DayTable(readings: List<MeasurementSession>, b: ReadingInsights.Baseline, during: Set<String>, onOpen: (MeasurementSession) -> Unit, onDelete: (Set<String>) -> Unit) = Column(Modifier.padding(top = 8.dp)) {
    var picked by remember(readings.lastOrNull()?.timestamp?.let { ReadingTrends.dayStart(it) }) { mutableStateOf<Set<String>?>(null) }
    var sure by remember { mutableStateOf(false) }
    val ids = readings.map { it.id }
    LaunchedEffect(ids) { picked = picked?.intersect(ids.toSet()) }
    if (sure && picked.isNullOrEmpty()) sure = false
    androidx.activity.compose.BackHandler(picked != null) { picked = null }
    SectionHead("Recent readings", action = if (readings.isEmpty()) null else if (picked == null) "Select" else "Done", onAction = { picked = if (picked == null) emptySet() else null })
    com.pulsehrv.app.mobile.ui.today.ReadingTable(readings, b, com.pulsehrv.app.mobile.ui.common.rememberHourAverages(during), onOpen, during = during, picked = picked) { picked = it }
    picked?.let { p -> DeletePicked(p, sure, { sure = it }) { picked = null; onDelete(p) } }
}

/** Last night in brief; a tap opens Sleep. */
@Composable
private fun SleepCard(state: InsightUiState, day: Long, onOpen: () -> Unit) {
    val night = remember(state, day) { SleepTrend.nightFor(state.sleep, day) } ?: return
    val time = SimpleDateFormat("h:mm a", Locale.getDefault())
    val asleep = SleepTrend.asleepMinutes(night)
    val colour = HealthColors.zones[0]
    Surface(onClick = onOpen, shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, border = BorderStroke(1.dp, colour), modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sleep", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Text("${time.format(Date(night.start))} – ${time.format(Date(night.end))}", color = HealthColors.subtitleColor, fontSize = 14.sp)
            }
            Text("${asleep / 60} h ${"%02d".format(asleep % 60)} m" + (night.stages["Deep"]?.let { " · Deep $it min" } ?: ""),
                color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
            com.pulsehrv.app.mobile.ui.common.SleepDetail(day, night.start, night.end, night.timeline.orEmpty())
        }
    }
}

/** That day's workouts: totals and names first, muscles and the report behind "Read more". */
@Composable
private fun ExerciseCard(day: Long, alone: Boolean) {
    val context = LocalContext.current
    val setup by remember { AppSetup.state(context) }.collectAsState()
    val data by remember { FitifyStore(context).data }.collectAsState()
    val list = remember(data, day) { data.workouts.filter { ReadingTrends.dayStart(it.start) == day } }
    var open by remember { mutableStateOf(false) }
    if (!setup.workouts || list.isEmpty()) {
        if (alone) Box(Modifier.padding(top = 12.dp)) { HistoryNote("No workouts from Fitify on this day.") }
        return
    }
    WorkoutsCard("Exercise", list, data.muscles, Modifier.padding(top = 12.dp), compact = true) { open = true }
    if (open) WorkoutReportDialog(list, data.muscles, backTo = "History") { open = false }
}
