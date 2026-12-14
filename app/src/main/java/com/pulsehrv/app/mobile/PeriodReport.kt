package com.pulsehrv.app.mobile

import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Period reporting (pure, unit-tested): per-metric averages with a plain verdict and the change
 * against the previous period of the same length, three summary scores, and the weekly digest.
 */
object PeriodReport {
    private const val DAY_MS = 24L * 60 * 60 * 1000

    enum class Metric(
        val label: String, val unit: String, val higherIsBetter: Boolean,
        val value: (MeasurementSession) -> Float, val base: (ReadingInsights.Baseline) -> Float,
        val meaning: String
    ) {
        SCORE("Energy score", "/100", true, { it.energyWelltory.toFloat() }, { 0f },
            "Your overall readiness from recovery, stress and heart rate."),
        RMSSD("Recovery · RMSSD", "ms", true, { it.rmssdStandard }, { it.rmssd },
            "Rest-and-recover activity. Higher than your normal means you are well recovered."),
        SDNN("Variability · SDNN", "ms", true, { it.sdnnStandard }, { it.sdnn },
            "Overall flexibility of your heart rhythm. A steady or rising trend is good."),
        HR("Heart rate", "bpm", false, { it.heartRateAvg.toFloat() }, { it.hr },
            "Lower resting heart rate usually means less strain and better fitness."),
        STRESS("Stress", "%", false, { it.stressBaevsky.toFloat() }, { it.stress },
            "How hard your body is working to stay in control. Lower is calmer."),
        BREATHING("Breathing", "/min", false, { it.breathingRateAvg }, { it.breathing },
            "Calm breathing at rest is about 10 to 16 per minute.")
    }

    enum class Verdict(val word: String, val tone: ReadingInsights.Tone) {
        GOOD("Good", ReadingInsights.Tone.GOOD),
        NORMAL("Normal", ReadingInsights.Tone.GOOD),
        WATCH("Watch", ReadingInsights.Tone.MID),
        LOW("Low", ReadingInsights.Tone.LOW)
    }

    data class Point(val ts: Long, val value: Float, val tone: ReadingInsights.Tone, val morning: Boolean, val tags: List<String> = emptyList())

    data class MetricStats(
        val metric: Metric,
        val points: List<Point>,
        val average: Float?,
        val previousAverage: Float?,
        val changePct: Int?,
        val verdict: Verdict?,
        val best: Point?,
        val worst: Point?,
        val morningAverage: Float?,
        /** Personal baseline band (14-day mean ± 1 SD of daily medians); null under 7 days of data. */
        val band: ChartMath.Band? = null
    ) {
        /** One plain sentence for the card footer. */
        val sentence: String get() {
            if (average == null) return "No clean readings in this period."
            val avg = fmt(average) + " " + metric.unit
            val ch = changePct ?: return "Average $avg. Not enough earlier data to compare yet."
            if (ch == 0) return "Average $avg, same as the previous period."
            val better = if (metric.higherIsBetter) ch > 0 else ch < 0
            return "Average $avg, ${if (ch > 0) "up" else "down"} ${abs(ch)}% on the previous period" +
                if (better) ", a good sign." else ", worth keeping an eye on."
        }
    }

    fun fmt(v: Float): String = if (abs(v) < 20f && v != v.roundToInt().toFloat()) "%.1f".format(v) else v.roundToInt().toString()

