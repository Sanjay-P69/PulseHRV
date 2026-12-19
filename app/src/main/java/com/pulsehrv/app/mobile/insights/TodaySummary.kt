package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.PersonalNormal
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.ReadingTrends
import java.util.Calendar

/**
 * Everything the Today screen says, worked out once from the readings: the main result, the last seven
 * mornings, the next step and the sleep/walk line. Pure Kotlin, unit-tested; the screen only draws it.
 */
data class TodaySummary(
    /** The reading that stands for today (this morning's, else today's latest, else the last one saved). */
    val main: MeasurementSession?,
    val week: Week,
    /** Today's rest readings, newest first (low-quality ones included, marked as such). */
    val readings: List<MeasurementSession>,
    /** The latest clean reading of today when it is below normal and not yet dealt with; null = no card. */
    val lowReading: MeasurementSession?,
    /** Last night's time asleep (not time in bed) and today's walking, in minutes; null when not known. */
    val asleepMin: Long?,
    val walkedMin: Long?,
    /** Last night from Samsung Health, for the block in the main card. */
    val night: NightInsight.SleepInfo? = null
) {
    data class DayValue(val dayStart: Long, val rmssd: Float?)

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
            handledLowId: String? = null
        ): TodaySummary {
            val dayStart = ReadingTrends.dayStart(now)
            val dayEnd = addDays(dayStart, 1)
            val today = sessions.filter { !it.isExercise && it.timestamp in dayStart until dayEnd }.sortedByDescending { it.timestamp }
            val clean = sessions.filter(::isClean)
            val latestToday = today.firstOrNull(::isClean)
            val low = latestToday?.takeIf {
                it.id != handledLowId && baseline.referenceFor(it).range.place(it.rmssdStandard) == PersonalNormal.Place.BELOW
            }
            val walked = workouts.filter { it.start in dayStart until dayEnd && it.type.contains("walk", ignoreCase = true) }.sumOf { it.durationMin }
            return TodaySummary(
                main = ReadingInsights.mainReading(today) ?: clean.maxByOrNull { it.timestamp },
                week = week(clean, baseline, dayStart),
                readings = today,
                lowReading = low,
                asleepMin = sleepFor(sleep, dayStart)?.asleepMinutes,
                walkedMin = walked.takeIf { it > 0 },
                night = sleepFor(sleep, dayStart)
            )
        }

        private fun week(clean: List<MeasurementSession>, b: ReadingInsights.Baseline, today: Long): Week {
            val days = (6 downTo 0).map { addDays(today, -it) }
            val byDay = clean.groupBy { ReadingTrends.dayStart(it.timestamp) }
            val mornings = days.map { d -> DayValue(d, byDay[d].orEmpty().filter { it.isMorning }.maxByOrNull { it.timestamp }?.rmssdStandard) }
            if (mornings.any { it.rmssd != null }) return Week(mornings, PersonalNormal.reference(PersonalNormal.Kind.MORNING, b.normal).range, true)
            val middle = days.map { d ->
                val v = byDay[d].orEmpty().map { it.rmssdStandard }.sorted()
                DayValue(d, v.getOrNull(v.size / 2))
            }
            return Week(middle, b.normal?.rmssd ?: PersonalNormal.TYPICAL, false)
        }

        private fun isClean(s: MeasurementSession) = !s.isLowQuality && !s.isExercise && s.rmssdStandard > 0f

        // Calendar arithmetic, so a daylight-saving day still lands on midnight.
        private fun addDays(day: Long, n: Int) = Calendar.getInstance().apply { timeInMillis = day; add(Calendar.DAY_OF_YEAR, n) }.timeInMillis
    }
}
