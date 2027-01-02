package com.pulsehrv.app.mobile.ui.workout

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.UserProfile
import com.pulsehrv.app.mobile.data.Refresh
import com.pulsehrv.app.mobile.fitify.FitifyStore
import com.pulsehrv.app.mobile.insights.Days
import com.pulsehrv.app.mobile.insights.HeartTimeline
import com.pulsehrv.app.mobile.strap.StrapExerciseService
import com.pulsehrv.app.mobile.strap.StrapExercise
import com.pulsehrv.app.mobile.strap.StrapHeart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.pulsehrv.app.mobile.strap.StrapExercises
import com.pulsehrv.app.mobile.ui.common.*
import com.pulsehrv.app.mobile.workout.WorkoutDay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** An exercise that has no Fitify record: from the strap, or from another app. */
private data class Other(val start: Long, val end: Long, val name: String)

/**
 * Today's exercise as sideways heart-rate graphs: the Fitify workouts with each exercise marked, then any strap or
 * other-app exercise outside them. Nothing where no heart rate was recorded.
 */
@Composable
internal fun ExerciseGraphs(day: Long) {
    val context = LocalContext.current
    val data by remember { FitifyStore(context).data }.collectAsState()
    val shared by HealthConnectRepository.workouts.collectAsState()
    val setup by remember { com.pulsehrv.app.mobile.data.AppSetup.state(context) }.collectAsState()
    val run by StrapExerciseService.run.collectAsState()
    val tick by Refresh.tick.collectAsState()
    val next = Days.plus(day, 1)
    val mine = remember(data, day) { data.workouts.filter { it.start in day until next }.sortedBy { it.start } }
    val others = remember(mine, shared, setup, day, run.done, tick) {
        val strap = StrapExercises.read(context).filter { it.start in day until next }.map { Other(it.start, it.end, "Strap exercise") }
        val apps = setup.apps.map { it.pkg }.toSet()
        fun overlaps(a: Long, b: Long, c: Long, d: Long) = a < d && c < b
        // Two apps may share the same session: one graph for it.
        val theirs = shared.filter { it.source in apps && it.start in day until next }.map { Other(it.start, it.end, it.title ?: it.type) }
            .fold(emptyList<Other>()) { kept, t -> if (kept.any { overlaps(t.start, t.end, it.start, it.end) }) kept else kept + t }
        (strap + theirs.filterNot { t -> strap.any { overlaps(t.start, t.end, it.start, it.end) } })
            .filterNot { o -> mine.any { overlaps(o.start, o.end, it.start, it.start + it.minutes * 60_000L) } }
            .sortedBy { it.start }
    }
    if (mine.isNotEmpty()) {
        val from = mine.first().start; val to = mine.maxOf { it.start + it.minutes * 60_000L }
        val samples by produceState(emptyList<Pair<Long, Int>>(), from, to, tick) { value = HealthConnectRepository.heartRate(context, from - 60_000L, to + 120_000L) }
        val age = remember { UserProfile.load(context, HealthConnectRepository.profile.value).ageYears }
        // The watch alone, dashed, wherever the strap supplied the solid line.
        val watch by produceState(emptyList<Pair<Long, Int>>() to false, from, to, tick) {
            val own = HealthConnectRepository.watchHeart(context, from - 60_000L, to + 120_000L)
            val heard = withContext(Dispatchers.IO) { StrapHeart.exercises(context) }.flatMap { it.times }.filter { it.first in (from - 60_000L)..(to + 120_000L) }.sortedBy { it.first }
            value = (if (heard.isEmpty()) emptyList() else own.filter { StrapExercise.covered(heard)(it.first) }) to heard.isNotEmpty()
        }
        remember(samples, age) { WorkoutDay.heart(samples, age) }?.let { heart -> GraphCard { WorkoutHeartGraph(heart, mine, watch.first, watch.second) } }
    }
    others.forEach { o -> key(o.start) { OtherGraph(o, tick) } }
}

@Composable
private fun OtherGraph(o: Other, tick: Int) {
    val context = LocalContext.current
    val samples by produceState(emptyList<Pair<Long, Int>>(), o, tick) { value = HealthConnectRepository.heartRate(context, o.start, o.end) }
    if (samples.size < 2) return
    val strap by produceState(false, o, tick) { value = withContext(Dispatchers.IO) { StrapHeart.exercises(context) }.any { it.start < o.end && it.end > o.start } }
    val age = remember { UserProfile.load(context, HealthConnectRepository.profile.value).ageYears }
    val edges = remember(age) { WorkoutDay.edges(age) }
    val zones = HealthColors.zones; val plain = HealthColors.subtitleColor
    val lines = remember(samples) { HeartTimeline.lines(samples, stepMs = 15_000L, gapMs = 3 * 60_000L) }
    val from = samples.first().first; val to = maxOf(samples.last().first, from + 60_000L)
    val short = SimpleDateFormat("h:mm", Locale.getDefault()); val time = SimpleDateFormat("h:mm a", Locale.getDefault())
    val width = 1000.dp * ((to - from) / 3_600_000f).coerceIn(0.3f, 2.4f)
    fun colour(bpm: Int) = zones[(edges.indexOfLast { bpm >= it }).coerceIn(0, zones.lastIndex)]
    GraphCard {
        HeartCard(
            pill = "Exercise", pillColor = zones[1], title = o.name,
            lines = lines, from = from, to = to,
            colorAt = { _, v -> colour(v) },
            xLabels = (0..6).map { from + (to - from) * it / 6 }.map { it to short.format(Date(it)) },
            reading = { at ->
                val bpm = HeartTimeline.at(samples, at, withinMs = 2 * 60_000L)
                // The zone in words too, so colour is not the only sign.
                val zone = bpm?.let { v -> WorkoutDay.ZONE_NAMES.getOrNull(edges.indexOfLast { v >= it }.coerceAtMost(4))?.let { "$it zone" } ?: "Below light zone" }
                CardReading(time.format(Date(at)), bpm, bpm?.let(::colour) ?: plain, zone.orEmpty())
            },
            description = "${o.name}: heart rate from ${samples.minOf { it.second }} to ${samples.maxOf { it.second }} bpm",
            totals = listOf("Average" to "${samples.map { it.second }.average().roundToInt()} bpm", "Highest" to "${samples.maxOf { it.second }} bpm"),
            width = width, topReadout = true, bar = false,
            key = if (strap) "Heart line: strap, watch filling gaps." else "Heart line: watch only, no strap recording here."
        )
    }
}

@Composable
private fun GraphCard(content: @Composable ColumnScope.() -> Unit) =
    Surface(Modifier.padding(start = Space.l, end = Space.l, top = Space.s).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), content = content)
    }
