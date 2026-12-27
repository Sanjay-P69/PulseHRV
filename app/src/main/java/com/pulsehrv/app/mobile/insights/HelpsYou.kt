package com.pulsehrv.app.mobile.insights

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Which habits came before better mornings: the average HRV on mornings after a day with it and after a day without it. Pure. */
object HelpsYou {
    const val MORNINGS = 30
    const val EACH = 7
    /** How far back mornings are taken from. */
    const val WINDOW_DAYS = 60

    /** [days]: a morning's day to whether the day (or night) before had it; days nobody knows about are left out. */
    data class Factor(val name: String, val days: Map<Long, Boolean>)
    data class Result(val name: String, val with: Int, val withDays: Int, val without: Int, val withoutDays: Int) { val diff get() = with - without }
    data class Waiting(val name: String, val with: Int, val without: Int)
    data class Report(val mornings: Int, val clear: List<Result>, val noDifference: List<String>, val waiting: List<Waiting>) {
        val ready get() = mornings >= MORNINGS
        /** There is something to show; until then no screen mentions it (owner, 26 Dec 2026). */
        val hasResult get() = ready && (clear.isNotEmpty() || noDifference.isNotEmpty())
    }

    /** [mornings]: day to HRV. Nothing is compared before [MORNINGS] mornings, as a few days mislead. */
    fun of(mornings: Map<Long, Float>, factors: List<Factor>): Report {
        val clear = mutableListOf<Result>(); val same = mutableListOf<String>(); val waiting = mutableListOf<Waiting>()
        factors.forEach { f ->
            val known = mornings.filterKeys { it in f.days }
            val (a, b) = known.entries.partition { f.days.getValue(it.key) }.let { (x, y) -> x.map { it.value } to y.map { it.value } }
            when {
                a.isEmpty() -> Unit // never noted: nothing to say, nothing to wait for
                mornings.size < MORNINGS || a.size < EACH || b.size < EACH -> waiting += Waiting(f.name, a.size, b.size)
                differs(a, b) -> clear += Result(f.name, a.average().roundToInt(), a.size, b.average().roundToInt(), b.size)
                else -> same += f.name
            }
        }
        return Report(mornings.size, clear.sortedByDescending { abs(it.diff) }, same, waiting)
    }

    /** Larger than the day-to-day scatter explains (two standard errors), and at least 2 ms. */
    private fun differs(a: List<Float>, b: List<Float>): Boolean {
        fun spread(v: List<Float>): Double { val m = v.average(); return v.sumOf { (it - m) * (it - m) } / (v.size - 1) / v.size }
        val gap = abs(a.average() - b.average())
        return gap > 2 * sqrt(spread(a) + spread(b)) && a.average().roundToInt() - b.average().roundToInt() != 0 && gap >= 2
    }
}
