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

    /**
     * The morning reading of [day] that can be judged. Watch and camera are never mixed: with a watch only its readings
     * count, without one only the camera's. [counted] leaves out readings taken during a breathing practice.
     */
    fun morning(counted: List<MeasurementSession>, day: Long, hasWatch: Boolean, spans: List<Pair<Long, Long>>): MeasurementSession? =
        TodaySummary.morningOf(counted.filter { s ->
            s.timestamp >= day && !s.isLowQuality && !s.isExercise && s.rmssdStandard > 0f && s.isCamera != hasWatch &&
                spans.none { (from, to) -> s.timestamp > from && s.timestamp - s.durationSeconds * 1000L < to + REST_AFTER_WORKOUT }
        }, day)?.first

    suspend fun readyInput(counted: List<MeasurementSession>, baseline: ReadingInsights.Baseline, sleep: List<HealthConnectRepository.Sleep>,
                           book: EffortBook, today: Long, hasWatch: Boolean, workouts: Boolean): ReadyCheck.Input {
        fun at(day: Long) = morning(counted, day, hasWatch, book.spans(day))
        val reading = at(today)
        val before = (1..30).mapNotNull { at(Days.plus(today, -it)) }
        // Like is compared with like: the app's own range for this kind of reading; the camera has a range of its own.
        val usual = when {
            !hasWatch -> PersonalNormal.range(before.map { it.rmssdStandard })
            reading == null -> baseline.normal?.byKind?.get(PersonalNormal.Kind.MORNING)
            else -> baseline.normal?.byKind?.get(PersonalNormal.kindOf(reading))
        }
        val yesterday = Days.plus(today, -1)
        return ReadyCheck.Input(
            mornings = before.size + if (reading != null) 1 else 0,
            hrv = reading?.rmssdStandard, usual = usual,
            asleepMin = SleepTrend.nightFor(sleep, today)?.let(SleepTrend::asleepMinutes),
            usualAsleepMin = LateSleep.usualAsleepMin(sleep, today),
            yesterday = if (workouts) book.of(yesterday) else null,
            usualEffort = if (workouts) Effort.usual(book.before(yesterday).values) else null
        )
    }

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
