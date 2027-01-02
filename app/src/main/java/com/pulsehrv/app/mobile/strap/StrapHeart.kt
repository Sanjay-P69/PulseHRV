package com.pulsehrv.app.mobile.strap

import android.content.Context
import com.pulsehrv.app.mobile.fitify.FitifyStore
import com.pulsehrv.app.mobile.workout.Effort
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Heart rate from any strap recording that covers a workout, so it counts even when not started as an exercise. */
object StrapHeart {
    private const val MIN = 60_000L

    /** About one figure a second from the clean beats of the last five seconds; null under a minute of them. Pure. */
    fun series(s: StrapSession, from: Long, to: Long): StrapExercise? {
        val p = s.between(from, to)
        val v = p.beats.filter { it[1] in 300..1500 }
        // A beat far from its neighbours is a missed or double one.
        val clean = v.filterIndexed { i, b ->
            val near = v.subList(max(0, i - 3), min(v.size, i + 4)).map { it[1] }.sorted()
            abs(b[1] - near[near.size / 2]) <= near[near.size / 2] / 4
        }
        val bySecond = clean.groupBy { it[2] }
        val samples = ArrayList<List<Int>>()
        for (sec in 0..(((to - p.start) / 1000).toInt())) {
            var sum = 0; var n = 0
            for (k in sec - 4..sec) bySecond[k]?.forEach { sum += it[1]; n++ }
            if (n >= 3) samples.add(listOf(sec, (60_000.0 * n / sum).roundToInt()))
        }
        val kept = steady(samples)
        if (kept.size < 60) return null
        return StrapExercise(p.start, p.start + kept.last()[0] * 1000L, kept)
    }

    /** Drops figures far from the half minute around them: beats heard badly, not the heart. [samples] as [second, bpm] in order. Pure. */
    fun steady(samples: List<List<Int>>): List<List<Int>> {
        var a = 0; var b = 0
        return samples.filter { s ->
            while (samples[a][0] < s[0] - 30) a++
            while (b < samples.size && samples[b][0] <= s[0] + 30) b++
            val near = IntArray(b - a) { samples[a + it][1] }.also { it.sort() }
            val middle = near[near.size / 2]
            abs(s[1] - middle) * 10 <= middle * 3
        }
    }

    /** The strap's heart rate of a stretch, and its HRV at the asked moments. */
    class Day(val beats: List<Pair<Long, Int>>, val hrv: Map<Long, Int>)

    /** Several recordings as one line: for each second the first that has it. Pure. */
    fun joined(series: List<List<Pair<Long, Int>>>): List<Pair<Long, Int>> {
        val out = LinkedHashMap<Long, Pair<Long, Int>>()
        series.forEach { one -> one.forEach { out.putIfAbsent(it.first / 1000, it) } }
        return out.values.sortedBy { it.first }
    }

    /** Everything the strap recorded in the stretch, night recordings too. Reads the recordings: not for the main thread. */
    fun day(context: Context, from: Long, to: Long, moments: List<Long>): Day {
        val recordings = preferMemory(StrapBeats.all(context)).filter { it.start < to && it.end > from - 5 * MIN }.sortedByDescending { it.beats.size }
        val beats = joined(listOf(exercises(context).flatMap { it.times }.filter { it.first in from..to }) +
            recordings.mapNotNull { series(it, from, to)?.times })
        // HRV from the five minutes before the moment, when the strap heard enough of them.
        val hrv = moments.mapNotNull { t ->
            recordings.filter { it.start < t && it.end > t - 5 * MIN }.firstNotNullOfOrNull { r ->
                r.between(t - 5 * MIN, t).takeIf { it.beats.size >= 100 }?.figures()?.rmssd
            }?.let { t to it }
        }.toMap()
        return Day(beats, hrv)
    }

    /** [mine] plus, for each workout span it covers less than half of, the recording that heard most of it. Pure. */
    fun forWorkouts(mine: List<StrapExercise>, recordings: List<StrapSession>, spans: List<Pair<Long, Long>>): List<StrapExercise> {
        var out = mine
        spans.forEach { (from, to) ->
            val heard = mine.flatMap { it.times }.filter { it.first in from..to }.map { it.first / 1000 }.distinct().size
            if (heard * 2000L >= to - from) return@forEach
            val best = recordings.filter { it.start < to && it.end > from }.mapNotNull { series(it, from, to) }.maxByOrNull { it.samples.size } ?: return@forEach
            if (best.samples.size > heard) out = out.filterNot { it.start <= to && it.end >= from } + best
        }
        return out.sortedBy { it.start }
    }

    private var key: Any? = null
    private var cache: List<StrapExercise> = emptyList()

    /** The strap's exercise heart rate on this phone. Reads the recordings: not for the main thread. */
    @Synchronized
    fun exercises(context: Context): List<StrapExercise> {
        val mine = StrapExercises.read(context)
        val spans = Effort.merge(FitifyStore(context).data.value.workouts.map { it.start to it.start + it.minutes * MIN })
        val now = Triple(StrapBeats.changes.value, mine, spans)
        if (now != key) {
            cache = (if (spans.isEmpty()) mine else forWorkouts(mine, StrapBeats.all(context), spans)).map { it.copy(samples = steady(it.samples)) }
            key = now
        }
        return cache
    }
}
