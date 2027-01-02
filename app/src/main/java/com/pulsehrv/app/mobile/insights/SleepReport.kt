package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.HealthConnectRepository.Sleep
import com.pulsehrv.app.mobile.insights.NightShape.hasStages
import kotlin.math.roundToInt

private const val DAY_MS = 24 * 3_600_000L

/** Everything the sleep report, the morning page and Today's two lines show about one night and its week. */
data class SleepReport(
    val day: Long, val night: Sleep, val score: SleepScore.Score, val needMin: Long, val needMaxMin: Long,
    val heart: List<Pair<Long, Int>>, val lowest: Int?, val average: Int?, val highest: Int?, val usualLowest: Int?,
    /** Usual heart rate by minutes since falling asleep. */
    val usualCurve: List<Pair<Int, Int>>,
    /** Seven days ending on [day], oldest first; a day without sleep has a null night. */
    val week: List<Night>,
    val usualBedMin: Int?, val usualWakeMin: Int?,
    /** Average heart rate of the nights before this one, over 3, 7 and 30 days; null with under two nights. */
    val pastAverages: List<Int?> = emptyList()
) {
    data class Night(val day: Long, val sleep: Sleep?, val lowest: Int?, val score: SleepScore.Score?)

    val asleepMin get() = SleepTrend.asleepMinutes(night)

    companion object {
        /** How many nights of heart rate the report reads: the week and seven before it. */
        const val HEART_NIGHTS = 31

        fun nights(sleep: List<Sleep>, day: Long): List<Sleep> =
            (0 until HEART_NIGHTS).mapNotNull { SleepTrend.nightFor(sleep, day - it * DAY_MS) }

        /** [heartOf] gives the heart rate of a night by its start. Null when there is no sleep for [day]. */
        fun of(day: Long, sleep: List<Sleep>, heartOf: Map<Long, List<Pair<Long, Int>>>, age: Int): SleepReport? {
            val night = SleepTrend.nightFor(sleep, day) ?: return null
            val (need, needMax) = SleepScore.need(age)
            fun evening(t: Long, d: Long) = NightInsight.eveningMinutes(t, d)
            fun median(v: List<Int>) = v.sorted().takeIf { it.size >= 3 }?.let { it[it.size / 2] }
            fun before(d: Long, count: Int) = (1..count).mapNotNull { k -> (d - k * DAY_MS).let { p -> SleepTrend.nightFor(sleep, p)?.let { p to it } } }
            fun low(n: Sleep) = heartOf[n.start]?.minOfOrNull { it.second }
            fun usualBed(d: Long) = median(before(d, 13).map { (p, n) -> evening(n.start, p) })
            fun usualLow(d: Long) = median(before(d, 7).mapNotNull { low(it.second) })
            fun score(d: Long, n: Sleep) = SleepScore.of(SleepTrend.asleepMinutes(n), n.durationMin,
                usualBed(d)?.let { (evening(n.start, d) - it).toLong() }, low(n), usualLow(d), need, hasStages(n))
            val heart = heartOf[night.start].orEmpty()
            val week = (6 downTo 0).map { k ->
                val d = day - k * DAY_MS
                val n = SleepTrend.nightFor(sleep, d)
                Night(d, n, n?.let(::low), n?.let { score(d, it) })
            }
            return SleepReport(day, night, score(day, night), need, needMax, heart, low(night),
                heart.takeIf { it.isNotEmpty() }?.map { it.second }?.average()?.toInt(), heart.maxOfOrNull { it.second }, usualLow(day),
                NightShape.usualCurve(before(day, 7).mapNotNull { (_, n) -> heartOf[n.start]?.takeIf { it.isNotEmpty() }?.let { n.start to it } }),
                week, usualBed(day), median(before(day, 13).map { (p, n) -> evening(n.end, p) }),
                listOf(3, 7, 30).map { count ->
                    val nightly = before(day, count).mapNotNull { (_, n) -> heartOf[n.start]?.takeIf { it.isNotEmpty() }?.let { h -> h.map { it.second }.average() } }
                    nightly.takeIf { it.size >= 2 }?.average()?.roundToInt()
                })
        }
    }
}
