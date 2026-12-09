package com.pulsehrv.app.mobile

import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * On-device learning from the user's own readings (pure, unit-tested; no network, no paid AI).
 * Once enough days exist it finds the user's own normal range, what moves their HRV (tags,
 * sleep, exercise, time of day), unusual recent days, and a next-day outlook.
 */
object PersonalLearning {
    const val MIN_DAYS = 14
    private const val DAY_MS = 24L * 60 * 60 * 1000

    data class Insight(val title: String, val text: String, val tone: ReadingInsights.Tone)

    data class Result(
        val daysCollected: Int,
        val ready: Boolean,
        val normalRange: Pair<Float, Float>?,
        val insights: List<Insight>,
        val outlook: Insight?
    ) {
        val daysNeeded: Int get() = (MIN_DAYS - daysCollected).coerceAtLeast(0)
    }

    private fun dayStart(ts: Long) = Calendar.getInstance().apply {
        timeInMillis = ts
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun median(v: List<Float>) = v.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }
    private fun mean(v: List<Float>) = if (v.isEmpty()) 0f else v.average().toFloat()
    private fun sd(v: List<Float>): Float {
        if (v.size < 2) return 0f
        val m = mean(v); return sqrt(v.sumOf { ((it - m) * (it - m)).toDouble() } / (v.size - 1)).toFloat()
    }

    fun pearson(x: List<Float>, y: List<Float>): Float? {
        if (x.size != y.size || x.size < 3) return null
        val mx = mean(x); val my = mean(y)
        var sxy = 0.0; var sxx = 0.0; var syy = 0.0
        for (i in x.indices) { val dx = x[i] - mx; val dy = y[i] - my; sxy += dx * dy; sxx += dx * dx; syy += dy * dy }
        if (sxx == 0.0 || syy == 0.0) return null
        return (sxy / sqrt(sxx * syy)).toFloat()
    }

    private fun signedPct(a: Float, b: Float) = if (b <= 0f) 0 else ((a - b) / b * 100f).roundToInt()

    fun learn(
        all: List<MeasurementSession>,
        sleep: List<HealthConnectRepository.Sleep> = emptyList(),
        workouts: List<HealthConnectRepository.Workout> = emptyList(),
        now: Long = System.currentTimeMillis()
    ): Result {
        val clean = all.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f && it.timestamp <= now && it.timestamp >= now - 90 * DAY_MS }
        val byDay = clean.groupBy { dayStart(it.timestamp) }.toSortedMap()
        val days = byDay.size
        if (days < MIN_DAYS) return Result(days, false, null, emptyList(), null)

        val daily = byDay.mapValues { (_, v) -> median(v.map { it.rmssdStandard }) }
        val dailyHr = byDay.mapValues { (_, v) -> median(v.map { it.heartRateAvg.toFloat() }) }
        val last30 = daily.filterKeys { it >= dayStart(now) - 30 * DAY_MS }.values.toList()
        val m = mean(last30); val s = sd(last30)
        val range = (m - s).coerceAtLeast(0f) to (m + s)
        val out = mutableListOf<Insight>()

        // 1. Tags: readings with a tag vs readings without it.
        val tags = clean.flatMap { it.tagList }.groupingBy { it.lowercase() }.eachCount().filter { it.value >= 3 }.keys
        for (tag in tags) {
            val with = clean.filter { s0 -> s0.tagList.any { it.lowercase() == tag } }.map { it.rmssdStandard }
            val without = clean.filter { s0 -> s0.tagList.none { it.lowercase() == tag } }.map { it.rmssdStandard }
            if (without.size < 5) continue
            val d = signedPct(median(with), median(without))
            if (abs(d) >= 8) out += Insight(
                "“${tag.replaceFirstChar { it.uppercase() }}” ${if (d < 0) "lowers" else "raises"} your HRV",
                "Readings tagged $tag average ${abs(d)}% ${if (d < 0) "lower" else "higher"} RMSSD than your other readings (${with.size} tagged).",
                if (d < 0) ReadingInsights.Tone.LOW else ReadingInsights.Tone.GOOD
            )
        }

        // 2. Sleep: hours of the night that ended on a day vs that day's RMSSD.
        val sleepPairs = daily.mapNotNull { (d, v) ->
            sleep.filter { it.end in d until d + DAY_MS }.maxOfOrNull { it.durationMin / 60f }?.let { it to v }
        }
        if (sleepPairs.size >= 7) {
            val r = pearson(sleepPairs.map { it.first }, sleepPairs.map { it.second })
            val good = sleepPairs.filter { it.first >= 7f }.map { it.second }
            val short = sleepPairs.filter { it.first < 7f }.map { it.second }
            if (r != null && good.size >= 2 && short.size >= 2) {
                val d = signedPct(mean(good), mean(short))
                if (abs(d) >= 5) out += Insight(
                    "Sleep ${if (d > 0) "lifts" else "does not lift"} your recovery",
                    "After 7+ hours of sleep your RMSSD averages ${mean(good).roundToInt()} ms, against ${mean(short).roundToInt()} ms after shorter nights (${abs(d)}% ${if (d > 0) "better" else "lower"}).",
                    if (d > 0) ReadingInsights.Tone.GOOD else ReadingInsights.Tone.MID
                )
            }
        }

