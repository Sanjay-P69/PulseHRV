package com.pulsehrv.app.mobile.pranayama

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How well the heart followed the breathing guide. Heart rate rises and falls with each breath; a wave with the
 * guide's own timing is fitted (least squares, with a straight drift) to the watch's heart rate.
 * Pure, so it is unit-tested. It measures the heart's answer, not the breathing itself.
 */
object PaceFit {
    /** [swing]: beats a minute from low to high on each breath. [followPct]: share of the heart's movement in time with the guide. */
    data class Fit(val swing: Double, val followPct: Int)
    data class Pace(val bpm: Double, val fit: Fit)

    private const val MIN_POINTS = 15
    /** Seconds at the start of a pace left out, while the heart settles into it. */
    private const val SETTLE_SEC = 30.0

    fun word(followPct: Int) = if (followPct >= 50) "Strong" else if (followPct >= 25) "Some" else "Little"

    /** A heart value every 2 s cannot trace a quick breath, so faster practices get no score. */
    fun canScore(phases: List<BreathPhase>): Boolean {
        val breaths = phases.filter { it.type != BreathPhaseType.REST }.groupBy { it.cycle }.values.map { c -> c.sumOf { it.durationSec } }
        return breaths.isNotEmpty() && breaths.average() >= 8.0
    }

    /** [hrLine] is seconds, bpm, …; only points between [fromSec] and [toSec] are used. Null with too little to go on. */
    fun fit(hrLine: List<List<Int>>, phases: List<BreathPhase>, fromSec: Double = 0.0, toSec: Double = Double.MAX_VALUE): Fit? {
        val breaths = phases.filter { it.type != BreathPhaseType.REST }.groupBy { it.cycle }.values
            .map { c -> c.minOf { it.startSec } to c.maxOf { it.endSec } }
        val points = hrLine.mapNotNull { p ->
            val t = p[0] + 0.5
            if (t < fromSec || t > toSec) return@mapNotNull null
            val (a, b) = breaths.firstOrNull { t >= it.first && t < it.second } ?: return@mapNotNull null
            val angle = 2 * PI * (t - a) / (b - a)
            doubleArrayOf(1.0, t / 100, sin(angle), cos(angle), p[1].toDouble())
        }
        if (points.size < MIN_POINTS) return null
        val full = solve(points, 4) ?: return null
        val drift = solve(points, 2) ?: return null
        fun miss(w: DoubleArray) = points.sumOf { p -> val e = p[4] - w.indices.sumOf { w[it] * p[it] }; e * e }
        val without = miss(drift)
        if (without <= 1e-9) return Fit(0.0, 0)
        return Fit(2 * sqrt(full[2] * full[2] + full[3] * full[3]), ((1 - miss(full) / without) * 100).roundToInt().coerceIn(0, 100))
    }

    /** Least squares on the first [n] columns against the last one. */
    private fun solve(points: List<DoubleArray>, n: Int): DoubleArray? {
        val m = Array(n) { i -> DoubleArray(n + 1) { j -> points.sumOf { it[i] * it[if (j == n) 4 else j] } } }
        for (col in 0 until n) {
            val pivot = (col until n).maxByOrNull { kotlin.math.abs(m[it][col]) }!!
            if (kotlin.math.abs(m[pivot][col]) < 1e-9) return null
            m[col] = m[pivot].also { m[pivot] = m[col] }
            for (row in 0 until n) if (row != col) {
                val f = m[row][col] / m[col][col]
                for (j in col..n) m[row][j] -= f * m[col][j]
            }
        }
        return DoubleArray(n) { m[it][n] / m[it][it] }
    }

    /** The best-pace test: one fit for each pace's two minutes. */
    fun paces(hrLine: List<List<Int>>, phases: List<BreathPhase>): List<Pace> =
        phases.filter { it.type != BreathPhaseType.REST }.groupBy { it.stageName }.values.mapNotNull { stage ->
            val start = stage.minOf { it.startSec }
            val breath = stage.filter { it.cycle == stage.first().cycle }.sumOf { it.durationSec }
            fit(hrLine, stage, start + SETTLE_SEC, stage.maxOf { it.endSec })?.let { Pace((600 / breath).roundToInt() / 10.0, it) }
        }

    /** The pace with the widest heart swing among those followed; null unless three or more could be measured. */
    fun best(paces: List<Pace>): Pace? =
        if (paces.size < 3) null else paces.filter { it.fit.followPct >= 25 }.maxByOrNull { it.fit.swing }

    /** True when the runner-up is within a tenth of the best, so another test may pick it. */
    fun isClose(paces: List<Pace>, best: Pace) = paces.any { it !== best && it.fit.followPct >= 25 && it.fit.swing * 1.1 >= best.fit.swing }
}
