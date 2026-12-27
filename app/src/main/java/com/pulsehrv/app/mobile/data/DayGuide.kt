package com.pulsehrv.app.mobile.data

import android.content.Context
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.PersonalNormal
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.UserProfile
import com.pulsehrv.app.mobile.fitify.FitifyImportService
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.insights.Days
import com.pulsehrv.app.mobile.insights.HelpsYou
import com.pulsehrv.app.mobile.insights.LateSleep
import com.pulsehrv.app.mobile.insights.NightHrv
import com.pulsehrv.app.mobile.insights.Ready
import com.pulsehrv.app.mobile.insights.ReadyCheck
import com.pulsehrv.app.mobile.insights.SleepTrend
import com.pulsehrv.app.mobile.insights.TodaySummary
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import com.pulsehrv.app.mobile.workout.DayEffort
import com.pulsehrv.app.mobile.workout.Effort
import com.pulsehrv.app.mobile.workout.WorkoutDay
import com.pulsehrv.app.mobile.workout.WorkoutEffect

private const val MIN = 60_000L
private const val HOUR = 60 * MIN

/** The user's exercise from both sources, and the effort of any day. Heart rate already read is kept in memory. */
class EffortBook(private val fitify: List<FitifyWorkout>, private val shared: List<HealthConnectRepository.Workout>, age: Int?,
                 private val heart: suspend (Long, Long) -> List<Pair<Long, Int>>) {
    val edges: List<Int> = WorkoutDay.edges(age).dropLast(1)

    /** Fitify's workouts, and the watch's or another app's where they are not the same exercise. Walks are not workouts here. */
    fun spans(day: Long): List<Pair<Long, Long>> {
        val end = Days.plus(day, 1)
        val own = fitify.filter { it.start in day until end }.map { it.start to it.start + it.minutes * MIN }
        val others = others(day).map { it.start to it.end }
        return Effort.merge(own + others)
    }

    /** Workouts of [day] that are not already there from Fitify. */
    fun others(day: Long): List<HealthConnectRepository.Workout> {
        val end = Days.plus(day, 1)
        val own = fitify.filter { it.start in day until end }.map { it.start to it.start + it.minutes * MIN }
        return shared.filter { w -> w.start in day until end && !w.type.contains("walk", ignoreCase = true) && own.none { (a, b) -> w.start < b && a < w.end } }
    }

    suspend fun of(day: Long): DayEffort {
        val spans = spans(day)
        if (spans.isEmpty()) return DayEffort.Rest
        return Effort.of(heart(spans.first().first - MIN, spans.last().second + 2 * MIN), spans, edges)
    }

    /** Workout days of the 30 days before [day], with their effort. */
    suspend fun before(day: Long): Map<Long, DayEffort> = (1..30).map { Days.plus(day, -it) }.filter { spans(it).isNotEmpty() }.associateWith { of(it) }

    companion object {
        private val kept = java.util.concurrent.ConcurrentHashMap<Pair<Long, Long>, List<Pair<Long, Int>>>()

        fun of(context: Context, fitify: List<FitifyWorkout>): EffortBook {
            val app = context.applicationContext
            return EffortBook(fitify, HealthConnectRepository.workouts.value, UserProfile.load(app, HealthConnectRepository.profile.value).ageYears) { from, to ->
                // The watch may still be sending the last hours, so only older ones are kept.
                val old = to < System.currentTimeMillis() - 12 * HOUR
                kept[from to to].takeIf { old } ?: HealthConnectRepository.heartRate(app, from, to).also { if (old && it.isNotEmpty()) kept[from to to] = it }
            }
        }
    }
}

/** Everything the app's morning card and "What helps you" need about mornings. Pure apart from [EffortBook]. */
object DayGuide {
    /** Heart and HRV are not at rest for some hours after exercise, so such a reading cannot stand in for the morning. */
    private const val REST_AFTER_WORKOUT = 3 * HOUR
    /** Awake readings this soon after exercise do not move the day's advice. */
    const val AFTER_EXERCISE = com.pulsehrv.app.mobile.insights.ReadingContext.AFTER_EXERCISE_MS
    /** Camera mornings averaged together where there is no watch. */
    private const val CAMERA_MORNINGS = 3

