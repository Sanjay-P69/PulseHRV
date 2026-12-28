package com.pulsehrv.app.mobile.ui.insight

import com.pulsehrv.app.mobile.strap.ReadingSource
import com.pulsehrv.app.mobile.ui.common.asPoint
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
import com.pulsehrv.app.mobile.ui.common.*
import com.pulsehrv.app.mobile.ui.fitify.WorkoutsCard
import com.pulsehrv.app.mobile.ui.today.DayProgressCard
import com.pulsehrv.app.mobile.ui.workout.WorkoutReportDialog
import com.pulsehrv.app.mobile.insights.DayStanding
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import com.pulsehrv.app.mobile.ui.today.BoxCard
import com.pulsehrv.app.mobile.ui.today.FoldRow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * The chosen day, laid out like Today (owner, 28 Dec 2026): a sentence, the day's HRV against the days before, the
 * night, the day's graph and readings; breathing, exercise and the rest fold to one line each.
 */
@Composable
internal fun DayCardList(
    state: InsightUiState, day: Long, now: Long, kind: HistoryKind,
    onOpen: (MeasurementSession) -> Unit, onDelete: (Set<String>) -> Unit, source: ReadingSource, onSleep: () -> Unit
) = Column {
    val context = LocalContext.current
    val b = state.baseline
    val end = day + 24 * 3_600_000L
    val all = kind == HistoryKind.ALL
    val hrvShown = all || kind == HistoryKind.HRV
    val during = remember(state) { state.during.map { it.id }.toSet() }
    val readings = remember(state, day) { state.sessions.filter { it.timestamp in day until end && !it.isExercise }.sortedBy { it.timestamp } }
    // The table also lists readings taken during breathing; the numbers and graphs leave them out.
    val listed = remember(state, day) { state.listed.filter { it.timestamp in day until end && !it.isExercise }.sortedByDescending { it.timestamp } }
    val average = remember(state, day) {
        com.pulsehrv.app.mobile.insights.HourAverages(state.sessions.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f && it.id !in during }.map { it.timestamp to it.rmssdStandard },
            window = com.pulsehrv.app.mobile.insights.HourAverages.ALL_DAY).at(day + 12 * 3_600_000L)
    }
    val night = remember(state.sleep, day) { com.pulsehrv.app.mobile.insights.sleepFor(state.sleep, day) }
    val gist = com.pulsehrv.app.mobile.ui.today.rememberNightGist(day, remember(state.sleep, day) { com.pulsehrv.app.mobile.insights.SleepTrend.nightFor(state.sleep, day) }, state.sessions, during, b)
    var opened by rememberSaveable(day, kind) { mutableStateOf(listOf<String>()) }
    fun flip(key: String) { opened = if (key in opened) opened - key else opened + key }

    DayStanding.sentence(average.today, average.d7, night?.asleepMinutes)?.takeIf { all }?.let {
        Text(it, color = HealthColors.titleColor, fontSize = TypeScale.headline, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
    }
    if (hrvShown) average.today?.let { value ->
        BoxCard {
            Text("Whole day", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            Text(DayStanding.word(value, average.d7), color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$value", color = HealthColors.titleColor, fontSize = 36.sp, fontWeight = FontWeight.Medium, modifier = Modifier.alignByBaseline())
                Text(" ms HRV, day average", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.alignByBaseline())
            }
            HourAverageColumns(average, Modifier.padding(top = 12.dp), "Average HRV of the days before")
        }
    }
    if (all) {
        val setup by remember { AppSetup.state(context) }.collectAsState()
        RecoveryCard(day, night, gist, setup.hasWatch, onSleep, title = "Recovery and sleep", today = day == ReadingTrends.dayStart(now))
    }
    if (hrvShown) {
        val everything by com.pulsehrv.app.mobile.MeasurementHistoryRepository.allSessions.collectAsState()
        val recorded = if (source == ReadingSource.WATCH) emptyList() else strapRecordings(day).mapNotNull { it.asPoint() }
        // In Both, the watch readings that only compare with a strap one are drawn too.
        val watch = if (source != ReadingSource.BOTH) emptyList() else everything.filter { it.timestamp in day until end && !it.isExercise && it.id !in during && ReadingSource.isWatch(it) }
        val counted = readings.filter { it.id !in during }
        if ((counted + watch + recorded).distinctBy { it.id }.count { !it.isLowQuality && it.rmssdStandard > 0f } >= 2) {
            Text("Progress of the day", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 8.dp))
            DayProgressCard(counted, b, watch = watch, recorded = recorded, chips = false, history = everything.filter { it.id !in during && it.timestamp < end && (source == ReadingSource.BOTH || (source == ReadingSource.STRAP) == ReadingSource.isStrap(it)) }, dayWord = if (day == ReadingTrends.dayStart(now)) "Today" else "This day")
        }
        // The same figures as on Today, so a reading never gets two different marks.
        val usual = com.pulsehrv.app.mobile.ui.common.rememberHourAverages(during)
        if (listed.isNotEmpty()) BoxCard { DayTable(listed, b, usual, during, onOpen, onDelete) }
        else Box(Modifier.padding(16.dp)) { HistoryNote(if (day == ReadingTrends.dayStart(now)) "No readings yet today. Tap Measure below." else "No readings on this day.") }
    }

    val practices by remember { PracticeStore(context).data }.collectAsState()
    val practised = practices.history.filter { it.completed && ReadingTrends.dayStart(it.timestamp) == day }
    fun open(key: String, alone: HistoryKind) = kind == alone || key in opened
    @Composable
    fun fold(title: String, summary: String, key: String, alone: HistoryKind, content: @Composable () -> Unit) {
        if (kind != alone) FoldRow(title, summary, key in opened) { flip(key) }
        if (open(key, alone)) content()
    }
    val side = Modifier.padding(horizontal = 16.dp)
    if (all && practised.isNotEmpty() || kind == HistoryKind.BREATHING) fold("Breathing", "${practised.size} ${if (practised.size == 1) "time" else "times"}, ${(practised.sumOf { it.durationSec } + 30) / 60} min", "breathing", HistoryKind.BREATHING) {
        Box(side) { BreathingDay(day, alone = kind == HistoryKind.BREATHING) }
    }
    if (all || kind == HistoryKind.EXERCISE) {
        val fitify by remember { FitifyStore(context).data }.collectAsState()
        val workouts = fitify.workouts.count { ReadingTrends.dayStart(it.start) == day }
        // The same test as the calendar's Exercise quarter: Fitify or a watch workout.
        val exercised = workouts > 0 || state.workouts.any { ReadingTrends.dayStart(it.start) == day }
        fold("Exercise and heart rate", if (exercised) "Exercise recorded" else "Heart graph", "exercise", HistoryKind.EXERCISE) {
            Box(side) { ExerciseCard(day, alone = kind == HistoryKind.EXERCISE) }
            StrapExerciseCard(day)
            Box(side.padding(top = 12.dp)) { DayHeart(state, day, now, compact = true) }
        }
    }
    val skipped = SkippedReadings.inRange(state.skips, day, end)
    @Composable
    fun Missed() {
        if (skipped.isNotEmpty()) Column(side.padding(top = 8.dp)) { ClosedReadings("Skipped readings", emptyList(), skipped, b, onOpen, null, during = during) }
        if (source != ReadingSource.WATCH) StrapRecordingList(day, side.padding(top = 12.dp))
    }
    // Under the HRV filter these stay in sight; in All they are under More.
    if (kind == HistoryKind.HRV) {
        Missed()
        fold("Heart rate", "Heart graph", "heart", HistoryKind.SLEEP) { Box(side.padding(top = 12.dp)) { DayHeart(state, day, now, compact = true) } }
    }
    if (all) {
        FoldRow("More", "Timeline, skipped, day before", "more" in opened) { flip("more") }
        if ("more" in opened) {
            Box(side) { DayTimeline(state, day, onOpen) }
            Missed()
            val before = ReadingTrends.dayStart(day - 12 * 3_600_000L)
            Box(side.padding(top = 12.dp)) { DayHeart(state, before, now, compact = true, title = "Heart rate, " + SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(before))) }
        }
    }
}

/** That day's readings in the same table as Today, with Select to delete. */
@Composable
private fun DayTable(readings: List<MeasurementSession>, b: ReadingInsights.Baseline, usual: com.pulsehrv.app.mobile.insights.HourAverages, during: Set<String>, onOpen: (MeasurementSession) -> Unit, onDelete: (Set<String>) -> Unit) = Column {
    var picked by remember(readings.lastOrNull()?.timestamp?.let { ReadingTrends.dayStart(it) }) { mutableStateOf<Set<String>?>(null) }
    var sure by remember { mutableStateOf(false) }
    val ids = readings.map { it.id }
    LaunchedEffect(ids) { picked = picked?.intersect(ids.toSet()) }
    if (sure && picked.isNullOrEmpty()) sure = false
    androidx.activity.compose.BackHandler(picked != null) { picked = null }
    SectionHead("Recent readings", action = if (readings.isEmpty()) null else if (picked == null) "Select" else "Done", onAction = { picked = if (picked == null) emptySet() else null })
    com.pulsehrv.app.mobile.ui.today.ReadingTable(readings, b, usual, onOpen, during = during, picked = picked) { picked = it }
    picked?.let { p -> DeletePicked(p, sure, { sure = it }) { picked = null; onDelete(p) } }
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
