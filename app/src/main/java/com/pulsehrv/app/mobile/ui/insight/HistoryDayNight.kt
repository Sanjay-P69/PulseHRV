package com.pulsehrv.app.mobile.ui.insight

import com.pulsehrv.app.mobile.ui.sleep.MorningDialog
import com.pulsehrv.app.mobile.ui.sleep.SleepReportCards
import com.pulsehrv.app.mobile.insights.NightInsight
import com.pulsehrv.app.mobile.insights.SleepReport
import com.pulsehrv.app.mobile.data.loadSleepReport
import com.pulsehrv.app.mobile.HealthConnectRepository
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.insights.HistoryMetric
import com.pulsehrv.app.mobile.ui.common.*
import com.pulsehrv.app.mobile.ui.today.stateColor
import kotlin.math.roundToInt
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val DAY = 24 * 3_600_000L
private fun f(p: String, t: Long) = SimpleDateFormat(p, Locale.getDefault()).format(Date(t))

/** Earlier and later days that have readings; a tap on the date opens a calendar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayPicker(state: InsightUiState, day: Long, now: Long, onDay: (Long) -> Unit, night: Boolean = false) {
    val today = ReadingTrends.dayStart(now)
    val days = remember(state.listed, today) { insightDates(state.listed, today).sorted() }
    var pick by remember { mutableStateOf(false) }
    val before = days.lastOrNull { it < day }; val after = days.firstOrNull { it > day }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { before?.let(onDay) }, enabled = before != null, modifier = Modifier.size(48.dp)) { Icon(AppIcons.back, "Earlier day") }
        TextButton(onClick = { pick = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
            val name = if (day == today) "Today, ${f("d MMM", day)}" else f("EEEE, d MMM", day)
            Text(if (night) "Night before ${if (day == today) "today" else f("EEE d MMM", day)}" else name, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        }
        IconButton(onClick = { after?.let(onDay) }, enabled = after != null, modifier = Modifier.size(48.dp)) { Icon(AppIcons.next, "Later day") }
    }
    if (pick) DayPickDialog(day, { it in days }, onDay) { pick = false }
}

/** The system calendar, offering the days [allowed] says can be chosen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayPickDialog(day: Long, allowed: (Long) -> Boolean, onDay: (Long) -> Unit, onClose: () -> Unit) {
    // The calendar works in UTC midnights; the app in local ones.
    fun utc(local: Long): Long { val c = Calendar.getInstance().apply { timeInMillis = local }
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)) }.timeInMillis }
    fun local(utc: Long): Long { val c = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
        return ReadingTrends.dayStart(Calendar.getInstance().apply { clear(); set(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH), 12, 0) }.timeInMillis) }
    val ps = rememberDatePickerState(initialSelectedDateMillis = utc(day), selectableDates = object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = allowed(local(utcTimeMillis)) })
    DatePickerDialog(onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = { ps.selectedDateMillis?.let { onDay(local(it)) }; onClose() }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } }) { DatePicker(ps) }
}
/** Where the dots of one day stand: by the clock, from the first to the last reading. */
private fun byTime(list: List<MeasurementSession>): List<Dot> {
    val t0 = list.first().timestamp; val span = (list.last().timestamp - t0).coerceAtLeast(1L).toFloat()
    return list.map { Dot(if (list.size == 1) 0.5f else (it.timestamp - t0) / span, it.rmssdStandard, f("h:mm a", it.timestamp)) }
}

internal fun dayHeadline(good: List<MeasurementSession>): String = when {
    good.isEmpty() -> "No clear readings"
    good.size == 1 -> "One clear reading"
    good.maxOf { it.rmssdStandard } - good.minOf { it.rmssdStandard } < 3f -> "Steady through the day"
    else -> "Highest at ${f("h:mm a", good.maxBy { it.rmssdStandard }.timestamp)}, lowest at ${f("h:mm a", good.minBy { it.rmssdStandard }.timestamp)}"
}

