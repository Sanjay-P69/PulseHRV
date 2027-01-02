package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.strap.StrapExercise
import kotlin.math.roundToInt

/** What the chest strap heard during a day's workouts, with the watch beside it. Pure Kotlin. */
data class StrapWorkout(
    /** Minutes of workout time the strap recorded, of [totalMin]. */
    val heardMin: Int,
    val totalMin: Int,
    val average: Int,
    val highest: Int,
    val lowest: Int,
    /** Beats a minute the heart fell in the first minute after finishing; null when not measured. */
    val recovery: Int?,
    val parts: List<Part>,
    /** The watch over the same workouts, for comparison only. */
    val watchAverage: Int?,
    val watchHighest: Int?
) {
    /** One Fitify workout, such as the warm-up. Heart figures are null when the strap heard none of it. */
    data class Part(val name: String, val minutes: Int, val heardMin: Int, val average: Int?, val highest: Int?)

    /** The strap leads the report's heart rate when it heard this much. */
    val mostlyStrap: Boolean get() = heardMin * 100 >= totalMin * 80

    companion object {
        private const val MIN = 60_000L

        /** Null when the strap heard less than a minute of the workouts. */
        fun of(workouts: List<FitifyWorkout>, mine: List<StrapExercise>, watch: List<Pair<Long, Int>>): StrapWorkout? {
            val windows = workouts.sortedBy { it.start }.map { it to (it.start until it.start + it.minutes * MIN) }
            if (windows.isEmpty()) return null
            val to = windows.maxOf { it.second.last }
            // The strap sends about one figure a second, so seconds heard is the count of distinct seconds.
            val strap = mine.flatMap { it.times }.filter { it.second > 0 }.distinctBy { it.first / 1000 }
            fun inside(all: List<Pair<Long, Int>>) = all.filter { s -> windows.any { s.first in it.second } }
            val heard = inside(strap)
            if (heard.size < 60) return null
            fun minutes(n: Int, of: Int) = (n / 60.0).roundToInt().coerceAtMost(of)
            val total = workouts.sumOf { it.minutes }
            val parts = windows.map { (w, span) ->
                val s = strap.filter { it.first in span }
                Part(w.name, w.minutes, minutes(s.size, w.minutes), s.takeIf { it.isNotEmpty() }?.map { it.second }?.average()?.roundToInt(), s.maxOfOrNull { it.second })
            }
            val beside = inside(watch)
            return StrapWorkout(
                minutes(heard.size, total), total,
                heard.map { it.second }.average().roundToInt(), heard.maxOf { it.second }, heard.minOf { it.second },
                // Only a drop measured at the end of these workouts, not of an earlier recording.
                mine.filter { it.recovery != null && it.end >= to - 2 * MIN && it.start <= to }.maxByOrNull { it.end }?.recovery,
                parts,
                beside.takeIf { it.isNotEmpty() }?.map { it.second }?.average()?.roundToInt(),
                beside.maxOfOrNull { it.second }
            )
        }

        /** The same limits and words as the watch's exercise summary. */
        fun recoveryWords(drop: Int): String = when {
            drop >= 20 -> "Heart rate fell $drop bpm in the first minute: quick recovery."
            drop >= 12 -> "Heart rate fell $drop bpm in the first minute: normal recovery."
            else -> "Heart rate fell only $drop bpm in the first minute. Slow recovery can follow fatigue, heat or dehydration; ease off if it stays low."
        }
    }
}