    /**
     * The morning reading of [day] that can be judged. Watch and camera are never mixed: with a watch only its readings
     * count, without one only the camera's. [counted] leaves out readings taken during a breathing practice.
     */
    fun morning(counted: List<MeasurementSession>, day: Long, hasWatch: Boolean, spans: List<Pair<Long, Long>>): MeasurementSession? =
        TodaySummary.morningOf(counted.filter { s ->
            s.timestamp >= day && !s.isLowQuality && !s.isExercise && s.rmssdStandard > 0f && s.isCamera != hasWatch &&
                spans.none { (from, to) -> s.timestamp > from && s.timestamp - s.durationSeconds * 1000L < to + REST_AFTER_WORKOUT }
        }, day)?.first

    /** Good awake watch readings of [day], oldest first: after [woke], and none within an hour after exercise. */
    fun awake(counted: List<MeasurementSession>, day: Long, woke: Long, spans: List<Pair<Long, Long>>): List<MeasurementSession> {
        val end = Days.plus(day, 1)
        return counted.filter { s ->
            val from = s.timestamp - s.durationSeconds * 1000L
            from >= woke && s.timestamp < end && !s.isCamera && NightHrv.good(s) && PersonalNormal.kindOf(s) != PersonalNormal.Kind.NIGHT &&
                spans.none { (a, b) -> s.timestamp > a && from < b + AFTER_EXERCISE }
        }.sortedBy { it.timestamp }
    }

    /** What today's advice is worked out from. [counted] leaves out readings taken during a breathing practice. */
    suspend fun readyInput(counted: List<MeasurementSession>, baseline: ReadingInsights.Baseline, sleep: List<HealthConnectRepository.Sleep>,
                           book: EffortBook, today: Long, hasWatch: Boolean, workouts: Boolean): ReadyCheck.Input {
        val yesterday = Days.plus(today, -1)
        val night = SleepTrend.nightFor(sleep, today)
        val rest = ReadyCheck.Input(
            nights = 0, hrv = null, usual = null,
            asleepMin = night?.let(SleepTrend::asleepMinutes), usualAsleepMin = LateSleep.usualAsleepMin(sleep, today),
            yesterday = if (workouts) book.of(yesterday) else null,
            usualEffort = if (workouts) Effort.usual(book.before(yesterday).values) else null
        )
        if (!hasWatch) return camera(counted, book, today, rest)
        fun at(day: Long) = SleepTrend.nightFor(sleep, day)?.let { NightHrv.of(counted, it) }
        val last = at(today)
        val before = (1..NightHrv.RANGE_DAYS).associateWith { at(Days.plus(today, -it))?.average }
        val awake = night?.let { awake(counted, today, it.end, book.spans(today)) }.orEmpty().takeLast(ReadyCheck.DAY_READINGS)
        val got = night?.let { NightHrv.readings(counted, it).size } ?: 0
        return rest.copy(
            nights = before.values.count { it != null }, hrv = last?.average, usual = NightHrv.usual(before.values.filterNotNull()),
            week = NightHrv.week(listOfNotNull(last?.average) + (1 until NightHrv.WEEK).mapNotNull { before[it] }), readings = last?.count ?: got,
            day = awake.takeIf { it.size == ReadyCheck.DAY_READINGS }?.map { it.rmssdStandard }?.average()?.toFloat(),
            dayUsual = baseline.normal?.byKind?.get(PersonalNormal.Kind.DAYTIME),
            missing = if (night == null) "No sleep record for last night has arrived yet." else "Not enough data: $got good ${if (got == 1) "reading" else "readings"} last night, and ${NightHrv.MIN_READINGS} are needed."
        )
    }

    /** Without a watch there are no night readings: the average of the last 3 camera mornings stands in. */
    private fun camera(counted: List<MeasurementSession>, book: EffortBook, today: Long, rest: ReadyCheck.Input): ReadyCheck.Input {
        val all = (0..NightHrv.RANGE_DAYS).associateWith { d -> Days.plus(today, -d).let { morning(counted, it, false, book.spans(it))?.rmssdStandard } }
        val recent = (0 until NightHrv.WEEK).mapNotNull { all[it] }
        return rest.copy(
            nights = (1..NightHrv.RANGE_DAYS).count { all[it] != null }, usual = NightHrv.usual((1..NightHrv.RANGE_DAYS).mapNotNull { all[it] }), camera = true,
            hrv = recent.takeIf { all[0] != null && it.size >= CAMERA_MORNINGS }?.take(CAMERA_MORNINGS)?.average()?.toFloat(), readings = CAMERA_MORNINGS,
            week = NightHrv.week(recent), asleepMin = rest.asleepMin,
            missing = if (all[0] == null) "Take a camera reading this morning, before you exercise." else "Not enough data: $CAMERA_MORNINGS mornings in the last week are needed."
        )
    }

