package com.pulsehrv.app.mobile.ui.insight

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
import com.pulsehrv.app.mobile.ui.today.DayProgressCard
import com.pulsehrv.app.mobile.ui.today.stateColor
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
    val days = remember(state.sessions, today) { insightDates(state.sessions, today).sorted() }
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
    if (pick) {
        // The calendar works in UTC midnights; the app in local ones.
        fun utc(local: Long): Long { val c = Calendar.getInstance().apply { timeInMillis = local }
            return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)) }.timeInMillis }
        val byUtc = remember(days) { days.associateBy(::utc) }
        val ps = rememberDatePickerState(initialSelectedDateMillis = utc(day), selectableDates = object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in byUtc })
        DatePickerDialog(onDismissRequest = { pick = false },
            confirmButton = { TextButton(onClick = { ps.selectedDateMillis?.let { byUtc[it] }?.let(onDay); pick = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { pick = false }) { Text("Cancel") } }) { DatePicker(ps) }
    }
}

/** Where the dots of one day stand: by the clock, from the first to the last reading. */
private fun byTime(list: List<MeasurementSession>): List<Dot> {
    val t0 = list.first().timestamp; val span = (list.last().timestamp - t0).coerceAtLeast(1L).toFloat()
    return list.map { Dot(if (list.size == 1) 0.5f else (it.timestamp - t0) / span, it.rmssdStandard, f("h:mm a", it.timestamp)) }
}

@Composable
internal fun DayView(state: InsightUiState, day: Long, now: Long, onOpen: (MeasurementSession) -> Unit, onDelete: (Set<String>) -> Unit) = Column {
    val b = state.baseline
    val readings = remember(state, day) { state.sessions.filter { it.timestamp in day until day + DAY && !it.isExercise }.sortedBy { it.timestamp } }
    val good = readings.filter { !it.isLowQuality && it.rmssdStandard > 0f }
    val band = PersonalNormal.reference(PersonalNormal.Kind.DAYTIME, b.normal).range
    ChartCard(dayHeadline(good)) {
        if (good.isNotEmpty()) { DotChart(byTime(good), band, "HRV in ms", Modifier.padding(top = 8.dp), big = true); BandNote(band, b.isPersonal) }
        else Text("Nothing to draw for this day.", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(4.dp))
    }
    ReadingList(if (day == ReadingTrends.dayStart(now)) "Readings today" else "Readings", readings, SkippedReadings.inRange(state.skips, day, day + DAY), b, onOpen, onDelete)
    SectionHead("Progress of the day")
    // The card brings its own side margins for Today; take them back here.
    Box(Modifier.layoutWide(16.dp)) { DayProgressCard(readings, b) }
}

internal fun dayHeadline(good: List<MeasurementSession>): String = when {
    good.isEmpty() -> "No clear readings"
    good.size == 1 -> "One clear reading"
    good.maxOf { it.rmssdStandard } - good.minOf { it.rmssdStandard } < 3f -> "Steady through the day"
    else -> "Highest at ${f("h:mm a", good.maxBy { it.rmssdStandard }.timestamp)}, lowest at ${f("h:mm a", good.minBy { it.rmssdStandard }.timestamp)}"
}

