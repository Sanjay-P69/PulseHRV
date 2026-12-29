package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.PersonalNormal
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.ReadingTrends
import com.pulsehrv.app.mobile.SkippedReadings
import java.util.Calendar

/**
 * Everything the Today screen says, worked out once from the readings: the main result, the last seven
 * mornings, the next step and the sleep/walk line. Pure Kotlin, unit-tested; the screen only draws it.
 */
data class TodaySummary(
    /** On top: today's latest clear reading, else the last clear one saved. */
    val main: MeasurementSession?,
    val week: Week,
    /** Today's clear rest readings, newest first. Poor ones are in [notTaken]. */
    val readings: List<MeasurementSession>,
    /** The latest clean reading of today when it is below normal and not yet dealt with; null = no card. */
    val lowReading: MeasurementSession?,
    /** Last night's time asleep (not time in bed) and today's walking, in minutes; null when not known. */
    val asleepMin: Long?,
    val walkedMin: Long?,
    /** Last night from Samsung Health, for the block in the main card. */
    val night: NightInsight.SleepInfo? = null,
    /** This morning's reading; when the morning one was missed, the next clear one before 9 am. */
    val morning: Morning? = null,
    /** Today's readings that could not be used: skipped by the watch, or too poor to count. Never in a graph. */
    val notTaken: List<NotTaken> = emptyList(),
    /** Readings taken within an hour after a workout ended: heart and HRV are not at rest yet. */
    val afterWorkout: Set<String> = emptySet()
) {
    /** [late]: not the morning reading itself; [missed]: why that one is not there, when known. */
    data class Morning(val reading: MeasurementSession, val late: Boolean, val missed: String?)

    enum class Why(val word: String) { OFF_WRIST("Not on the wrist"), POOR("Poor signal"), CHARGING("Watch charging"), LOW_BATTERY("Watch battery low"), BUSY("Something else was running"), OTHER("Not taken") }
    data class NotTaken(val timestamp: Long, val why: Why, val detail: String)

    /** [late]: that day's morning reading was missed, so a later one stands in. */
    /** [usual]: the same weekday over the four weeks before; null when there is none. */
    data class DayValue(val dayStart: Long, val rmssd: Float?, val late: Boolean = false, val usual: Float? = null)

    /** [mornings] is false when there were no morning readings this week, so daily middle values are shown instead. */
    data class Week(val days: List<DayValue>, val normal: PersonalNormal.Range, val mornings: Boolean)

    companion object {
        fun of(
            sessions: List<MeasurementSession>,
            baseline: ReadingInsights.Baseline,
            sleep: List<HealthConnectRepository.Sleep>,
            workouts: List<HealthConnectRepository.Workout>,
            now: Long,
            /** Id of the low reading whose next step was already used or scrolled past. */
            handledLowId: String? = null,
            /** Auto readings the watch skipped, with their reason. */
            skips: List<SkippedReadings.Skip> = emptyList(),
            /** When each workout ended. */
            workoutEnds: List<Long> = emptyList()
        ): TodaySummary {
            val dayStart = ReadingTrends.dayStart(now)
            val dayEnd = addDays(dayStart, 1) + TodayLayout.DAY_TURNS_H * HOUR // the page stays up until 1 am
            val all = sessions.filter { !it.isExercise && it.timestamp in dayStart until dayEnd }.sortedByDescending { it.timestamp }
            val today = all.filter(::isClean)
            val clean = sessions.filter(::isClean)
            val latestToday = today.firstOrNull()
            val todaySkips = skips.filter { it.timestamp in dayStart until dayEnd }
            val morning = morningOf(clean, dayStart)?.let { (s, late) ->
                val missedSkip = todaySkips.filter { it.timestamp < s.timestamp && it.timestamp >= dayStart + MORNING_FROM_H * HOUR }.minByOrNull { it.timestamp }
                val missedPoor = all.filter { !isClean(it) && it.isMorning }.minByOrNull { it.timestamp }
                Morning(s, late, if (!late) null else missedSkip?.let { why(it.reason).word.lowercase() } ?: missedPoor?.let { "poor signal" })
            }
            val notTaken = (todaySkips.map { NotTaken(it.timestamp, why(it.reason), detailFor(why(it.reason))) } +
                all.filter { !isClean(it) }.map { NotTaken(it.timestamp, Why.POOR, if (it.rmssdStandard <= 0f) "Too few clear beats, so it showed 0 ms. Left out of the graphs." else "Watch was loose or you were moving. Left out of the graphs.") })
                .sortedByDescending { it.timestamp }
            val low = latestToday?.takeIf {
                it.id != handledLowId && baseline.referenceFor(it).range.place(it.rmssdStandard) == PersonalNormal.Place.BELOW
            }
            val walked = workouts.filter { it.start in dayStart until dayEnd && it.type.contains("walk", ignoreCase = true) }.sumOf { it.durationMin }
            return TodaySummary(
                main = latestToday ?: clean.maxByOrNull { it.timestamp },
                week = week(clean, baseline, dayStart),
                readings = today,
                lowReading = low,
                asleepMin = sleepFor(sleep, dayStart)?.asleepMinutes,
                walkedMin = walked.takeIf { it > 0 },
                night = sleepFor(sleep, dayStart),
                morning = morning,
                notTaken = notTaken,
                afterWorkout = today.filter { r -> workoutEnds.any { r.timestamp - it in 0 until ReadingContext.AFTER_EXERCISE_MS } }.map { it.id }.toSet()
            )
        }

        private const val HOUR = 3_600_000L
        /** A stand-in for a missed morning reading is taken from this hour to 9 am. */
        private const val MORNING_FROM_H = 5L
        private const val MORNING_TO_H = 9L

        /** The day's morning reading, or the first clear one after it was missed (before 9 am); true = a stand-in. */
        internal fun morningOf(clean: List<MeasurementSession>, day: Long): kotlin.Pair<MeasurementSession, Boolean>? {
            val inDay = clean.filter { it.timestamp in day until day + 24 * HOUR }
            inDay.filter { it.isMorning }.maxByOrNull { it.timestamp }?.let { return it to false }
            return inDay.filter { it.timestamp in day + MORNING_FROM_H * HOUR until day + MORNING_TO_H * HOUR }.minByOrNull { it.timestamp }?.let { it to true }
        }

        private fun why(reason: String) = when (reason) {
            "OFF_BODY" -> Why.OFF_WRIST; "CHARGING" -> Why.CHARGING; "LOW_BATTERY" -> Why.LOW_BATTERY; "BUSY" -> Why.BUSY; else -> Why.OTHER
        }

        private fun detailFor(w: Why) = when (w) {
            Why.OFF_WRIST -> "The watch could not feel your wrist, so no reading was taken."
            Why.CHARGING -> "The watch was on the charger."
            Why.LOW_BATTERY -> "The watch saved its battery."
            Why.BUSY -> "Another reading or a practice was running."
            else -> "The watch did not start this reading."
        }

        private fun week(clean: List<MeasurementSession>, b: ReadingInsights.Baseline, today: Long): Week {
            val days = (6 downTo 0).map { addDays(today, -it) }
            val byDay = clean.groupBy { ReadingTrends.dayStart(it.timestamp) }
            fun morningValue(d: Long) = morningOf(byDay[d].orEmpty(), d)?.first?.rmssdStandard
            fun middleValue(d: Long) = byDay[d].orEmpty().map { it.rmssdStandard }.sorted().let { it.getOrNull(it.size / 2) }
            fun usual(d: Long, value: (Long) -> Float?) = (1..4).mapNotNull { value(addDays(d, -7 * it)) }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
            val mornings = days.map { d -> morningOf(byDay[d].orEmpty(), d).let { DayValue(d, it?.first?.rmssdStandard, it?.second == true, usual(d, ::morningValue)) } }
            if (mornings.any { it.rmssd != null && !it.late }) return Week(mornings, PersonalNormal.reference(PersonalNormal.Kind.MORNING, b.normal).range, true)
            val middle = days.map { d -> DayValue(d, middleValue(d), usual = usual(d, ::middleValue)) }
            return Week(middle, b.normal?.rmssd ?: PersonalNormal.TYPICAL, false)
        }

        private fun isClean(s: MeasurementSession) = !s.isLowQuality && !s.isExercise && s.rmssdStandard > 0f

        // Calendar arithmetic, so a daylight-saving day still lands on midnight.
        private fun addDays(day: Long, n: Int) = Calendar.getInstance().apply { timeInMillis = day; add(Calendar.DAY_OF_YEAR, n) }.timeInMillis
    }
}
