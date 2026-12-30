package com.pulsehrv.app.mobile.ui.insight

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.fitify.FitifyStore
import com.pulsehrv.app.mobile.insights.HeartTimeline
import com.pulsehrv.app.mobile.insights.Movement
import com.pulsehrv.app.mobile.insights.QuietTimes
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import com.pulsehrv.app.mobile.ui.common.*
import com.pulsehrv.app.mobile.ui.today.stateColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MIN = 60_000L
private const val DAY_MS = 24 * 60 * MIN

/** Something that was going on at a time of the day. */
internal data class Doing(val from: Long, val to: Long, val name: String)

/** The chosen day's heart rate, read from Health Connect, with sleep, exercise, breathing and HRV readings on it. */
@Composable
internal fun DayHeart(state: InsightUiState, day: Long, now: Long, compact: Boolean = false, bare: Boolean = false, title: String? = null) =
    DayHeart(state.sessions, state.sleep, state.workouts, state.skips, state.baseline, day, now, compact, bare, title)

/** The same from the readings themselves, for Today. */
@Composable
internal fun DayHeart(
    sessions: List<MeasurementSession>, nights: List<HealthConnectRepository.Sleep>, workouts: List<HealthConnectRepository.Workout>,
    skipped: List<SkippedReadings.Skip>, baseline: ReadingInsights.Baseline, day: Long, now: Long, compact: Boolean = false, bare: Boolean = false, title: String? = null
) {
    val context = LocalContext.current
    val pulled by com.pulsehrv.app.mobile.data.Refresh.tick.collectAsState()
    // A new day starts blank; a pull to refresh keeps the graph up while it reads again.
    val samples by key(day) { produceState<List<Pair<Long, Int>>?>(null, pulled) { value = HealthConnectRepository.heartRate(context, day, day + DAY_MS - 1) } }
    val practices by remember { PracticeStore(context).data }.collectAsState()
    val fitify by remember { FitifyStore(context).data }.collectAsState()
    val sleep = remember(nights, day) {
        nights.filter { it.end > day && it.start < day + DAY_MS }.map { Doing(maxOf(it.start, day), minOf(it.end, day + DAY_MS), "Sleep") }
    }
    val exercise = remember(workouts, fitify, day) {
        val mine = fitify.workouts.filter { it.start in day until day + DAY_MS }.map { Doing(it.start, it.start + it.minutes * MIN, it.name) }
        mine + com.pulsehrv.app.mobile.insights.HistoryActivity.others(fitify.workouts, workouts)
            .filter { it.start in day until day + DAY_MS }.map { Doing(it.start, it.end, it.title ?: it.type) }
    }
    val breathing = remember(practices, day) {
        practices.history.filter { it.timestamp in day until day + DAY_MS }.map { Doing(it.timestamp, it.endTs, it.name ?: "Breathing practice") }
    }
    val moved by key(day) { produceState<Movement.Day?>(null, pulled) { value = HealthConnectRepository.movement(context, day, minOf(day + DAY_MS, System.currentTimeMillis())) } }
    val skips = remember(skipped, day) { SkippedReadings.inRange(skipped, day, day + DAY_MS).map { it.timestamp to it.reason } }
    val readings = remember(sessions, day) { sessions.filter { it.timestamp in day until day + DAY_MS && !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f } }
    DayHeartCard(samples, day, now, sleep, exercise, breathing, readings, baseline, compact, bare, title, moved, skips)
}