        // 3. Exercise: the day after a workout vs other days.
        val exDays = (workouts.map { dayStart(it.start) } + all.filter { it.isExercise }.map { dayStart(it.timestamp) }).toSet()
        val isAfter = { d: Long -> dayStart(d - DAY_MS / 2) in exDays }
        val after = daily.filterKeys(isAfter).values.toList()
        val rest = daily.filterKeys { !isAfter(it) }.values.toList()
        if (after.size >= 3 && rest.size >= 3) {
            val d = signedPct(mean(after), mean(rest))
            if (abs(d) >= 5) out += Insight(
                if (d < 0) "Workouts need a recovery day" else "Workouts boost your next day",
                "The day after exercise your RMSSD is ${abs(d)}% ${if (d < 0) "lower" else "higher"} than on other days.",
                if (d < 0) ReadingInsights.Tone.MID else ReadingInsights.Tone.GOOD
            )
        }

        // 4. Time of day: the calmest 4-hour block.
        val blocks = clean.groupBy { Calendar.getInstance().apply { timeInMillis = it.timestamp }.get(Calendar.HOUR_OF_DAY) / 4 }
            .filterValues { it.size >= 5 }.mapValues { (_, v) -> median(v.map { it.rmssdStandard }) }
        if (blocks.size >= 2) {
            val best = blocks.maxBy { it.value }; val worst = blocks.minBy { it.value }
            if (signedPct(best.value, worst.value) >= 10) out += Insight(
                "Your calmest time is ${best.key * 4}:00 to ${best.key * 4 + 4}:00",
                "RMSSD is highest then (${best.value.roundToInt()} ms) and lowest from ${worst.key * 4}:00 to ${worst.key * 4 + 4}:00 (${worst.value.roundToInt()} ms). Plan demanding work and rest around it.",
                ReadingInsights.Tone.GOOD
            )
        }

        // 5. Unusual recent days: last 3 days against the 30-day normal.
        val recentKeys = daily.keys.filter { it >= dayStart(now) - 2 * DAY_MS }
        if (recentKeys.isNotEmpty() && s > 0f) {
            val rec = mean(recentKeys.map { daily.getValue(it) })
            val z = (rec - m) / s
            val hrAll = dailyHr.values.toList(); val hrRec = mean(recentKeys.map { dailyHr.getValue(it) })
            val hrZ = sd(hrAll).let { if (it > 0f) (hrRec - mean(hrAll)) / it else 0f }
            if (z <= -1.5f || hrZ >= 1.5f) out.add(0, Insight(
                "Unusual: your last days are below your normal",
                "RMSSD ${rec.roundToInt()} ms vs your usual ${m.roundToInt()} ms" + (if (hrZ >= 1.5f) " and heart rate is raised" else "") +
                    ". This often comes with poor sleep, stress, alcohol or a cold coming on. Take it easier and keep measuring.",
                ReadingInsights.Tone.LOW
            )) else if (z >= 1.5f) out.add(0, Insight(
                "Unusually good recovery", "RMSSD ${rec.roundToInt()} ms is well above your usual ${m.roundToInt()} ms. A good window for harder training or focused work.",
                ReadingInsights.Tone.GOOD
            ))
        }

        // 6. Next-day outlook: tomorrow regresses toward the normal by the learned day-to-day carry-over.
        val series = daily.values.toList()
        val rho = pearson(series.dropLast(1), series.drop(1))?.coerceIn(0f, 0.9f) ?: 0f
        val today = series.last()
        val predicted = m + rho * (today - m)
        val pd = signedPct(predicted, m)
        val outlook = Insight(
            "Tomorrow's outlook: " + when { pd >= 5 -> "good"; pd <= -8 -> "take it easy"; else -> "steady" },
            "Expected morning RMSSD about ${predicted.roundToInt()} ms (your normal ${range.first.roundToInt()} to ${range.second.roundToInt()} ms). " +
                "Learned from how much each day carries into the next for you (${(rho * 100).roundToInt()}%). A good night's sleep can beat this estimate.",
            when { pd >= 5 -> ReadingInsights.Tone.GOOD; pd <= -8 -> ReadingInsights.Tone.LOW; else -> ReadingInsights.Tone.MID }
        )
        return Result(days, true, range, out, outlook)
    }
}
