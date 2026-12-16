package com.pulsehrv.app.mobile.insights

import kotlin.math.roundToInt

/**
 * Night Insight: how well the body recovered overnight, from PulseHRV's own automatic night readings
 * plus the sleep that Samsung Health shares through Health Connect. Uses only data that is already
 * collected, so it costs no extra battery. Pure Kotlin, unit-tested.
 */
object NightInsight {

    private const val HOUR = 3_600_000L

    /** One night reading, reduced to what the night view needs. */
    data class Point(val time: Long, val rmssd: Float, val hr: Int, val si: Float, val stress: Int, val lowQuality: Boolean)

    /** Samsung sleep for the night, if Health Connect has it. Stage minutes by name (Deep, Light, REM, Awake…). */
    data class SleepInfo(val start: Long, val end: Long, val stages: Map<String, Long>) {
        val minutes: Long get() = (end - start) / 60_000
        val asleepMinutes: Long get() = (minutes - (stages["Awake"] ?: 0L)).coerceAtLeast(0)
    }

    enum class Trend { RISING, FLAT, FALLING, UNKNOWN }
    enum class Tone { GOOD, MID, LOW, NONE }

    data class NightBar(val day: Long, val rmssd: Float?, val sleepMin: Long?, val tone: Tone)

    data class Summary(
        val day: Long,
        val windowStart: Long,
        val windowEnd: Long,
        val points: List<Point>,
        val goodCount: Int,
        val avgRmssd: Float?,
        val normalNightRmssd: Float?,
        val pctVsNormal: Int?,
        val lowestHr: Int?,
        val avgStress: Int?,
        val trend: Trend,
        val restPct: Int?,
        val sleep: SleepInfo?,
        val tone: Tone,
        val title: String,
        val text: String,
        val last7: List<NightBar>
    )

    /** The window for the night that ends on the morning of [day] (a midnight): Samsung sleep if known, else 22:00–06:00. */
    fun window(day: Long, sleep: SleepInfo?): Pair<Long, Long> =
        if (sleep != null && sleep.end > sleep.start) sleep.start to sleep.end else (day - 2 * HOUR) to (day + 6 * HOUR)

    /** Average RMSSD of the good readings of one night; null if none. */
    fun nightAvg(points: List<Point>, start: Long, end: Long): Float? =
        points.filter { !it.lowQuality && it.rmssd > 0f && it.time in start until end }
            .map { it.rmssd }.takeIf { it.isNotEmpty() }?.average()?.toFloat()

    /** RISING / FALLING when the second half of the night differs from the first by more than 10 %. */
    fun trend(good: List<Point>): Trend {
        if (good.size < 3) return Trend.UNKNOWN
        val sorted = good.sortedBy { it.time }
        val half = sorted.size / 2
        val first = sorted.take(half).map { it.rmssd }.average()
        val second = sorted.drop(sorted.size - half).map { it.rmssd }.average()
        if (first <= 0.0) return Trend.UNKNOWN
        val d = (second - first) / first
        return when { d > 0.10 -> Trend.RISING; d < -0.10 -> Trend.FALLING; else -> Trend.FLAT }
    }

    fun toneFor(pct: Int?): Tone = when {
        pct == null -> Tone.NONE
        pct >= -5 -> Tone.GOOD
        pct >= -20 -> Tone.MID
        else -> Tone.LOW
    }

    /**
     * Builds the night that ends on [day]. [all] = every reading; [sleepFor] gives Samsung sleep for a
     * given day (or null). [normHr]/[normSi] are your daytime normal, used only for the rest/alert split.
     */
    fun summarize(
        day: Long,
        all: List<Point>,
        sleepFor: (Long) -> SleepInfo?,
        normHr: Float,
        normSi: Float
    ): Summary {
        val sleep = sleepFor(day)
        val (start, end) = window(day, sleep)
        val points = all.filter { it.time in start until end }.sortedBy { it.time }
        val good = points.filter { !it.lowQuality && it.rmssd > 0f }
        val avg = good.map { it.rmssd }.takeIf { it.isNotEmpty() }?.average()?.toFloat()

        // Normal night = median of the previous 7 nights' averages (needs at least 3).
        val prev = (1..7).mapNotNull { k ->
            val d = day - k * 24 * HOUR
            val (s, e) = window(d, sleepFor(d))
            nightAvg(all, s, e)
        }.sorted()
        val normal = if (prev.size >= 3) prev[prev.size / 2] else null
        val pct = if (avg != null && normal != null && normal > 0f) ((avg - normal) / normal * 100f).roundToInt() else null

        val lowestHr = good.map { it.hr }.filter { it > 0 }.minOrNull()
        val avgStress = good.map { it.stress }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val tr = trend(good)
        val nightHr = good.map { it.hr.toFloat() }.filter { it > 0f }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
        val nightSi = good.map { it.si }.filter { it > 0f }.takeIf { it.isNotEmpty() }?.average()?.toFloat() ?: 0f
        val rest = if (avg != null && nightHr != null && normal != null)
            ReadingScores.restSharePct(avg, nightHr, nightSi, normal, normHr, normSi) else null

        val tone = toneFor(pct)
        val (title, text) = words(avg, pct, tr, sleep, good.size)

        val last7 = (6 downTo 0).map { k ->
            val d = day - k * 24 * HOUR
            val sl = sleepFor(d)
            val (s, e) = window(d, sl)
            val a = nightAvg(all, s, e)
            val p = if (a != null && normal != null && normal > 0f) ((a - normal) / normal * 100f).roundToInt() else null
            NightBar(d, a, sl?.asleepMinutes, if (a == null) Tone.NONE else if (p == null) Tone.GOOD else toneFor(p))
        }

        return Summary(day, start, end, points, good.size, avg, normal, pct, lowestHr, avgStress, tr, rest, sleep, tone, title, text, last7)
    }

    fun hm(min: Long): String = "${min / 60}h ${min % 60}m"

    /** Verdict line and two plain sentences. */
    fun words(avg: Float?, pct: Int?, trend: Trend, sleep: SleepInfo?, goodCount: Int): Pair<String, String> {
        val slept = sleep?.let { "You slept ${hm(it.asleepMinutes)}. " } ?: ""
        if (avg == null) {
            return "No night readings" to slept +
                "Turn on automatic readings (night mode or hourly) in Settings to see how you recover overnight."
        }
        val trendText = when (trend) {
            Trend.RISING -> "Your HRV rose through the night, a sign your body switched into repair mode."
            Trend.FALLING -> "Your HRV fell through the night; a late meal, alcohol or worry can do this."
            Trend.FLAT -> "Your HRV stayed steady through the night."
            Trend.UNKNOWN -> if (goodCount < 3) "Only $goodCount clean night reading${if (goodCount == 1) "" else "s"}, so the trend is not clear." else ""
        }
        val short = sleep != null && sleep.asleepMinutes < 6 * 60
        val title = when {
            pct == null -> "Night recorded"
            pct >= 5 && !short -> "Recovered well last night"
            pct >= -5 -> if (short) "Normal recovery, short sleep" else "Normal recovery last night"
            pct >= -20 -> "Recovery a little low"
            else -> "Poor recovery last night"
        }
        val vs = pct?.let { " Night HRV ${if (it >= 0) "+$it" else "$it"}% vs your normal night." } ?: " Your normal night is set after 3 nights of readings."
        val advice = when {
            pct == null -> ""
            pct >= -5 -> " A good day for normal effort."
            pct >= -20 -> " Keep today moderate."
            else -> " Plan a lighter day and an early night."
        }
        return title to (slept + trendText + vs + advice).trim()
    }
}