    /** How often the word on single readings changed in a day, beside how often this advice would have. */
    data class Comparison(val days: Int, val single: Float, val advice: Float)

    /** The last [back] finished days with an answer. Yesterday's effort is left out, as it never changes during a day. */
    suspend fun compare(counted: List<MeasurementSession>, baseline: ReadingInsights.Baseline, sleep: List<HealthConnectRepository.Sleep>, book: EffortBook, today: Long, back: Int = 14): Comparison? {
        val counts = (1..back).mapNotNull { b ->
            val day = Days.plus(today, -b)
            val woke = SleepTrend.nightFor(sleep, day)?.end ?: return@mapNotNull null
            val input = readyInput(counted.filter { it.timestamp <= woke }, baseline, sleep, book, day, hasWatch = true, workouts = false)
            val morning = ReadyCheck.of(input) as? Ready.Verdict ?: return@mapNotNull null
            val end = Days.plus(day, 1)
            val shown = counted.filter { it.timestamp in (woke + 1) until end && !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }.sortedBy { it.timestamp }
            val awake = awake(counted, day, woke, book.spans(day))
            val levels = listOf(morning.level) + awake.windowed(ReadyCheck.DAY_READINGS).mapNotNull { w ->
                (ReadyCheck.of(input.copy(day = w.map { it.rmssdStandard }.average().toFloat())) as? Ready.Verdict)?.level }
            changes(shown.map { ReadingInsights.state(it, baseline) }) to changes(levels)
        }
        return counts.takeIf { it.isNotEmpty() }?.let { c -> Comparison(c.size, c.map { it.first }.average().toFloat(), c.map { it.second }.average().toFloat()) }
    }

    private fun changes(l: List<Any>) = l.zipWithNext().count { (a, b) -> a != b }

    /** The habits set beside each morning of the last [HelpsYou.WINDOW_DAYS] days. */
    suspend fun helps(counted: List<MeasurementSession>, sleep: List<HealthConnectRepository.Sleep>, practices: List<PracticeRecord>, log: DailyData,
                      book: EffortBook, today: Long, hasWatch: Boolean, workouts: Boolean): HelpsYou.Report {
        val days = (0 until HelpsYou.WINDOW_DAYS).map { Days.plus(today, -it) }
        val mornings = days.mapNotNull { d -> morning(counted, d, hasWatch, book.spans(d))?.let { d to it.rmssdStandard } }.toMap()
        fun factor(name: String, has: (Long) -> Boolean?) = HelpsYou.Factor(name, mornings.keys.mapNotNull { d -> has(d)?.let { d to it } }.toMap())
        val byDay = practices.groupBy { Days.startOf(it.timestamp) }.mapValues { (_, l) -> l.sumOf { it.durationSec } }
        val firstPractice = byDay.keys.minOrNull()
        val firstNote = log.days.filter { it.notes != null }.minOfOrNull { it.date }
        val noted = (DayNotes.presets + DayNotes.own(log)).filterNot { it == DayNotes.ASLEEP_LATE || it == DayNotes.UNWELL }
        val out = mutableListOf(
            factor("Breathing, 10 min or more") { d -> firstPractice?.let { f -> Days.plus(d, -1).let { y -> if (y < f) null else (byDay[y] ?: 0) >= 600 } } },
            factor("Slept 7 h or more") { d -> SleepTrend.nightFor(sleep, d)?.let { SleepTrend.asleepMinutes(it) >= 420 } },
            factor(DayNotes.ASLEEP_LATE) { d -> log.day(Days.key(Days.plus(d, -1))).asleepLate ?: LateSleep.of(sleep, d) }
        )
        // Notes count from the first one ever made: before that, nobody knows.
        noted.forEach { n -> out += factor(n) { d -> Days.key(Days.plus(d, -1)).let { y -> if (firstNote == null || y < firstNote) null else n in log.day(y).notes.orEmpty() } } }
        if (workouts) {
            val efforts = (1..HelpsYou.WINDOW_DAYS).map { Days.plus(today, -it) }.associateWith { book.of(it) }
            // Health Connect gives about a month, so an older day without a workout may only be unknown.
            val since = Days.plus(today, -30)
            Effort.usual(efforts.values)?.let { u ->
                val mid = Math.round(u.mid)
                out += factor("Harder workout, effort over $mid") { d -> Days.plus(d, -1).let { y -> efforts[y]?.takeIf { it != DayEffort.Rest || y >= since }?.points?.let { it > mid } } }
            }
        }
        return HelpsYou.of(mornings, out)
    }
}

