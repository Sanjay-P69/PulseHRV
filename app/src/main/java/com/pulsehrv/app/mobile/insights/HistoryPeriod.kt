package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.PersonalNormal
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.ReadingTrends
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** The measures History charts, in the order of its "All charts" list (HRV is always open at the top). */
enum class HistoryMetric(val label: String, val unit: String, val what: String, val value: (MeasurementSession) -> Float, val usual: (ReadingInsights.Baseline) -> Float) {
    HRV("RMSSD", "ms", "The main HRV number. Higher than your normal means you are well recovered.", { it.rmssdStandard }, { it.rmssd }),
    ENERGY("Energy", "", "Readiness from recovery, stress and heart rate.", { it.energyWelltory.toFloat() }, { 0f }),
    SDNN("SDNN", "ms", "Overall flexibility of your heart rhythm.", { it.sdnnStandard }, { it.sdnn }),
    HEART("Heart rate", "bpm", "Lower at rest usually means less strain.", { it.heartRateAvg.toFloat() }, { it.hr }),
    STRESS("Stress", "%", "How hard your body is working. Lower is calmer.", { it.stressBaevsky.toFloat() }, { it.stress }),
    BREATHING("Breathing", "per min", "Breaths per minute at rest.", { it.breathingRateAvg }, { it.breathing });

    fun show(v: Float): String = if (unit == "%") "${v.roundToInt()}%" else listOf("${v.roundToInt()}", unit).filter { it.isNotEmpty() }.joinToString("\u00A0")
}

/** One dot of a Week chart (a day) or a Month chart (a week). [from] and [to] are midnights, [to] not included. */
data class PeriodPoint(val from: Long, val to: Long, val value: Float?)

data class PeriodStats(
    val metric: HistoryMetric, val points: List<PeriodPoint>, val average: Float?, val previous: Float?, val band: PersonalNormal.Range?,
    /** True when the dots are morning readings; false when there were none and every reading was used. */
    val mornings: Boolean
) {
    /** "Up 4% from the period before", "Down 1 from the period before", "No change". */
    val change: String get() {
        val a = average ?: return "No readings"
        val p = previous ?: return "Nothing earlier to compare with"
        val d = if (metric == HistoryMetric.ENERGY) (a - p).roundToInt() else if (p > 0f) ((a - p) / p * 100).roundToInt() else 0
        if (d == 0) return "No change"
        return "${if (d > 0) "Up" else "Down"} ${abs(d)}${if (metric == HistoryMetric.ENERGY) "" else "%"} from the period before"
    }
}

/** Week and Month of History: one value a day, or a week. Pure, unit-tested. */
object HistoryPeriod {
    const val WEEKS = 4

