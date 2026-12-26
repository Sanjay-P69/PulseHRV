package com.pulsehrv.app.mobile.workout

import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.fitify.Muscles
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * One day's workouts, worked out for the report: totals, how hard each muscle worked (1 to 5, all strength
 * exercises of the day added together; stretches not counted) and time in each heart-rate zone. Pure Kotlin.
 */
data class WorkoutDay(
    val workouts: List<FitifyWorkout>,
    val minutes: Int,
    val calories: Int,
    /** Muscle to 1..5, strongest first. */
    val muscles: List<kotlin.Pair<String, Int>>,
    val heart: Heart?
) {
    data class Zone(val name: String, val fromBpm: Int, val toBpm: Int, val minutes: Int)
    data class Heart(val samples: List<kotlin.Pair<Long, Int>>, val average: Int, val highest: Int, val zones: List<Zone>)

    companion object {
        val FRONT = listOf("Chest", "Shoulders", "Front of arms", "Abs", "Side waist", "Front thighs", "Shins")
        val BACK = listOf("Upper back", "Back", "Back of arms", "Lower back", "Glutes", "Hamstrings", "Calves")
        private val ZONE_NAMES = listOf("Light", "Moderate", "Vigorous", "Hard", "Very hard")

        fun of(workouts: List<FitifyWorkout>, muscles: Map<String, Muscles>, heartSamples: List<kotlin.Pair<Long, Int>>, age: Int?): WorkoutDay =
            WorkoutDay(workouts.sortedBy { it.start }, workouts.sumOf { it.minutes }, workouts.sumOf { it.calories }, muscleLevels(workouts, muscles), heart(heartSamples, age))

        /** Each strength exercise adds its level once per set (at least once); the day's total is then put on a 1..5 scale. */
        internal fun muscleLevels(workouts: List<FitifyWorkout>, muscles: Map<String, Muscles>): List<kotlin.Pair<String, Int>> {
            val sum = HashMap<String, Double>()
            for (w in workouts) for (e in w.exercises) {
                val m = muscles[e.name]?.takeIf { !it.stretch } ?: continue
                val times = e.sets.size.coerceAtLeast(1)
                m.levels.forEach { (k, v) -> sum[k] = (sum[k] ?: 0.0) + v * times }
            }
            val top = sum.values.maxOrNull() ?: return emptyList()
            return sum.map { (k, v) -> k to ceil(5 * v / top).toInt().coerceIn(1, 5) }.sortedWith(compareByDescending<kotlin.Pair<String, Int>> { it.second }.thenByDescending { sum[it.first] })
        }

        /** Where each zone starts, and the highest heart rate last. */
        fun edges(age: Int?): List<Int> {
            val max = (208 - 0.7 * (age ?: 40)).roundToInt()
            return listOf(0.5, 0.6, 0.7, 0.8, 0.9, 1.0).map { (it * max).roundToInt() }
        }

        /** Highest heart rate from age (Tanaka: 208 − 0.7 × age), zones at 50, 60, 70, 80 and 90 % of it. Null without samples. */
        internal fun heart(samples: List<kotlin.Pair<Long, Int>>, age: Int?): Heart? {
            if (samples.size < 2) return null
            val edges = edges(age)
            val minutes = DoubleArray(5)
            samples.zipWithNext().forEach { (a, b) ->
                val gap = (b.first - a.first).coerceAtMost(60_000L) / 60_000.0 // a long gap is a pause, not time in a zone
                val z = (0 until 5).lastOrNull { a.second >= edges[it] } ?: return@forEach
                minutes[z] += gap
            }
            val zones = (0 until 5).map { Zone(ZONE_NAMES[it], edges[it], edges[it + 1] - 1, minutes[it].roundToInt()) }
            return Heart(samples, samples.map { it.second }.average().roundToInt(), samples.maxOf { it.second }, zones)
        }
    }
}