/** What the workout report adds under the heart-rate graph. */
data class WorkoutExtras(
    val effort: DayEffort,
    val usual: PersonalNormal.Range?,
    /** Monday to Sunday of the report's week; null = still to come. */
    val week: List<DayEffort?>,
    /** Totals of the four weeks before, those whose workouts could all be judged. */
    val earlierWeeks: List<Int>,
    /** Workouts counted here that the report's list does not show. */
    val also: List<String>,
    val recovery: WorkoutEffect.Recovery?,
    val usualRecoveryMin: Int?,
    val drop: WorkoutEffect.Drop,
    val usualDrop: Int?
) {
    val weekPoints: Int get() = week.sumOf { it?.points ?: 0 }
    val weekUnknown: Int get() = week.count { it == DayEffort.Unknown }
}

object WorkoutExtrasLoader {
    suspend fun load(day: Long, now: Long, counted: List<MeasurementSession>, normal: PersonalNormal.Ranges?, shared: List<HealthConnectRepository.Workout>,
                     book: EffortBook, heart: suspend (Long, Long) -> List<Pair<Long, Int>>): WorkoutExtras {
        val today = Days.startOf(now); val monday = Days.monday(day)
        val week = (0..6).map { Days.plus(monday, it) }.map { d -> if (d > today) null else book.of(d) }
        val earlier = (1..4).mapNotNull { w ->
            val days = (0..6).map { book.of(Days.plus(monday, it - 7 * w)) }
            days.takeIf { l -> DayEffort.Unknown !in l && l.any { it is DayEffort.Points } }?.sumOf { it.points ?: 0 }
        }
        val before = book.before(day)
        val own = recovery(day, counted, normal, book)
        return WorkoutExtras(
            book.of(day), Effort.usual(before.values), week, earlier,
            book.others(day).map { "${it.type} ${it.durationMin} min" },
            own, WorkoutEffect.median(before.keys.mapNotNull { recovery(it, counted, normal, book)?.minutesToUsual }),
            drop(day, shared, book, heart),
            WorkoutEffect.median(before.keys.mapNotNull { (drop(it, shared, book, heart) as? WorkoutEffect.Drop.Measured)?.beats })
        )
    }

    /** Exercise with less than half an hour between is one workout; of several in a day, the longest is shown. */
    private fun groups(spans: List<Pair<Long, Long>>): List<Pair<Long, Long>> {
        val out = mutableListOf<Pair<Long, Long>>()
        spans.forEach { s -> val last = out.lastOrNull(); if (last != null && s.first - last.second < 30 * MIN) out[out.lastIndex] = last.first to s.second else out += s }
        return out
    }

    private fun recovery(day: Long, counted: List<MeasurementSession>, normal: PersonalNormal.Ranges?, book: EffortBook): WorkoutEffect.Recovery? {
        val usual = normal?.byKind?.get(PersonalNormal.Kind.DAYTIME) ?: return null
        val all = groups(book.spans(day))
        val main = all.maxByOrNull { it.second - it.first } ?: return null
        val until = minOf(all.firstOrNull { it.first > main.second }?.first ?: Long.MAX_VALUE, day + 22 * HOUR)
        val readings = counted.filter { it.timestamp >= day && it.timestamp < until && !it.isLowQuality && !it.isExercise && !it.isCamera && it.rmssdStandard > 0f && PersonalNormal.kindOf(it) != PersonalNormal.Kind.NIGHT }
            .map { WorkoutEffect.Reading(it.timestamp - it.durationSeconds * 1000L, it.timestamp, Math.round(it.rmssdStandard)) }
        return WorkoutEffect.recovery(main.first, main.second, until, readings, Math.round(usual.low), Math.round(usual.high))
    }

    /** Needs the exact end from the watch's own recording: Fitify gives whole minutes only. */
    private suspend fun drop(day: Long, shared: List<HealthConnectRepository.Workout>, book: EffortBook, heart: suspend (Long, Long) -> List<Pair<Long, Int>>): WorkoutEffect.Drop {
        val main = groups(book.spans(day)).maxByOrNull { it.second - it.first } ?: return WorkoutEffect.Drop.NoData
        val end = shared.filter { it.source != FitifyImportService.FITIFY_PACKAGE && !it.type.contains("walk", ignoreCase = true) && it.start < main.second && main.first < it.end }
            .maxOfOrNull { it.end } ?: return WorkoutEffect.Drop.NoData
        return WorkoutEffect.drop(heart(end - MIN, end + 2 * MIN), end, book.edges[2])
    }
}
