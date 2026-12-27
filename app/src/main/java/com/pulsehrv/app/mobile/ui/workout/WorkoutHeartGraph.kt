package com.pulsehrv.app.mobile.ui.workout

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.insights.HeartTimeline
import com.pulsehrv.app.mobile.ui.common.*
import com.pulsehrv.app.mobile.workout.WorkoutDay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** The workout card: heart rate coloured by zone, with each exercise's name (and round) above its stretch of time. */
@Composable
internal fun WorkoutHeartGraph(h: WorkoutDay.Heart, workouts: List<FitifyWorkout>) {
    // A morning and an evening workout get a card each, or the bands would be slivers.
    val blocks = remember(workouts) { HeartTimeline.blocks(workouts) }
    Column { blocks.forEach { BlockCard(h, it, alone = blocks.size == 1) } }
}

@Composable
private fun BlockCard(h: WorkoutDay.Heart, workouts: List<FitifyWorkout>, alone: Boolean) {
    val start = workouts.minOf { it.start }; val end = workouts.maxOf { it.start + it.minutes * 60_000L }
    val samples = remember(h, workouts) { if (alone) h.samples else h.samples.filter { it.first in (start - 60_000L)..(end + 120_000L) } }
    if (samples.size < 2) return
    // The watch's own record of the session (start and end through Health Connect) sets the real length.
    val recorded by HealthConnectRepository.workouts.collectAsState()
    val spans = remember(workouts, recorded) { HeartTimeline.exercises(workouts, recorded.map { it.start..it.end }) }
    val first = samples.first().first
    val from = minOf(first, spans.firstOrNull()?.from ?: first)
    val to = maxOf(samples.last().first, spans.lastOrNull()?.to ?: from).coerceAtLeast(from + 60_000L)
    val lines = remember(samples) { HeartTimeline.lines(samples, stepMs = 15_000L, gapMs = 3 * 60_000L) }
    val zones = HealthColors.zones
    fun zoneOf(bpm: Int) = h.zones.indexOfLast { bpm >= it.fromBpm }
    // The same rule as the day's totals: a long gap is a pause, not time in a zone.
    val minutes = remember(samples) {
        val m = DoubleArray(h.zones.size)
        samples.zipWithNext().forEach { (a, b) ->
            val inside = workouts.sumOf { w -> (minOf(b.first, w.start + w.minutes * 60_000L) - maxOf(a.first, w.start)).coerceAtLeast(0L) }
            zoneOf(a.second).takeIf { it >= 0 }?.let { m[it] += inside.coerceAtMost(60_000L) / 60_000.0 }
        }
        // Rounded together, so the parts never add up to more than the whole.
        val whole = m.map { it.toInt() }.toMutableList()
        m.indices.sortedByDescending { m[it] - whole[it] }.take(m.sum().roundToInt() - whole.sum()).forEach { whole[it]++ }
        whole.toList()
    }
    // Wide enough that the shortest stretch still holds its exercise's name.
    val shortest = spans.minOfOrNull { it.to - it.from }?.coerceAtLeast(1L) ?: (to - from)
    val width = (72.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale * ((to - from).toFloat() / shortest)).coerceAtMost(2400.dp)
    val time = SimpleDateFormat("h:mm a", Locale.getDefault()); val short = SimpleDateFormat("h:mm", Locale.getDefault())
    val teal = HealthColors.teal; val plain = HealthColors.subtitleColor
    HeartCard(
        pill = "Exercise", pillColor = zones[1],
        title = workouts.singleOrNull()?.name ?: "Workout",
        lines = lines, from = from, to = to,
        colorAt = { _, v -> zones[zoneOf(v).coerceAtLeast(0)] },
        xLabels = (0..8).map { from + (to - from) * it / 8 }.map { it to short.format(Date(it)) },
        reading = { at ->
            // The very end of the last exercise still belongs to it.
            val span = spans.firstOrNull { at >= it.from && at < it.to } ?: spans.lastOrNull()?.takeIf { at - it.to in 0L..1_000L }
            val bpm = HeartTimeline.at(samples, at, withinMs = 2 * 60_000L)
            val zone = bpm?.let { v -> h.zones.getOrNull(zoneOf(v))?.let { "${it.name} zone" } ?: "Below light zone" }
            CardReading(
                "${time.format(Date(at))} · ${span?.title ?: "Between exercises"}", bpm,
                zones.getOrNull(zoneOf(bpm ?: 0)) ?: plain,
                listOfNotNull(zone, span?.summary).joinToString(" · ")
            )
        },
        description = "Heart rate from ${samples.minOf { it.second }} to ${samples.maxOf { it.second }} bpm, with each exercise marked",
        modifier = Modifier.padding(top = 16.dp),
        bands = spans.map { CardBand(it.from, it.to, if (it.number % 2 == 0) teal else plain, it.name, if (it.rounds > 1) "${it.repeat} ${it.round}" else "") },
        legend = h.zones.indices.reversed().map { i -> CardLegend("${h.zones[i].name} ${h.zones[i].fromBpm}–${h.zones[i].toBpm}", zones[i], "${minutes[i]} min") },
        totals = listOf("Total time" to "${workouts.sumOf { it.minutes }} min", "Burned" to "${workouts.sumOf { it.calories }} cal",
            "Average" to "${samples.map { it.second }.average().roundToInt()} bpm"),
        note = "Swipe the graph sideways. Exercise times are estimated, as Fitify gives only the start and length of a workout.",
        width = width,
        topReadout = true
    )
}