    private fun clean(all: List<MeasurementSession>) =
        all.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }

    /** Verdict of a value against the personal baseline (or the fixed scale for the score). */
    fun verdict(metric: Metric, value: Float, b: ReadingInsights.Baseline): Verdict {
        if (metric == Metric.SCORE) return when {
            value >= 70 -> Verdict.GOOD; value >= 50 -> Verdict.NORMAL; value >= 40 -> Verdict.WATCH; else -> Verdict.LOW
        }
        val base = metric.base(b)
        if (base <= 0f) return Verdict.NORMAL
        val (lo, hi) = ReadingInsights.normalBand(metric.label, base)
        val goodSide = if (metric.higherIsBetter) value > hi else value < lo
        val badSide = if (metric.higherIsBetter) value < lo else value > hi
        val farBad = if (metric.higherIsBetter) value < lo - (hi - lo) / 2 else value > hi + (hi - lo) / 2
        return when { goodSide -> Verdict.GOOD; farBad -> Verdict.LOW; badSide -> Verdict.WATCH; else -> Verdict.NORMAL }
    }

    fun stats(all: List<MeasurementSession>, metric: Metric, days: Int, b: ReadingInsights.Baseline, now: Long = System.currentTimeMillis()): MetricStats {
        val start = now - days * DAY_MS
        val c = clean(all).filter { metric.value(it) > 0f || (metric == Metric.STRESS && it.stressBaevsky >= 0) }
        val inPeriod = c.filter { it.timestamp in start..now }.sortedBy { it.timestamp }
        val prev = c.filter { it.timestamp in (start - days * DAY_MS) until start }
        val pts = inPeriod.map { Point(it.timestamp, metric.value(it), verdict(metric, metric.value(it), b).tone, it.isMorning, it.tagList) }
        val avg = pts.takeIf { it.isNotEmpty() }?.map { it.value }?.average()?.toFloat()
        val pAvg = prev.takeIf { it.size >= 2 }?.map(metric.value)?.average()?.toFloat()
        val change = if (avg != null && pAvg != null && pAvg > 0f) ((avg - pAvg) / pAvg * 100).roundToInt() else null
        val best = if (metric.higherIsBetter) pts.maxByOrNull { it.value } else pts.minByOrNull { it.value }
        val worst = if (metric.higherIsBetter) pts.minByOrNull { it.value } else pts.maxByOrNull { it.value }
        val m = pts.filter { it.morning }
        return MetricStats(metric, pts, avg, pAvg, change, avg?.let { verdict(metric, it, b) }, best, worst,
            m.takeIf { it.isNotEmpty() }?.map { it.value }?.average()?.toFloat(), baselineBand(c, metric, now))
    }

    /** Daily medians of [metric] over the last 14 calendar days (oldest first), then mean ± 1 SD. */
    fun baselineBand(clean: List<MeasurementSession>, metric: Metric, now: Long): ChartMath.Band? {
        val byDay = clean.filter { it.timestamp <= now }.groupBy { ReadingTrends.dayStart(it.timestamp) }
        val today = ReadingTrends.dayStart(now)
        val daily = (ChartMath.BASELINE_WINDOW_DAYS - 1 downTo 0).map { back ->
            val d = java.util.Calendar.getInstance().apply { timeInMillis = today; add(java.util.Calendar.DAY_OF_YEAR, -back) }.timeInMillis
            byDay[d]?.map(metric.value)?.sorted()?.let { it[it.size / 2] }
        }
        return ChartMath.baselineBand(daily)
    }

    data class Score(val name: String, val value: Int, val line: String)

    /** Recovery (RMSSD vs normal), Stress (inverse of stress load), Readiness (both plus last night's sleep). */
    fun summaryScores(all: List<MeasurementSession>, days: Int, b: ReadingInsights.Baseline, sleepHours: Float?, now: Long = System.currentTimeMillis()): List<Score>? {
        val p = clean(all).filter { it.timestamp in (now - days * DAY_MS)..now }
        if (p.isEmpty()) return null
        val rm = p.map { it.rmssdStandard }.average().toFloat()
        val ratio = if (b.rmssd > 0f) rm / b.rmssd else 1f
        val recovery = (70 + (ratio - 1f) * 100f).roundToInt().coerceIn(0, 100)
        val stressLoad = p.map { it.stressBaevsky }.average()
        val calm = (100 - stressLoad).roundToInt().coerceIn(0, 100)
        val sleepPart = sleepHours?.let { ((it / 8f) * 100f).coerceIn(0f, 100f) }
        val readiness = (if (sleepPart != null) recovery * 0.45f + calm * 0.35f + sleepPart * 0.2f else recovery * 0.55f + calm * 0.45f).roundToInt()
        fun word(v: Int) = when { v >= 75 -> "strong"; v >= 55 -> "fair"; else -> "low" }
        return listOf(
            Score("Recovery", recovery, "Recovery is ${word(recovery)}: RMSSD is ${ReadingInsights.pct(rm, b.rmssd).let { if (it >= 0) "+$it" else "$it" }}% against your normal."),
            Score("Calm", calm, "Average stress load was ${stressLoad.roundToInt()}%, so calm is ${word(calm)}."),
            Score("Readiness", readiness, "Readiness is ${word(readiness)}" +
                (sleepHours?.let { " with ${"%.1f".format(it)} h of sleep last night." } ?: ". Connect Health Connect to include sleep."))
        )
    }

    /** Weekly digest text for Monday's notification; null when last week had too few readings. */
    fun weeklyDigest(all: List<MeasurementSession>, b: ReadingInsights.Baseline, now: Long = System.currentTimeMillis()): String? {
        val st = stats(all, Metric.STRESS, 7, b, now)
        val rm = stats(all, Metric.RMSSD, 7, b, now)
        if (rm.points.size < 3) return null
        val byDay = clean(all).filter { it.timestamp in (now - 7 * DAY_MS)..now }
            .groupBy { Calendar.getInstance().apply { timeInMillis = it.timestamp }.get(Calendar.DAY_OF_WEEK) }
        val bestDay = byDay.maxByOrNull { (_, v) -> v.map { it.rmssdStandard }.average() }?.key
        val dayName = bestDay?.let { java.text.DateFormatSymbols().weekdays[it] }
        val parts = mutableListOf<String>()
        rm.changePct?.let { parts += "recovery ${if (it >= 0) "up" else "down"} ${abs(it)}%" }
        st.changePct?.let { parts += "stress ${if (it >= 0) "up" else "down"} ${abs(it)}%" }
        if (parts.isEmpty()) parts += "average RMSSD ${fmt(rm.average ?: 0f)} ms"
        return "This week: " + parts.joinToString(", ") + (dayName?.let { ". Best day $it." } ?: ".")
    }
}
