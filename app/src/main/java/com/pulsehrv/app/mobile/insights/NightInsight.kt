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
    data class SleepInfo(val start: Long, val end: Long, val stages: Map<String, Long>, val awakenings: Int = 0) {
        val minutes: Long get() = (end - start) / 60_000
        val asleepMinutes: Long get() = (minutes - (stages["Awake"] ?: 0L)).coerceAtLeast(0)
    }

    /** The chest strap's figures for one night; it leads over the watch. */
    data class Strap(val hrv: Int, val average: Int, val lowest: Int)

    /** Strap nights needed before "your normal night" is worked out from the strap itself. */
    const val STRAP_NORMAL_NIGHTS = 14

    enum class Trend { RISING, FLAT, FALLING, UNKNOWN }
    enum class Tone { GOOD, MID, LOW, NONE }

    data class NightBar(val day: Long, val rmssd: Float?, val sleepMin: Long?, val tone: Tone, /** Set when [rmssd] is the strap's. */ val watch: Float? = null, val strap: Boolean = false)

    /** One column of the 7-night dot grid. NONE = no data for that pillar. */
    data class NightDots(val day: Long, val length: Tone, val schedule: Tone, val recovery: Tone, val stability: Tone)

    /** Overnight heart rate against your normal night, from the auto readings. */
    data class HeartNight(val avgHr: Int, val normalHr: Int?, val diffBpm: Int?, val earlyDip: Boolean?)

    /** Tonight: how much sleep you need and when to go to bed, from your usual wake time. */
    data class Tonight(val needMin: Long, val debtMin: Long, val bedFromMin: Int, val bedToMin: Int, val wakeMin: Int)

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
        val last7: List<NightBar>,
        val dots: List<NightDots> = emptyList(),
        val heart: HeartNight? = null,
        val tonight: Tonight? = null,
        /** Set when [avgRmssd] and [lowestHr] are the strap's; the watch's are then shown beside them. */
        val strapLed: Boolean = false,
        val watchRmssd: Float? = null,
        val watchLowestHr: Int? = null,
        /** The watch's normal night, for graphs of watch readings. */
        val watchNormal: Float? = null
    )

    /** Default sleep target until the user sets one. */
    const val DEFAULT_TARGET_MIN = 450L

    /** Minutes after 18:00, so bedtimes either side of midnight compare correctly. */
    fun eveningMinutes(t: Long, day: Long): Int = (((t - (day - 6 * HOUR)) / 60_000L).toInt())

    fun lengthTone(asleep: Long, target: Long): Tone = when {
        asleep >= target - 30 -> Tone.GOOD; asleep >= target - 90 -> Tone.MID; else -> Tone.LOW
    }

    fun stabilityTone(sl: SleepInfo): Tone {
        val awake = sl.stages["Awake"] ?: 0L
        return when {
            sl.awakenings <= 2 && awake <= 20 -> Tone.GOOD
            sl.awakenings <= 4 && awake <= 45 -> Tone.MID
            else -> Tone.LOW
        }
    }

    /** Sleep debt over the last 7 nights: the minutes short of [target], nights without data skipped. */
    fun sleepDebt(asleep: List<Long>, target: Long): Long = asleep.sumOf { (target - it).coerceAtLeast(0) }

    /** Did HR reach its lowest point in the first half of the night (the healthy "hammock" shape)? */
    fun earlyDip(good: List<Point>): Boolean? {
        val withHr = good.filter { it.hr > 0 }.sortedBy { it.time }
        if (withHr.size < 3) return null
        val lowest = withHr.minBy { it.hr }
        val mid = withHr.first().time + (withHr.last().time - withHr.first().time) / 2
        return lowest.time <= mid
    }

    private fun median(v: List<Int>): Int? = v.sorted().takeIf { it.isNotEmpty() }?.let { it[it.size / 2] }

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
        normSi: Float,
        targetMin: Long = DEFAULT_TARGET_MIN,
        strapFor: (Long, Pair<Long, Long>) -> Strap? = { _, _ -> null }
    ): Summary {
        val sleep = sleepFor(day)
        val (start, end) = window(day, sleep)
        val points = all.filter { it.time in start until end }.sortedBy { it.time }
        val good = points.filter { !it.lowQuality && it.rmssd > 0f }
        val watchAvg = good.map { it.rmssd }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
        val strapNights = HashMap<Long, Strap?>()
        fun strapOn(d: Long): Strap? = if (d in strapNights) strapNights[d] else strapFor(d, window(d, sleepFor(d))).also { strapNights[d] = it }
        val strap = strapOn(day)
        val avg = strap?.hrv?.toFloat() ?: watchAvg

        // Normal night = median of the previous 7 nights' averages (needs at least 3).
        val prev = (1..7).mapNotNull { k ->
            val d = day - k * 24 * HOUR
            val (s, e) = window(d, sleepFor(d))
            nightAvg(all, s, e)
        }.sorted()
        val watchNormal = if (prev.size >= 3) prev[prev.size / 2] else null
        // The two devices read a little differently, so until there are enough strap nights "normal" is watch against watch.
        val before = if (strap == null) emptyList() else (1..30).mapNotNull { k -> strapOn(day - k * 24 * HOUR)?.hrv?.toFloat() }
        val byStrap = before.size >= STRAP_NORMAL_NIGHTS
        val strapNormal = if (byStrap) before.take(STRAP_NORMAL_NIGHTS).sorted()[STRAP_NORMAL_NIGHTS / 2] else null
        val normal = strapNormal ?: watchNormal
        fun against(value: Float?, usual: Float?): Int? = if (value != null && usual != null && usual > 0f) ((value - usual) / usual * 100f).roundToInt() else null
        /** Night [d]'s difference from normal, comparing like with like. */
        fun pctOn(d: Long, watch: Float?): Int? = if (byStrap) strapOn(d)?.let { against(it.hrv.toFloat(), strapNormal) } ?: against(watch, watchNormal) else against(watch, watchNormal)
        val pct = pctOn(day, watchAvg)

        val watchLowest = good.map { it.hr }.filter { it > 0 }.minOrNull()
        val lowestHr = strap?.lowest ?: watchLowest
        val avgStress = good.map { it.stress }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val tr = trend(good)
        val nightHr = good.map { it.hr.toFloat() }.filter { it > 0f }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
        val nightSi = good.map { it.si }.filter { it > 0f }.takeIf { it.isNotEmpty() }?.average()?.toFloat() ?: 0f
        val rest = if (watchAvg != null && nightHr != null && watchNormal != null)
            ReadingScores.restSharePct(watchAvg, nightHr, nightSi, watchNormal, normHr, normSi) else null

        val tone = toneFor(pct)
        val (title, text) = words(avg, pct, tr, sleep, good.size, strap != null)

        val last7 = (6 downTo 0).map { k ->
            val d = day - k * 24 * HOUR
            val sl = sleepFor(d)
            val (s, e) = window(d, sl)
            val a = nightAvg(all, s, e)
            val led = strapOn(d)?.hrv?.toFloat()
            val value = led ?: a
            val p = pctOn(d, a)
            NightBar(d, value, sl?.asleepMinutes, if (value == null) Tone.NONE else if (p == null) Tone.GOOD else toneFor(p), watch = a.takeIf { led != null }, strap = led != null)
        }

        // 7-night dot grid, sleep debt and tonight's window (14 nights of history for "usual" times).
        val history = (0..13).mapNotNull { k -> val d = day - k * 24 * HOUR; sleepFor(d)?.let { d to it } }
        val usualBed = median(history.map { (d, sl) -> eveningMinutes(sl.start, d) })
        val usualWake = median(history.map { (d, sl) -> eveningMinutes(sl.end, d) })
        val dots = (6 downTo 0).map { k ->
            val d = day - k * 24 * HOUR
            val sl = sleepFor(d)
            val (s0, e0) = window(d, sl)
            val a = nightAvg(all, s0, e0)
            val p = pctOn(d, a)
            NightDots(
                d,
                sl?.let { lengthTone(it.asleepMinutes, targetMin) } ?: Tone.NONE,
                if (sl != null && usualBed != null) kotlin.math.abs(eveningMinutes(sl.start, d) - usualBed).let { m ->
                    if (m <= 30) Tone.GOOD else if (m <= 60) Tone.MID else Tone.LOW } else Tone.NONE,
                if (a == null && strapOn(d) == null) Tone.NONE else toneFor(p),
                sl?.let { stabilityTone(it) } ?: Tone.NONE
            )
        }
        val debt = sleepDebt((0..6).mapNotNull { k -> sleepFor(day - k * 24 * HOUR)?.asleepMinutes }, targetMin)
        val need = targetMin + (debt / 4).coerceAtMost(60)
        val tonight = usualWake?.let { w ->
            val bed = (w - need).toInt()
            Tonight(need, debt, bed - 15, bed + 15, w)
        }

        // Overnight heart rate vs the previous nights' average.
        val avgHr = good.map { it.hr }.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val prevHr = median((1..7).mapNotNull { k ->
            val d = day - k * 24 * HOUR
            val (s0, e0) = window(d, sleepFor(d))
            all.filter { !it.lowQuality && it.hr > 0 && it.time in s0 until e0 }.map { it.hr }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        }.let { if (it.size >= 3) it else emptyList() })
        val heart = avgHr?.let { HeartNight(it, prevHr, prevHr?.let { p -> it - p }, earlyDip(good)) }

        return Summary(day, start, end, points, good.size, avg, normal, pct, lowestHr, avgStress, tr, rest, sleep, tone, title, text, last7,
            dots, heart, tonight, strapLed = strap != null, watchRmssd = watchAvg, watchLowestHr = watchLowest, watchNormal = watchNormal)
    }

    fun hm(min: Long): String = "${min / 60}h ${min % 60}m"

    /** Verdict line and two plain sentences about the night only; advice for the day comes from the day's main reading. */
    fun words(avg: Float?, pct: Int?, trend: Trend, sleep: SleepInfo?, goodCount: Int, strapLed: Boolean = false): Pair<String, String> {
        val slept = sleep?.let { "You slept ${hm(it.asleepMinutes)}. " } ?: ""
        if (avg == null) {
            return "No night readings" to slept +
                "Turn on automatic readings (night mode or hourly) in Settings to see how you recover overnight."
        }
        val trendText = when (trend) {
            Trend.RISING -> "Your HRV rose through the night, a sign your body switched into repair mode."
            Trend.FALLING -> "Your HRV fell through the night; a late meal, alcohol or worry can do this."
            Trend.FLAT -> "Your HRV stayed steady through the night."
            Trend.UNKNOWN -> if (goodCount < 3 && !strapLed) "Only $goodCount clean night reading${if (goodCount == 1) "" else "s"}, so the trend is not clear." else ""
        }
        val short = sleep != null && sleep.asleepMinutes < 6 * 60
        val title = when {
            pct == null -> "Night recorded"
            pct >= 5 && !short -> "Recovered well last night"
            pct >= -5 -> if (short) "Normal recovery, short sleep" else "Normal recovery last night"
            pct >= -20 -> "Recovery a little low"
            else -> "Poor recovery last night"
        }
        val vs = pct?.let { when { it > 0 -> " Your night HRV was $it% above your normal night."; it < 0 -> " Your night HRV was ${-it}% below your normal night."; else -> " Your night HRV was the same as your normal night." } } ?: if (strapLed) "" else " Your normal night is set after 3 nights of readings."
        return title to (slept + trendText + vs).trim()
    }
}