/** The readings shut to one line; a tap shows them. */
@Composable
internal fun ClosedReadings(title: String, readings: List<MeasurementSession>, skips: List<SkippedReadings.Skip>, b: ReadingInsights.Baseline, onOpen: (MeasurementSession) -> Unit, onDelete: ((Set<String>) -> Unit)?, limit: Int? = null, during: Set<String> = emptySet()) = Column {
    var open by androidx.compose.runtime.saveable.rememberSaveable(title, readings.firstOrNull()?.timestamp?.let { ReadingTrends.dayStart(it) }) { mutableStateOf(false) }
    ListRow("$title (${readings.size})", if (open) "Tap to close" else "Tap to see them", 0, 1, onClick = { open = !open }, arrow = if (open) AppIcons.up else AppIcons.down)
    if (open) ReadingList("", readings, skips, b, onOpen, onDelete, limit, during)
}

/** Readings newest first, with the skipped automatic ones as grey rows at their time. Select marks several to delete. */
@Composable
internal fun ReadingList(title: String, readings: List<MeasurementSession>, skips: List<SkippedReadings.Skip>, b: ReadingInsights.Baseline, onOpen: (MeasurementSession) -> Unit, onDelete: ((Set<String>) -> Unit)?, limit: Int? = null, during: Set<String> = emptySet()) = Column {
    var all by remember(readings.firstOrNull()?.id) { mutableStateOf(false) }
    // A new reading keeps the ticks; choosing another day starts again.
    var picked by remember(readings.lastOrNull()?.timestamp?.let { ReadingTrends.dayStart(it) }) { mutableStateOf<Set<String>?>(null) }
    var sure by remember { mutableStateOf(false) }
    val ids = readings.map { it.id }
    LaunchedEffect(ids) { picked = picked?.intersect(ids.toSet()) }
    if (sure && picked.isNullOrEmpty()) sure = false
    BackHandler(picked != null) { picked = null } // Back leaves Select first
    val note = com.pulsehrv.app.mobile.ui.common.rememberReadingNote()
    val beside = com.pulsehrv.app.mobile.ui.common.rememberWatchBeside()
    SectionHead(title, action = if (readings.isEmpty() || onDelete == null) null else if (picked == null) "Select" else "Done", onAction = { picked = if (picked == null) emptySet() else null })
    val every: List<Any> = (readings + skips).sortedByDescending { if (it is MeasurementSession) it.timestamp else (it as SkippedReadings.Skip).timestamp }
    val rows = if (limit == null || all || picked != null) every else every.take(limit)
    if (rows.isEmpty()) HistoryRow("No readings", "", HealthColors.subtitleColor, "", 0, 1, null)
    rows.forEachIndexed { i, r ->
        if (r is SkippedReadings.Skip) HistoryRow(f("h:mm a", r.timestamp), "Skipped, ${SkippedReadings.describe(r.reason)}", HealthColors.subtitleColor, "", i, rows.size, null)
        else {
            val s = r as MeasurementSession; val st = ReadingInsights.state(s, b); val p = picked
            HistoryRow(f("h:mm a", s.timestamp), if (s.isLowQuality) "Not clear" else if (s.id in during) "During breathing" else listOfNotNull("${toneSymbol(st.tone)} ${st.title}", note(s)?.short).joinToString(" · "), if (s.isLowQuality || s.id in during) HealthColors.subtitleColor else stateColor(st),
                if (s.isLowQuality) "–" else HistoryMetric.HRV.show(s.rmssdStandard), i, rows.size, onClick = { if (p == null) onOpen(s) else picked = if (s.id in p) p - s.id else p + s.id },
                leading = if (p == null) null else ({ Checkbox(checked = s.id in p, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp)) }),
                sub = listOfNotNull(sourceWord(s), beside[s.id]?.let { "watch ${it.rmssdStandard.roundToInt()} ms" }).joinToString(" · "))
        }
    }
    if (limit != null && every.size > limit && picked == null) TextButton(onClick = { all = !all }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(if (all) "Show less" else "Read more (${every.size - limit})", color = HealthColors.teal, fontSize = TypeScale.body)
    }
    picked?.let { p -> DeletePicked(p, sure, { sure = it }) { ids -> picked = null; onDelete?.invoke(ids) } }
}