/** Readings newest first, with the skipped automatic ones as grey rows at their time. Select marks several to delete. */
@Composable
private fun ReadingList(title: String, readings: List<MeasurementSession>, skips: List<SkippedReadings.Skip>, b: ReadingInsights.Baseline, onOpen: (MeasurementSession) -> Unit, onDelete: ((Set<String>) -> Unit)?) {
    var picked by remember(readings) { mutableStateOf<Set<String>?>(null) }
    var sure by remember { mutableStateOf(false) }
    SectionHead(title, action = if (readings.isEmpty() || onDelete == null) null else if (picked == null) "Select" else "Done", onAction = { picked = if (picked == null) emptySet() else null })
    val rows: List<Any> = (readings + skips).sortedByDescending { if (it is MeasurementSession) it.timestamp else (it as SkippedReadings.Skip).timestamp }
    if (rows.isEmpty()) HistoryRow("No readings", "", HealthColors.subtitleColor, "", 0, 1, null)
    rows.forEachIndexed { i, r ->
        if (r is SkippedReadings.Skip) HistoryRow(f("h:mm a", r.timestamp), "Skipped, ${SkippedReadings.describe(r.reason)}", HealthColors.subtitleColor, "", i, rows.size, null)
        else {
            val s = r as MeasurementSession; val st = ReadingInsights.state(s, b); val p = picked
            HistoryRow(f("h:mm a", s.timestamp), if (s.isLowQuality) "Not clear" else "${toneSymbol(st.tone)} ${st.title}", if (s.isLowQuality) HealthColors.subtitleColor else stateColor(st),
                if (s.isLowQuality) "–" else HistoryMetric.HRV.show(s.rmssdStandard), i, rows.size, onClick = { if (p == null) onOpen(s) else picked = if (s.id in p) p - s.id else p + s.id },
                leading = if (p == null) null else ({ Checkbox(checked = s.id in p, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp)) }))
        }
    }
    picked?.let { p ->
        Button(onClick = { sure = true }, enabled = p.isNotEmpty(), modifier = Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HealthColors.danger, contentColor = HealthColors.onAccent)) { Text("Delete ${p.size} ${if (p.size == 1) "reading" else "readings"}", fontSize = TypeScale.body) }
        if (sure) AlertDialog(onDismissRequest = { sure = false }, title = { Text("Delete ${p.size} ${if (p.size == 1) "reading" else "readings"}?") },
            text = { Text("They will be removed from your charts and averages. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { sure = false; picked = null; onDelete?.invoke(p) }) { Text("Delete", color = HealthColors.danger) } },
            dismissButton = { TextButton(onClick = { sure = false }) { Text("Keep") } })
    }
}

@Composable
internal fun NightView(state: InsightUiState, day: Long, onOpen: (MeasurementSession) -> Unit) = Column {
    val n = remember(state, day) { nightSummary(state, day) }
    val good = n.points.filter { !it.lowQuality && it.rmssd > 0f }.sortedBy { it.time }
    val b = state.baseline
    val band = PersonalNormal.reference(PersonalNormal.Kind.NIGHT, b.normal).range
    NightHeart(state, day)
    ChartCard(n.title) {
        Text(n.text, color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        if (good.isNotEmpty()) {
            val t0 = good.first().time; val span = (good.last().time - t0).coerceAtLeast(1L).toFloat()
            DotChart(good.map { Dot(if (good.size == 1) 0.5f else (it.time - t0) / span, it.rmssd, f("h a", it.time)) }, band, "Night HRV in ms", Modifier.padding(top = 8.dp), big = true)
            BandNote(band, b.isPersonal)
        }
    }
    SectionHead("This night")
    val rows = listOfNotNull(
        n.sleep?.let { Triple("Asleep", "", "${it.asleepMinutes / 60} h ${"%02d".format(it.asleepMinutes % 60)} m") },
        n.sleep?.let { Triple("In bed", "", "${it.minutes / 60} h ${"%02d".format(it.minutes % 60)} m") },
        n.avgRmssd?.let { v -> Triple("Night HRV", when (band.place(v)) { PersonalNormal.Place.ABOVE -> "Above normal"; PersonalNormal.Place.BELOW -> "Below normal"; else -> "Normal" }, HistoryMetric.HRV.show(v)) },
        n.lowestHr?.let { Triple("Lowest heart rate", "", "$it\u00A0bpm") }
    )
    rows.forEachIndexed { i, (a, w, v) -> HistoryRow(a, w, if (w.startsWith("Below")) HealthColors.moderate else HealthColors.optimal, v, i, rows.size, null) }
    if (rows.isEmpty()) HistoryRow("No night data", "", HealthColors.subtitleColor, "", 0, 1, null)
    var more by remember { mutableStateOf(false) }
    Spacer(Modifier.height(12.dp))
    ListRow("More about this night", "Sleep stages, heart rate, the week and tonight", 0, 1, onClick = { more = !more }, arrow = if (more) AppIcons.up else AppIcons.down)
    if (more) Box(Modifier.padding(top = 8.dp)) { NightDetails(n) }
    val readings = state.sessions.filter { it.timestamp in n.windowStart until n.windowEnd }.sortedBy { it.timestamp }
    ReadingList("Night readings", readings, SkippedReadings.inRange(state.skips, n.windowStart, n.windowEnd), b, onOpen, onDelete = null)
}
