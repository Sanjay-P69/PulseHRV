package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.fitify.FitifyExercise
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import kotlin.math.abs
import kotlin.math.roundToInt

/** Heart rate over time, and where each exercise falls on it. Pure Kotlin. */
object HeartTimeline {
    private const val MIN = 60_000L
    /** Seconds allowed for one repetition, and for a set nobody could read. */
    private const val REP_SEC = 3
    private const val UNKNOWN_SEC = 45
    /** Rest after a set counted in reps (Fitify gives no time for these sets, so reps alone would make them too short). */
    private const val REP_REST_SEC = 20

    /** [number] is the exercise's place in the workout, the same in every round. */
    data class Span(val name: String, val summary: String, val from: Long, val to: Long, val number: Int = 0, val round: Int = 1, val rounds: Int = 1, val backToBack: Boolean = false) {
        /** What a repeat is called: Tabata does an exercise's sets together, other workouts repeat the whole round. */
        val repeat: String get() = if (backToBack) "Set" else "Round"
        val title: String get() = if (rounds > 1) "$name · $repeat $round of $rounds" else name
    }

    /**
     * The samples (oldest first) as lines to draw: one point per [stepMs] (the average), and a new line
     * after a silence longer than [gapMs], so nothing is drawn where the watch sent nothing.
     */
    fun lines(samples: List<Pair<Long, Int>>, stepMs: Long = 5 * MIN, gapMs: Long = 20 * MIN): List<List<Pair<Long, Int>>> {
        val points = samples.groupBy { it.first / stepMs }.values.map { g ->
            g.map { it.first }.average().toLong() to g.map { it.second }.average().roundToInt()
        }.sortedBy { it.first }
        val out = mutableListOf<MutableList<Pair<Long, Int>>>()
        points.forEach { p ->
            val last = out.lastOrNull()?.last()
            if (last == null || p.first - last.first > gapMs) out += mutableListOf(p) else out.last() += p
        }
        return out
    }

    /**
     * [lines] bent through the day's single highest and lowest samples, so that the numbers written on the graph are
     * the same as the "Highest" and "Lowest" under it, not five-minute averages.
     */
    fun withExtremes(lines: List<List<Pair<Long, Int>>>, samples: List<Pair<Long, Int>>, gapMs: Long = 20 * MIN): List<List<Pair<Long, Int>>> {
        val ends = listOfNotNull(samples.maxByOrNull { it.second }, samples.minByOrNull { it.second }).distinct()
        val out = lines.map { it.toMutableList() }
        ends.forEach { e ->
            val line = out.minByOrNull { l -> l.minOf { abs(it.first - e.first) } } ?: return@forEach
            if (line.minOf { abs(it.first - e.first) } <= gapMs) { line += e; line.sortBy { it.first } }
        }
        return out
    }

    /**
     * The average heart rate, with every [stepMs] of the day counting once. The watch sends many more samples
     * during exercise than at rest, so a plain average of the samples reads far too high.
     */
    fun average(samples: List<Pair<Long, Int>>, stepMs: Long = 5 * MIN): Int? =
        samples.groupBy { it.first / stepMs }.values.map { g -> g.map { it.second }.average() }
            .takeIf { it.isNotEmpty() }?.average()?.roundToInt()

    /** Stretches of [from] to [to] longer than [gapMs] for which the watch sent no heart rate. */
    fun gaps(samples: List<Pair<Long, Int>>, from: Long, to: Long, gapMs: Long = 20 * MIN): List<Pair<Long, Long>> =
        (listOf(from) + samples.map { it.first }.filter { it in from..to } + to).zipWithNext().filter { (a, b) -> b - a > gapMs }

    /** The heart rate measured nearest to [time], or null when none was within [withinMs]. */
    fun at(samples: List<Pair<Long, Int>>, time: Long, withinMs: Long = 10 * MIN): Int? =
        samples.minByOrNull { abs(it.first - time) }?.takeIf { abs(it.first - time) <= withinMs }?.second

    /** Workouts that follow each other within half an hour (warm-up, main, stretch), in order. */
    fun blocks(workouts: List<FitifyWorkout>): List<List<FitifyWorkout>> {
        val out = mutableListOf<MutableList<FitifyWorkout>>()
        workouts.sortedBy { it.start }.forEach { w ->
            val last = out.lastOrNull()?.last()
            if (last != null && w.start - (last.start + last.minutes * MIN) < 30 * MIN) out.last() += w else out += mutableListOf(w)
        }
        return out
    }

