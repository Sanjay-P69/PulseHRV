package com.pulsehrv.app.mobile.ui.insight

import com.pulsehrv.app.mobile.strap.ReadingSource
import com.pulsehrv.app.mobile.strap.StrapBeats
import com.pulsehrv.app.mobile.strap.StrapExercise
import com.pulsehrv.app.mobile.strap.StrapHeart
import com.pulsehrv.app.mobile.strap.StrapPairs
import com.pulsehrv.app.mobile.ui.common.asPoint
import com.pulsehrv.app.mobile.ui.common.strapRecordings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
    val watch by key(day) { produceState<List<Pair<Long, Int>>?>(null, pulled) { value = HealthConnectRepository.watchHeart(context, day, day + DAY_MS - 1) } }
    val practices by remember { PracticeStore(context).data }.collectAsState()
    val fitify by remember { FitifyStore(context).data }.collectAsState()
    val sleep = remember(nights, day) {
        nights.filter { it.end > day && it.start < day + DAY_MS }.map { Doing(maxOf(it.start, day), minOf(it.end, day + DAY_MS), "Sleep") }
    }
    val night = remember(nights, day) { nights.filter { it.end > day && it.end <= day + DAY_MS }.maxByOrNull { it.end - it.start }?.let { Doing(it.start, it.end, "Sleep") } }
    val watchBefore by key(day) { produceState(emptyList<Pair<Long, Int>>(), pulled, night) {
        value = night?.takeIf { it.from < day }?.let { HealthConnectRepository.watchHeart(context, it.from, day - 1) }.orEmpty()
    } }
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
    val recorded = strapRecordings(day)
    val all = remember(sessions, recorded, day, night) {
        (sessions + recorded.mapNotNull { it.asPoint() }).distinctBy { it.id }
            .filter { it.timestamp in minOf(day, night?.from ?: day) until day + DAY_MS && !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }
    }
    // A watch reading of the same moment as a strap one is told with it, not drawn over it.
    val readings = remember(all) { StrapPairs.counted(all) }
    val beside = remember(all) { StrapPairs.companions(all) }
    val saved by StrapBeats.changes.collectAsState()
    val moments = remember(readings) { readings.filterNot { ReadingSource.isStrap(it) }.map { it.timestamp } }
    val strap by key(day) { produceState<StrapHeart.Day?>(null, pulled, saved, night, moments) {
        value = withContext(Dispatchers.IO) { StrapHeart.day(context, minOf(day, night?.from ?: day), day + DAY_MS - 1, moments) }
    } }
    val heard = strap
    val mine = watch
    val samples = remember(mine, heard) { if (mine == null || heard == null) null else StrapExercise.lay(mine, heard.beats, day, day + DAY_MS - 1) }
    val before = remember(watchBefore, heard, night) { night?.takeIf { it.from < day }?.let { StrapExercise.lay(watchBefore, heard?.beats.orEmpty(), it.from, day - 1) }.orEmpty() }
    DayHeartCard(samples, day, now, sleep, exercise, breathing, readings, baseline, compact, bare, title, moved, skips, night, before,
        watchBefore + mine.orEmpty(), heard?.beats.orEmpty(), heard?.hrv.orEmpty(), beside)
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
    /** Hourly readings the watch could not take, with its reason: they say why the heart rate is missing. */ skips: List<Pair<Long, String>> = emptyList(),
    /** Last night in full, and its heart rate from before midnight. */ night: Doing? = null, before: List<Pair<Long, Int>> = emptyList(),
    /** The watch's own heart rate and the strap's: where the strap was heard the watch is drawn dashed. */
    watch: List<Pair<Long, Int>> = emptyList(), strap: List<Pair<Long, Int>> = emptyList(),
    /** Strap HRV at the moment of a watch reading, and the watch reading of the moment of a strap one. */
    strapHrv: Map<Long, Int> = emptyMap(), watchBeside: Map<String, MeasurementSession> = emptyMap()
) = Surface(shape = if (bare) androidx.compose.ui.graphics.RectangleShape else RoundedCornerShape(28.dp), color = if (bare) androidx.compose.ui.graphics.Color.Transparent else HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
    Column(Modifier.padding(if (bare) 0.dp else 14.dp)) {
        var more by rememberSaveable(day) { mutableStateOf(false) }
        val full = !compact || more
        val title = heading ?: if (now - day in 0 until DAY_MS) "Your heart, today" else "Your heart, " + SimpleDateFormat("d MMMM", Locale.getDefault()).format(Date(day))
        if (compact && !bare) Text(title, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, modifier = Modifier.padding(bottom = 6.dp))
        if (samples == null || samples.isEmpty()) {
            if (!compact) Text(title, color = HealthColors.titleColor, fontSize = TypeScale.title)
            Text(if (samples == null) "Reading heart rate…" else "No heart rate from the watch for this day. In Samsung Health on the watch, set heart rate to Measure continuously, and allow heart rate in Settings, Health and profile, Sleep and workouts.",
                color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(top = 8.dp))
            return@Column
        }
        val lines = remember(samples) { HeartTimeline.withExtremes(HeartTimeline.lines(samples), samples) }
        val awake = HealthColors.zones[3]; val asleep = HealthColors.zones[0]; val moving = HealthColors.zones[1]; val breath = HealthColors.teal
        val walking = HealthColors.zones[2]; val none = HealthColors.subtitleColor
        // A walk that is already there as exercise or breathing is not drawn twice.
        val walks = moved?.walks.orEmpty().filter { w -> (exercise + breathing + sleep).none { it.from < w.to && it.to > w.from } }
        val things = breathing.map { it to breath } + exercise.map { it to moving } + walks.map { Doing(it.from, it.to, "Walking") to walking } + (sleep + listOfNotNull(night)).map { it to asleep }
        val time = SimpleDateFormat("h:mm a", Locale.getDefault()); val hour = SimpleDateFormat("h a", Locale.getDefault())
        // Today's graph ends at the present hour: no blank stretch for hours still to come.
        val end = if (now - day in 0 until DAY_MS) maxOf(now, day + 60 * MIN) else day + DAY_MS
        val quiet = remember(samples, skips, day, end / (10 * MIN)) { QuietTimes.of(samples, skips, day, end, live = end < day + DAY_MS) }
        // About five times fit across the card, so the step grows with the stretch shown.
        val every = when { end - day > 15 * 60 * MIN -> 6; end - day > 6 * 60 * MIN -> 3; end - day > 3 * 60 * MIN -> 2; else -> 1 } * 60 * MIN
        val hours = (0..(DAY_MS / every).toInt()).map { day + it * every }
            .filter { if (end == day + DAY_MS) true else it <= end - every / 2 }.map { it to hour.format(Date(it)) }
        // The whole day, or the sleep or the exercise stretched across the card.
        var view by rememberSaveable(day) { mutableStateOf("Whole day") }
        val stretches = listOfNotNull(
            (night ?: sleep.maxByOrNull { it.to - it.from })?.let { "Sleep" to (it.from to it.to) },
            exercise.takeIf { it.isNotEmpty() }?.let { e -> "Exercise" to (maxOf(day, e.minOf { it.from } - 10 * MIN) to minOf(end, e.maxOf { it.to } + 10 * MIN)) })
        val zoom = stretches.firstOrNull { it.first == view }?.second
        val from = zoom?.first ?: day
        val to = zoom?.second ?: end
        val all = if (zoom == null) samples else before + samples
        val inView = all.filter { it.first in from..to }
        // A stretch is drawn finely, as in the report; the whole day in five-minute steps.
        val fine = when { zoom == null -> 5 * MIN; view == "Exercise" -> 15_000L; else -> MIN }
        val gap = if (zoom == null) 20 * MIN else 12 * MIN
        val covered = remember(strap) { StrapExercise.covered(strap) }
        val dashed = remember(watch, strap, from, to, fine) {
            HeartTimeline.lines(watch.filter { it.first in from..to && covered(it.first) }.sortedBy { it.first }, fine, gap)
        }
        val strapped = strap.any { it.first in from..to }
        fun fromStrap(m: MeasurementSession) = ReadingSource.isStrap(m) || m.timestamp in strapHrv
        // The figures under Exercise leave out the rest either side of it.
        val counted = if (view == "Exercise" && zoom != null) inView.filter { s -> exercise.any { s.first in it.from..it.to } } else inView
        val step = when { to - from > 6 * 60 * MIN -> 120 * MIN; to - from > 2 * 60 * MIN -> 60 * MIN; to - from > 60 * MIN -> 30 * MIN; else -> 15 * MIN }
        val stamp = if (step < 60 * MIN) SimpleDateFormat("h:mm", Locale.getDefault()) else hour
        val zoomLabels = (-(DAY_MS / step).toInt()..(DAY_MS / step).toInt()).map { day + it * step }.filter { it >= from && it <= to - step / 3 }.map { it to stamp.format(Date(it)) }
        val bands = (if (view == "Sleep" && zoom != null) listOfNotNull(night) else sleep).map { CardBand(it.from, it.to, asleep, "Sleep") } +
            // Only sleep and exercise are named: a whole day has no room for more, and the box above says the rest.
            exercise.map { CardBand(it.from, it.to, moving, it.name) } + walks.map { CardBand(it.from, it.to, walking) } +
            quiet.map { CardBand(it.from, it.to, none) } + breathing.map { CardBand(it.from, it.to, breath) }
        // Each choice keeps its own chosen moment.
        key(view) { HeartCard(
            pill = "", pillColor = awake, title = title,
            below = {
                if (stretches.isNotEmpty()) @OptIn(ExperimentalLayoutApi::class) FlowRow(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (stretches.map { it.first } + "Whole day").forEach { name ->
                        val on = view == name || (zoom == null && name == "Whole day")
                        FilterChip(selected = on, onClick = { view = name }, leadingIcon = if (on) { { Icon(AppIcons.check, null, Modifier.size(18.dp)) } } else null, label = { Text(name, fontSize = TypeScale.body) }, modifier = Modifier.heightIn(min = 48.dp))
                    }
                }
            },
            lines = if (zoom == null) lines else HeartTimeline.withExtremes(HeartTimeline.lines(inView, fine, gap), inView), from = from, to = to,
            beside = dashed,
            colorAt = { t, _ -> things.firstOrNull { t in it.first.from..it.first.to }?.second ?: awake },
            xLabels = if (zoom != null) zoomLabels else if (end < day + DAY_MS) hours + (end to "now") else hours,
            reading = { at ->
                val doing = things.firstOrNull { at in it.first.from..it.first.to }
                val near = readings.minByOrNull { abs(it.timestamp - at) }?.takeIf { abs(it.timestamp - at) <= 20 * MIN }
                val bpm = HeartTimeline.at(all, at)
                CardReading(
                    // Without a heart rate there is nothing to say you were awake, and later hours have not happened.
                    listOfNotNull(time.format(Date(at)), doing?.first?.name ?: "Awake".takeIf { bpm != null } ?: quiet.firstOrNull { at in it.from..it.to }?.why?.word).joinToString(" · "),
                    bpm, doing?.second ?: awake,
                    near?.let { m ->
                        val st = ReadingInsights.state(m, baseline); val own = m.rmssdStandard.roundToInt()
                        val byStrap = if (ReadingSource.isStrap(m)) own else strapHrv[m.timestamp]
                        val byWatch = if (ReadingSource.isStrap(m)) watchBeside[m.id]?.rmssdStandard?.roundToInt() else own.takeIf { !m.isCamera }
                        val word = " · ${toneSymbol(st.tone)} ${st.title}"
                        when {
                            byStrap != null && byWatch != null -> "HRV strap $byStrap · watch $byWatch ms$word"
                            byStrap != null -> "Strap HRV $byStrap ms$word"
                            m.isCamera -> "Camera HRV $own ms$word"
                            else -> "Watch HRV $own ms$word"
                        }
                    } ?: "",
                    by = if (bpm == null) "" else if (covered(at)) "strap" else "watch"
                )
            },
            description = "Heart rate through the day, from ${samples.minOf { it.second }} to ${samples.maxOf { it.second }} bpm",
            bands = bands.filter { it.to > from && it.from < to }.map { if (zoom == null) it else it.copy(from = maxOf(it.from, from), to = minOf(it.to, to), name = if (view == "Exercise" && it.name != "Sleep") "" else it.name) },
            marks = readings.filter { it.timestamp in from..to }.map { CardMark(it.timestamp, "${it.rmssdStandard.roundToInt()}", stateColor(ReadingInsights.state(it, baseline)), square = fromStrap(it)) },
            legend = if (!full) emptyList() else listOf(CardLegend("Awake", awake), CardLegend("Sleep", asleep), CardLegend("Exercise", moving), CardLegend("Breathing", breath)) +
                (if (walks.isEmpty()) emptyList() else listOf(CardLegend("Walking", walking))) + (if (quiet.isEmpty()) emptyList() else listOf(CardLegend("No heart rate", none))) +
                (if (readings.none(::fromStrap)) emptyList() else listOf(CardLegend("Strap HRV", HealthColors.titleColor, square = true))) +
                (if (readings.all { ReadingSource.isStrap(it) }) emptyList() else listOf(CardLegend("Watch HRV", HealthColors.titleColor, ring = true))),
            totals = if (!full || counted.isEmpty()) emptyList() else listOf("Lowest" to "${counted.minOf { it.second }} bpm", "Average" to "${HeartTimeline.average(counted)} bpm",
                "Highest" to "${counted.maxOf { it.second }} bpm"),
            key = when { !strapped -> "Heart line: watch only, no strap recording here."; dashed.isEmpty() -> "Solid line: strap, watch filling gaps."; else -> "Solid line: strap, watch filling gaps. Dashed: watch." },
            note = if (full && quiet.any { it.why != QuietTimes.Why.UNKNOWN }) "Times with no heart rate are approximate." else "",
            head = !compact,
            wholeDay = true,
            // Inside the HRV card the graph opens at the latest reading, not at midnight.
            startAt = when {
                zoom == null -> if (bare) readings.maxOfOrNull { it.timestamp } ?: samples.last().first else samples.last().first
                view == "Sleep" -> inView.minByOrNull { it.second }?.first ?: from
                else -> inView.maxByOrNull { it.second }?.first ?: from
            }
        ) }
        moved?.text?.let { Text(it, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, modifier = Modifier.padding(top = 8.dp)) }
        if (compact) TextButton(onClick = { more = !more }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(if (more) "Show less" else "Read more", color = HealthColors.teal, fontSize = TypeScale.body)
        }
    }
}