    private fun addDays(day: Long, n: Int) = Calendar.getInstance().apply { timeInMillis = day; add(Calendar.DAY_OF_YEAR, n) }.timeInMillis
    private fun clean(s: MeasurementSession) = !s.isLowQuality && !s.isExercise && !s.isCamera && s.rmssdStandard > 0f
    private fun mid(v: List<Float>): Float? = v.filter { it > 0f }.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }
    private fun mean(v: List<Float>): Float? = if (v.isEmpty()) null else v.average().toFloat()

    fun stats(all: List<MeasurementSession>, metric: HistoryMetric, month: Boolean, morningsOnly: Boolean, b: ReadingInsights.Baseline, now: Long): PeriodStats {
        val days = if (month) WEEKS * 7 else 7
        val today = ReadingTrends.dayStart(now)
        val end = addDays(today, 1); val start = addDays(end, -days); val before = addDays(start, -days)
        val good = all.filter(::clean)
        val mornings = morningsOnly && good.any { it.isMorning && it.timestamp in start until end }
        val used = if (mornings) good.filter { it.isMorning } else good
        val byDay = used.groupBy { ReadingTrends.dayStart(it.timestamp) }
        // A day's value: its last morning reading, or the middle of all its readings.
        fun day(d: Long): Float? = byDay[d]?.let { list -> if (mornings) metric.value(list.maxBy { it.timestamp }).takeIf { it > 0f } else mid(list.map(metric.value)) }
        fun days(from: Long, n: Int) = (0 until n).map { addDays(from, it) }
        val points = if (month) (0 until WEEKS).map { w -> val f = addDays(start, w * 7); PeriodPoint(f, addDays(f, 7), mean(days(f, 7).mapNotNull(::day))) }
            else days(start, 7).map { PeriodPoint(it, addDays(it, 1), day(it)) }
        return PeriodStats(metric, points, mean(days(start, days).mapNotNull(::day)), mean(days(before, days).mapNotNull(::day)), band(good, metric, mornings, b, now), mornings)
    }

    /**
     * The watch at the same moments as each dot of [s]: the partners of the very readings that made it,
     * so the two are never different times of day. [companions] is keyed by the counted reading's id.
     */
    fun beside(all: List<MeasurementSession>, companions: Map<String, MeasurementSession>, s: PeriodStats): List<Float?> {
        val used = all.filter(::clean).filter { !s.mornings || it.isMorning }
        val byDay = used.groupBy { ReadingTrends.dayStart(it.timestamp) }
        fun value(r: MeasurementSession) = companions[r.id]?.takeIf(::clean)?.let(s.metric.value)?.takeIf { it > 0f }
        fun day(d: Long): Float? = byDay[d]?.let { list -> if (s.mornings) value(list.maxBy { it.timestamp }) else mid(list.mapNotNull(::value)) }
        return s.points.map { p -> mean(generateSequence(p.from) { addDays(it, 1) }.takeWhile { it < p.to }.mapNotNull(::day).toList()) }
    }

    /** Mornings are shaded with the morning normal, anything else with the daytime one. */
    private fun band(good: List<MeasurementSession>, metric: HistoryMetric, mornings: Boolean, b: ReadingInsights.Baseline, now: Long): PersonalNormal.Range? {
        if (metric == HistoryMetric.HRV) return PersonalNormal.reference(if (mornings) PersonalNormal.Kind.MORNING else PersonalNormal.Kind.DAYTIME, b.normal).range
        if (mornings) PersonalNormal.range(PersonalNormal.clean(good, now).filter { it.isMorning }.map(metric.value).filter { it > 0f })?.let { return it }
        val (lo, hi) = ReadingInsights.normalBand(metric.label, metric.usual(b), b)
        return if (hi > 0f) PersonalNormal.Range(lo, hi, 0) else null
    }

    private val number = listOf("no", "one", "two", "three", "four")

    private fun all(n: Int) = if (n == 2) "Both" else "All $n"

    /** One plain sentence over the HRV chart. */
    fun headline(s: PeriodStats, month: Boolean): String {
        val v = s.points.mapNotNull { it.value }
        if (v.isEmpty()) return "No clear readings yet"
        if (month && v.size >= 3) {
            val steps = v.zipWithNext { a, b -> if (b > a * 1.01f) 1 else if (b < a * 0.99f) -1 else 0 }
            val run = steps.takeLastWhile { it == steps.last() && it != 0 }.size
            if (run >= 2) return "${if (steps.last() > 0) "Rising" else "Falling"} for ${number[run]} weeks in a row"
        }
        val what = if (month) "weeks" else if (s.mornings) "mornings" else "days"
        val ok = s.band?.let { r -> v.count { it >= r.low } } ?: return "${v.size} $what with a reading"
        return when {
            v.size == 1 -> if (ok == 1) "One ${what.dropLast(1)}, in or above your normal" else "One ${what.dropLast(1)}, below your normal"
            ok == v.size -> "${all(v.size)} $what in or above your normal"
            ok == 0 -> "${all(v.size)} $what below your normal"
            else -> "$ok of ${v.size} $what in or above your normal"
        }
    }

    /** The word for an average, by the same limits as a reading (without its stress check). */
    fun wordFor(value: Float, range: PersonalNormal.Range): ReadingInsights.State = when {
        value <= range.low * 0.75f -> ReadingInsights.State.STRAINED
        value < range.low -> ReadingInsights.State.BUSY
        value > range.high -> ReadingInsights.State.RECOVERED
        else -> ReadingInsights.State.BALANCED
    }

    /** "8–14 Dec", "29 Nov–5 Dec". */
    fun weekLabel(p: PeriodPoint): String {
        val last = addDays(p.to, -1); val f = SimpleDateFormat("d MMM", Locale.getDefault())
        val sameMonth = SimpleDateFormat("M", Locale.ROOT).let { it.format(Date(p.from)) == it.format(Date(last)) }
        return (if (sameMonth) SimpleDateFormat("d", Locale.getDefault()) else f).format(Date(p.from)) + "–" + f.format(Date(last))
    }

    /**
     * The day morning readings became 3 minutes long (they were 2). SDNN grows a little with length, so its
     * chart marks the day. Null when all mornings are the same length, or the change is outside [from]..[to].
     */
    fun longerSince(all: List<MeasurementSession>, from: Long, to: Long): Long? {
        val m = all.filter { it.isMorning && !it.isLowQuality }.sortedBy { it.timestamp }
        val lastShort = m.lastOrNull { it.durationSeconds < 150 } ?: return null
        return m.firstOrNull { it.timestamp > lastShort.timestamp }?.timestamp?.let(ReadingTrends::dayStart)?.takeIf { it in from until to }
    }
}
