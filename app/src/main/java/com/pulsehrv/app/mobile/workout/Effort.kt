package com.pulsehrv.app.mobile.workout

import com.pulsehrv.app.mobile.PersonalNormal
import kotlin.math.roundToInt

/** What is known about one day's exercise. */
sealed interface DayEffort {
    data object Rest : DayEffort
    /** There was a workout, but no (or too little) heart rate to judge it by. */
    data object Unknown : DayEffort
    data class Points(val result: Effort.Result) : DayEffort

    val points: Int? get() = when (this) { Rest -> 0; Unknown -> null; is Points -> result.points }
}

/**
 * How hard the day's exercise was, as one number: the minutes in each heart-rate zone times 1 to 5, added up
 * (Edwards' training load, 1993). Pure Kotlin.
 */
object Effort {
    private const val MIN = 60_000L

    data class Result(/** Whole minutes in each zone, light to very hard. */ val minutes: List<Int>) {
        val perZone: List<Int> get() = minutes.mapIndexed { i, m -> m * (i + 1) }
        val points: Int get() = perZone.sum()
    }

    /** Start and end of each stretch of exercise, overlapping ones joined, oldest first. */
    fun merge(spans: List<Pair<Long, Long>>): List<Pair<Long, Long>> {
        val out = mutableListOf<Pair<Long, Long>>()
        spans.filter { it.second > it.first }.sortedBy { it.first }.forEach { s ->
            val last = out.lastOrNull()
            if (last != null && s.first <= last.second) out[out.lastIndex] = last.first to maxOf(last.second, s.second) else out += s
        }
        return out
    }

    /** Whole minutes in each zone inside [spans]. [edges]: where each zone starts. A long gap is a pause, not time in a zone. */
    fun zoneMinutes(samples: List<Pair<Long, Int>>, spans: List<Pair<Long, Long>>, edges: List<Int>): List<Int> {
        val m = DoubleArray(edges.size)
        each(samples, spans) { bpm, ms -> edges.indexOfLast { bpm >= it }.takeIf { it >= 0 }?.let { m[it] += ms / MIN.toDouble() } }
        // Rounded together, so the parts never add up to more than the whole.
        val whole = m.map { it.toInt() }.toMutableList()
        m.indices.sortedByDescending { m[it] - whole[it] }.take(m.sum().roundToInt() - whole.sum()).forEach { whole[it]++ }
        return whole
    }

    /** The day's effort; unknown when heart rate covers less than half of the exercise. */
    fun of(samples: List<Pair<Long, Int>>, spans: List<Pair<Long, Long>>, edges: List<Int>): DayEffort {
        val joined = merge(spans)
        if (joined.isEmpty()) return DayEffort.Rest
        var covered = 0L
        each(samples, joined) { _, ms -> covered += ms }
        if (covered * 2 < joined.sumOf { it.second - it.first }) return DayEffort.Unknown
        return DayEffort.Points(Result(zoneMinutes(samples, joined, edges)))
    }

    private inline fun each(samples: List<Pair<Long, Int>>, spans: List<Pair<Long, Long>>, add: (Int, Long) -> Unit) =
        samples.zipWithNext().forEach { (a, b) ->
            val inside = spans.sumOf { (from, to) -> (minOf(b.first, to) - maxOf(a.first, from)).coerceAtLeast(0L) }
            if (inside > 0) add(a.second, inside.coerceAtMost(MIN))
        }

    /** The usual effort of a workout day (the middle half); null under 7 judged workout days. */
    fun usual(days: Collection<DayEffort>): PersonalNormal.Range? =
        PersonalNormal.range(days.mapNotNull { (it as? DayEffort.Points)?.result?.points?.toFloat() })

    /** "light", "medium" or "high" beside the usual workout day. */
    fun word(points: Int, usual: PersonalNormal.Range?): String? = usual?.let {
        when { points < it.low.roundToInt() -> "light"; points > it.high.roundToInt() -> "high"; else -> "medium" }
    }
}
