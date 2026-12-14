package com.pulsehrv.app.mobile

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Small pure helpers behind the interactive charts (Trends and the beat-to-beat chart):
 * the personal baseline band, round axis numbers, which point a finger is nearest to, and beat timing.
 * No Android imports, so all of it is unit-tested.
 */
object ChartMath {
    const val BASELINE_WINDOW_DAYS = 14
    const val BASELINE_MIN_DAYS = 7

    /** Personal baseline: mean ± 1 standard deviation of the daily values. */
    data class Band(val mean: Float, val sd: Float, val days: Int) {
        val low get() = mean - sd
        val high get() = mean + sd
    }

    /**
     * Rolling baseline from the last [BASELINE_WINDOW_DAYS] daily values (oldest first, null = no reading
     * that day). Null until [BASELINE_MIN_DAYS] days have a value, so a couple of readings don't draw a band.
     * Uses the sample standard deviation (n − 1), as the HRV literature does for short series.
     */
    fun baselineBand(daily: List<Float?>): Band? {
        val v = daily.takeLast(BASELINE_WINDOW_DAYS).filterNotNull()
        if (v.size < BASELINE_MIN_DAYS) return null
        val mean = v.average()
        val sd = sqrt(v.sumOf { (it - mean) * (it - mean) } / (v.size - 1))
        return Band(mean.toFloat(), sd.toFloat(), v.size)
    }

    /**
     * Round gridline values ("20, 30, 40") that cover [lo]..[hi] with about [count] steps.
     * Steps are 1, 2, 5 or 10 times a power of ten, like the scale on an engineering drawing.
     */
    fun niceTicks(lo: Float, hi: Float, count: Int): List<Float> {
        val span = (hi - lo).let { if (it <= 0f) maxOf(abs(hi) * 0.1f, 1f) else it }
        val raw = span / count.coerceAtLeast(1)
        val mag = 10.0.pow(floor(log10(raw.toDouble())))
        val step = (listOf(1.0, 2.0, 5.0, 10.0).first { it * mag >= raw - 1e-9 } * mag)
        val start = floor(lo / step) * step
        val end = ceil((if (hi > lo) hi else lo + span) / step) * step
        val ticks = mutableListOf<Float>()
        var t = start
        while (t <= end + step * 1e-6) { ticks += t.toFloat(); t += step }
        return ticks
    }

    /**
     * Index of the point nearest to [x] among [n] points spread evenly from [left] to [right],
     * skipping points where [present] is false (days without a reading). Null if none is present.
     */
    fun nearestIndex(x: Float, left: Float, right: Float, n: Int, present: (Int) -> Boolean): Int? {
        if (n <= 0) return null
        if (n == 1) return if (present(0)) 0 else null
        val step = (right - left) / (n - 1)
        return (0 until n).filter(present).minByOrNull { abs(left + it * step - x) }
    }

    /** Index of the value in sorted [xs] nearest to [x] (for points placed by time, not evenly). */
    fun nearestByValue(x: Float, xs: List<Float>): Int? {
        if (xs.isEmpty()) return null
        var i = xs.binarySearch(x)
        if (i >= 0) return i
        i = -i - 1
        return when {
            i == 0 -> 0
            i >= xs.size -> xs.size - 1
            x - xs[i - 1] <= xs[i] - x -> i - 1
            else -> i
        }
    }

    /**
     * Plain words for a value against the personal baseline, never colour alone:
     * "+3 ms vs baseline · within your normal", "−6 bpm vs baseline · below your normal (better)".
     * Without a band it compares to [reference] and still says better or worse.
     */
    fun describeDelta(value: Float, band: Band?, reference: Float, higherIsBetter: Boolean, unit: String): String {
        val diff = (value - (band?.mean ?: reference)).roundToIntSafe()
        val unitWord = when (unit) { "%" -> " points"; "/100" -> " points"; else -> " $unit" }
        val head = if (diff == 0) "Same as baseline" else "${if (diff > 0) "+" else "−"}${abs(diff)}$unitWord vs baseline"
        fun judge(up: Boolean) = if (up == higherIsBetter) "better" else "worse"
        return when {
            band == null -> if (diff == 0) head else "$head (${judge(diff > 0)})"
            value > band.high -> "$head · above your normal (${judge(true)})"
            value < band.low -> "$head · below your normal (${judge(false)})"
            else -> "$head · within your normal"
        }
    }

    private fun Float.roundToIntSafe() = kotlin.math.round(this).toInt()

    /** Seconds from the first beat to each beat, from beat-to-beat intervals in ms. */
    fun elapsedSeconds(intervalsMs: List<Int>): List<Float> {
        var sum = 0L
        return intervalsMs.mapIndexed { i, ms -> if (i > 0) sum += ms; sum / 1000f }
    }

    /** Elapsed-time axis marks in whole seconds: 0, 60, 120… with at most four marks. */
    fun timeTicks(totalSec: Float): List<Int> {
        val step = listOf(15, 30, 60, 120, 300, 600).firstOrNull { (totalSec / it).toInt() <= 3 } ?: 600
        return (0..(totalSec / step).toInt()).map { it * step }
    }

    /** "2:03" for 123 seconds. */
    fun clock(sec: Float): String {
        val s = sec.toInt()
        return "%d:%02d".format(s / 60, s % 60)
    }
}