/** The delete button under a list with readings marked, and the question before anything is removed. Today uses it too. */
@Composable
internal fun DeletePicked(p: Set<String>, sure: Boolean, onSure: (Boolean) -> Unit, onDelete: (Set<String>) -> Unit) {
    val all by com.pulsehrv.app.mobile.MeasurementHistoryRepository.allSessions.collectAsState()
    val together = remember(p, all) { com.pulsehrv.app.mobile.strap.StrapPairs.deleteTogether(p, all) }
    val words = "Delete ${p.size} ${if (p.size == 1) "reading" else "readings"}"
    Button(onClick = { onSure(true) }, enabled = p.isNotEmpty(), modifier = Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = HealthColors.danger, contentColor = HealthColors.onAccent)) { Text(words, fontSize = TypeScale.body) }
    if (sure) AlertDialog(onDismissRequest = { onSure(false) }, title = { Text("$words?") },
        text = { Text((if (together.size > p.size) "The watch readings taken at the same time as the strap are deleted too. " else "") + "They will be removed from your charts and averages. This cannot be undone.") },
        confirmButton = { TextButton(onClick = { onSure(false); onDelete(together) }) { Text("Delete", color = HealthColors.danger) } },
        dismissButton = { TextButton(onClick = { onSure(false) }) { Text("Keep") } })
}

@Composable
internal fun NightView(state: InsightUiState, day: Long, onOpen: (MeasurementSession) -> Unit, onDelete: ((Set<String>) -> Unit)? = null) = Column {
    val strapPieces by com.pulsehrv.app.mobile.strap.StrapNights.pieces.collectAsState()
    val n = remember(state, day, strapPieces) { nightSummary(state, day) }
    val good = n.points.filter { !it.lowQuality && it.rmssd > 0f }.sortedBy { it.time }
    val b = state.baseline
    val band = PersonalNormal.reference(PersonalNormal.Kind.NIGHT, b.normal).range
    val sleep = remember(state, day) { com.pulsehrv.app.mobile.insights.SleepTrend.nightFor(state.sleep, day) }
    if (sleep != null) androidx.compose.runtime.key(day) { NightReport(state, day, sleep, n) }
    else ChartCard(n.title) {
        Text(n.text, color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        if (good.isNotEmpty()) {
            val t0 = good.first().time; val span = (good.last().time - t0).coerceAtLeast(1L).toFloat()
            DotChart(good.map { Dot(if (good.size == 1) 0.5f else (it.time - t0) / span, it.rmssd, f("h a", it.time)) }, band, "Night HRV in ms", Modifier.padding(top = 8.dp), big = true)
            BandNote(band, b.isPersonal)
        }
        val strap = strapNight(day, null)
        if (strap != null && strap.good && strap.windows.size >= 2) com.pulsehrv.app.mobile.ui.sleep.MiniSleepGraph(strap.windows.first().time, strap.windows.last().time + 300_000L,
            emptyList(), strap.windows.map { it.time to it.heart }, strap.windows.mapNotNull { w -> w.hrv?.let { w.time to it.toFloat() } })
        strap?.words?.let { Text(it, color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(start = 4.dp, top = 8.dp)) }
    }
    val readings = state.listed.filter { it.timestamp in n.windowStart until n.windowEnd }.sortedBy { it.timestamp }
    Spacer(Modifier.height(8.dp))
    ClosedReadings("Night readings", readings, SkippedReadings.inRange(state.skips, n.windowStart, n.windowEnd), b, onOpen, onDelete, during = state.during.map { it.id }.toSet())
}

/** Loads the night's heart rate, then draws the sleep report; the morning page opens from it. */
@Composable
private fun NightReport(state: InsightUiState, day: Long, sleep: HealthConnectRepository.Sleep, summary: NightInsight.Summary) {
    val context = LocalContext.current
    val report by produceState<SleepReport?>(null, state.sleep, day) { value = loadSleepReport(context, day, state.sleep) }
    var morning by remember(day) { mutableStateOf(false) }
    val stress = remember(state, sleep) {
        state.sessions.filter { !it.isExercise && !it.isLowQuality && it.timestamp in sleep.end..(sleep.end + 4 * 3600_000L) }.minByOrNull { it.timestamp }?.stressBaevsky
    }
    val r = report
    if (r == null) Text("Reading the night…", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(8.dp))
    else {
        SleepReportCards(r, summary, stress, latest = day == com.pulsehrv.app.mobile.ReadingTrends.dayStart(System.currentTimeMillis())) { morning = true }
        if (morning) MorningDialog(r) { morning = false }
    }
}
