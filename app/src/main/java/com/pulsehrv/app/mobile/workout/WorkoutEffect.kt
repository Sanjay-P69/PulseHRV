package com.pulsehrv.app.mobile.workout

import kotlin.math.roundToInt

/** What a workout did: how long HRV took to come back, and how far the pulse fell in the first minute of rest. Pure. */
object WorkoutEffect {
    private const val MIN = 60_000L
    private const val HOUR = 60 * MIN

    /** One clear resting reading: when it began and ended, and its HRV. */
    data class Reading(val from: Long, val at: Long, val hrv: Int)
    /** [backAt]: the first reading after the workout that was at least [low]; null = not back by the last one. */
    data class Recovery(val end: Long, val before: Reading?, val after: List<Reading>, val low: Int, val high: Int, val backAt: Long?) {
        val minutesToUsual: Int? get() = backAt?.let { ((it - end) / MIN).toInt() }
    }

    /** Null when no reading was taken between the workout's end and [until]. */
    fun recovery(start: Long, end: Long, until: Long, readings: List<Reading>, low: Int, high: Int): Recovery? {
        val after = readings.filter { it.from >= end && it.at < until }.sortedBy { it.at }.ifEmpty { return null }
        val before = readings.filter { it.at <= start && it.at > start - 3 * HOUR }.maxByOrNull { it.at }
        return Recovery(end, before, after, low, high, after.firstOrNull { it.hrv >= low }?.at)
    }

    sealed interface Drop {
        data class Measured(val from: Int, val to: Int) : Drop { val beats get() = from - to }
        /** The pulse was already low at the end (a stretch or a walk), so a drop says nothing. */
        data object AlreadyLow : Drop
        data object NoData : Drop
    }

    /** Heart rate in the last 15 s against 45 to 75 s after [end]. [hardFrom]: the pulse from which the end counts as hard. */
    fun drop(samples: List<Pair<Long, Int>>, end: Long, hardFrom: Int): Drop {
        fun mean(from: Long, to: Long) = samples.filter { it.first in from..to }.takeIf { it.isNotEmpty() }?.map { it.second }?.average()?.roundToInt()
        val a = mean(end - 15_000, end) ?: return Drop.NoData
        if (a < hardFrom) return Drop.AlreadyLow
        val b = mean(end + 45_000, end + 75_000) ?: return Drop.NoData
        return Drop.Measured(a, b)
    }

    fun median(v: List<Int>): Int? = v.sorted().takeIf { it.size >= 3 }?.let { it[it.size / 2] }
}