    /**
     * When each exercise was done. Fitify gives only the start and length of a workout, so this is an
     * estimate: the sets fill the workout's time in proportion to their length (a set in reps counts 3 s a rep plus a
     * 20 s rest), done round by round
     * (every exercise once, then the whole round again), except in a Tabata, where all sets of one exercise
     * come together (owner, 23 Dec). Exercises with a single set, such as a warm-up or a stretch, stay where
     * they are in the list, before or after the rounds. When the watch recorded the same workout as a session
     * ([sessions], start and end from Health Connect), the sets fill that session's real time instead of Fitify's
     * rounded minutes, so the bands line up with the heart rate (owner, 22 Dec, point 3). Not when that one
     * session also covers another of the workouts.
     */
    fun exercises(workouts: List<FitifyWorkout>, sessions: List<LongRange> = emptyList()): List<Span> {
        var before = 0
        return workouts.sortedBy { it.start }.flatMap { w ->
            val backToBack = w.name.contains("tabata", ignoreCase = true)
            val turns = turns(w.exercises).let { t -> if (backToBack) t.sortedWith(compareBy({ it.index }, { it.round })) else t }
            val seconds = turns.map { (i, round) ->
                val set = w.exercises[i].takeIf { it.setsRead }?.sets?.getOrNull(round - 1)
                if (set == null) UNKNOWN_SEC else (if (set.seconds) set.amount else set.amount * REP_SEC + REP_REST_SEC).coerceAtLeast(1)
            }
            val total = seconds.sum().toDouble()
            // A watch session that also covers another workout (warm-up, main, stretch in one) is none of
            // theirs, even when a second, shorter session covers the other: else the warm-up would be stretched
            // over everything.
            val others = workouts.filter { it != w }.map { it.start + it.minutes * MIN / 2 }
            val window = sessionFor(w, sessions.filterNot { s -> others.any { it in s } })
            val start = window?.first ?: w.start
            val length = window?.let { it.last - it.first } ?: (w.minutes * MIN)
            var done = 0
            val first = before
            before += w.exercises.size
            turns.mapIndexed { n, (i, round, rounds) ->
                val e = w.exercises[i]
                val from = start + (length * (done / total)).toLong()
                done += seconds[n]
                val summary = if (rounds == 1) e.summary else e.takeIf { it.setsRead }?.sets?.getOrNull(round - 1)?.text ?: e.summary
                Span(e.name, summary, from, start + (length * (done / total)).toLong(), first + i + 1, round, rounds, backToBack)
            }
        }
    }

    /**
     * The watch session that is this Fitify workout: it overlaps at least half of the shorter of the two, and of
     * several, the one that overlaps most. Null when none does (then Fitify's own start and minutes are used).
     */
    internal fun sessionFor(w: FitifyWorkout, sessions: List<LongRange>): LongRange? {
        val a = w.start; val z = w.start + w.minutes * MIN
        return sessions.map { it to (minOf(z, it.last) - maxOf(a, it.first)) }
            .filter { (s, overlap) -> s.last > s.first && overlap * 2 >= minOf(z - a, s.last - s.first) && overlap > 0 }
            .maxByOrNull { it.second }?.first
    }

    /** One exercise done once: its place in the list, which round, and how many rounds its group has. */
    private data class Turn(val index: Int, val round: Int, val rounds: Int)

    private fun turns(exercises: List<FitifyExercise>): List<Turn> {
        val groups = mutableListOf<MutableList<Int>>()
        var repeated: Boolean? = null
        exercises.forEachIndexed { i, e ->
            // An exercise whose sets could not be read goes along with the one before it.
            fun read(x: FitifyExercise) = x.setsRead && x.sets.isNotEmpty()
            val kind = if (read(e)) e.sets.size > 1 else repeated ?: exercises.drop(i + 1).firstOrNull(::read)?.let { it.sets.size > 1 } ?: false
            if (kind != repeated) groups += mutableListOf<Int>()
            groups.last() += i
            repeated = kind
        }
        return groups.flatMap { group ->
            val rounds = group.maxOf { exercises[it].sets.size }.coerceAtLeast(1)
            (1..rounds).flatMap { round ->
                group.filter { round <= exercises[it].sets.size || !exercises[it].setsRead || exercises[it].sets.isEmpty() }
                    .map { Turn(it, round, rounds) }
            }
        }
    }
}