/** [samples] is null while they are being read. */
@Composable
internal fun DayHeartCard(
    samples: List<Pair<Long, Int>>?, day: Long, now: Long, sleep: List<Doing>, exercise: List<Doing>, breathing: List<Doing>,
    readings: List<MeasurementSession>, baseline: ReadingInsights.Baseline,
    /** Legend and totals wait behind "Read more". */ compact: Boolean = false,
    /** Inside another card: no frame and no heading. */ bare: Boolean = false,
    heading: String? = null,
    /** Steps, floors and walks of the day. */ moved: Movement.Day? = null,
    /** Hourly readings the watch could not take, with its reason: they say why the heart rate is missing. */ skips: List<Pair<Long, String>> = emptyList()
) = Surface(shape = if (bare) androidx.compose.ui.graphics.RectangleShape else RoundedCornerShape(28.dp), color = if (bare) androidx.compose.ui.graphics.Color.Transparent else HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
    Column(Modifier.padding(if (bare) 0.dp else 14.dp)) {
        var more by rememberSaveable(day) { mutableStateOf(false) }
        val full = !compact || more
        val title = heading ?: if (now - day in 0 until DAY_MS) "Your heart, today" else "Your heart, " + SimpleDateFormat("d MMMM", Locale.getDefault()).format(Date(day))
        if (compact && !bare) Text(title, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, modifier = Modifier.padding(bottom = 6.dp))
        if (samples == null || samples.isEmpty()) {
            if (!compact) Text(title, color = HealthColors.titleColor, fontSize = TypeScale.title)
            Text(if (samples == null) "Reading heart rate…" else "No heart rate from the watch for this day. In Samsung Health on the watch, set heart rate to Measure continuously, and allow heart rate in Settings, Health Connect.",
                color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(top = 8.dp))
            return@Column
        }
        val lines = remember(samples) { HeartTimeline.lines(samples) }
        val awake = HealthColors.zones[3]; val asleep = HealthColors.zones[0]; val moving = HealthColors.zones[1]; val breath = HealthColors.teal
        val walking = HealthColors.zones[2]; val none = HealthColors.subtitleColor
        // A walk that is already there as exercise or breathing is not drawn twice.
        val walks = moved?.walks.orEmpty().filter { w -> (exercise + breathing + sleep).none { it.from < w.to && it.to > w.from } }
        val things = breathing.map { it to breath } + exercise.map { it to moving } + walks.map { Doing(it.from, it.to, "Walking") to walking } + sleep.map { it to asleep }
        val time = SimpleDateFormat("h:mm a", Locale.getDefault()); val hour = SimpleDateFormat("h a", Locale.getDefault())
        // Today's graph ends at the present hour: no blank stretch for hours still to come.
        val end = if (now - day in 0 until DAY_MS) maxOf(now, day + 60 * MIN) else day + DAY_MS
        val quiet = remember(samples, skips, day, end / (10 * MIN)) { QuietTimes.of(samples, skips, day, end, live = end < day + DAY_MS) }
        val hours = (0..8).map { day + it * 3 * 60 * MIN }.filter { it <= end - 90 * MIN || end == day + DAY_MS }.map { it to hour.format(Date(it)) }
        HeartCard(
            pill = "Day", pillColor = awake, title = title,
            lines = lines, from = day, to = end,
            colorAt = { t, _ -> things.firstOrNull { t in it.first.from..it.first.to }?.second ?: awake },
            xLabels = if (end < day + DAY_MS) hours + (end to "now") else hours,
            reading = { at ->
                val doing = things.firstOrNull { at in it.first.from..it.first.to }
                val near = readings.minByOrNull { abs(it.timestamp - at) }?.takeIf { abs(it.timestamp - at) <= 20 * MIN }
                val bpm = HeartTimeline.at(samples, at)
                CardReading(
                    // Without a heart rate there is nothing to say you were awake, and later hours have not happened.
                    listOfNotNull(time.format(Date(at)), doing?.first?.name ?: "Awake".takeIf { bpm != null } ?: quiet.firstOrNull { at in it.from..it.to }?.why?.word).joinToString(" · "),
                    bpm, doing?.second ?: awake,
                    near?.let { val st = ReadingInsights.state(it, baseline); "HRV ${it.rmssdStandard.roundToInt()} ms · ${toneSymbol(st.tone)} ${st.title}" } ?: ""
                )
            },
            description = "Heart rate through the day, from ${samples.minOf { it.second }} to ${samples.maxOf { it.second }} bpm",
            bands = sleep.map { CardBand(it.from, it.to, asleep, "Sleep") } +
                exercise.map { CardBand(it.from, it.to, moving, it.name) } + walks.map { CardBand(it.from, it.to, walking, "%,d steps".format(it.steps)) } +
                quiet.map { CardBand(it.from, it.to, none, it.why.word) } + breathing.map { CardBand(it.from, it.to, breath, it.name) },
            marks = readings.map { CardMark(it.timestamp, "${it.rmssdStandard.roundToInt()}", stateColor(ReadingInsights.state(it, baseline))) },
            legend = if (!full) emptyList() else listOf(CardLegend("Awake", awake), CardLegend("Sleep", asleep), CardLegend("Exercise", moving), CardLegend("Breathing", breath)) +
                (if (walks.isEmpty()) emptyList() else listOf(CardLegend("Walking", walking))) + (if (quiet.isEmpty()) emptyList() else listOf(CardLegend("No heart rate", none))),
            totals = if (!full) emptyList() else listOf("Lowest" to "${samples.minOf { it.second }} bpm", "Average" to "${samples.map { it.second }.average().roundToInt()} bpm",
                "Highest" to "${samples.maxOf { it.second }} bpm"),
            note = if (!full) "" else "Swipe sideways. Boxed numbers are HRV in ms." + if (quiet.any { it.why != QuietTimes.Why.UNKNOWN }) " Times with no heart rate are approximate." else "",
            head = !compact,
            width = 1200.dp * ((end - day).toFloat() / DAY_MS),
            // Inside the HRV card the graph opens at the latest reading, not at midnight.
            startAt = if (bare) readings.maxOfOrNull { it.timestamp } ?: samples.last().first else samples.first().first
        )
        moved?.text?.let { Text(it, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, modifier = Modifier.padding(top = 8.dp)) }
        if (compact) TextButton(onClick = { more = !more }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(if (more) "Show less" else "Read more", color = HealthColors.teal, fontSize = TypeScale.body)
        }
    }
}
