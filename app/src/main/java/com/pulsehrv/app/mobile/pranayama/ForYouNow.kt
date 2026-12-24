package com.pulsehrv.app.mobile.pranayama

import com.pulsehrv.app.mobile.MeasurementSession
import java.util.Calendar

/**
 * One breathing exercise for this moment, and why. Pure Kotlin. The first rule that applies wins:
 * something calls for care, then recent exercise, then a low reading, then the time of day.
 * Blood pressure and heart figures only hold back unsuitable exercises; nothing here is a diagnosis.
 */
object ForYouNow {
    data class Now(
        val hour: Int,
        val sunday: Boolean = false,
        val highStress: Boolean = false,
        val highPressure: Boolean = false,
        val lowHrv: Boolean = false,
        val highHeart: Boolean = false,
        /** Minutes since exercise ended, or null. */
        val minutesSinceExercise: Long? = null,
        /** The last practice finished today, so it is not offered again straight away. */
        val lastPracticeId: String? = null,
        /** Blood pressure cannot be checked right now, so nothing with a breath hold. */
        val noHoldOnly: Boolean = false
    )

    data class Pick(val practiceId: String, val why: List<String>)

    /** At or above this (mmHg) a blood pressure counts as high (ESH/ISH office threshold). */
    const val HIGH_SYSTOLIC = 140
    const val HIGH_DIASTOLIC = 90

    fun pick(n: Now): Pick {
        val bed = n.hour >= 20 || n.hour < 5
        fun first(vararg ids: String) = ids.firstOrNull { it != n.lastPracticeId } ?: ids[0]
        // No breath hold: whenever something calls for care or a reading is off.
        fun noHold() = if (bed) first("bhramari", "long_out") else first("long_out", "calm_six")
        val care = listOfNotNull("your last blood pressure was high".takeIf { n.highPressure }, "stress is high".takeIf { n.highStress })
        return when {
            care.isNotEmpty() -> Pick(noHold(), care + "calm breathing, no holds")
            n.minutesSinceExercise != null && n.minutesSinceExercise in 0..90 -> Pick("long_out", listOf("you exercised ${n.minutesSinceExercise} min ago", "a long out-breath helps you recover"))
            n.lowHrv || n.highHeart -> Pick(noHold(), listOfNotNull("your HRV is below your usual".takeIf { n.lowHrv }, "your heart rate is above your usual".takeIf { n.highHeart }))
            n.noHoldOnly -> Pick(noHold(), listOf("calm breathing, no holds"))
            bed -> Pick(first("four_seven_eight", "bhramari"), listOf("it is close to bedtime"))
            n.hour < 8 -> first("bright_morning", "calm_six").let { id ->
                Pick(id, listOfNotNull("a start to the morning", "it has long breath holds, so skip it if your blood pressure is high".takeIf { id == "bright_morning" }))
            }
            n.hour < 11 -> Pick(first("calm_six", "anulom_vilom"), listOf("a steady morning"))
            n.hour < 15 -> Pick(first("anulom_vilom", "calm_six"), listOf("gentle, for the middle of the day"))
            n.hour < 17 -> if (n.sunday) Pick(first("calm_six", "ujjayi"), listOf("a relaxed Sunday afternoon"))
                else Pick(first("box", "ujjayi"), listOf("to focus in the working afternoon"))
            else -> Pick(first("ujjayi", "long_out"), listOf("to unwind in the evening"))
        }
    }

    private const val MINUTE = 60_000L
    private const val DAY = 24 * 60 * MINUTE

    /**
     * The same pick, ready to show, for the Today prompt and the notifications, so every
     * suggestion in the app follows one set of safety rules.
     */
    fun suggest(
        now: Long, sessions: List<MeasurementSession>, practices: List<PracticeRecord>,
        pressure: Triple<Long, Int, Int>? = null,
        /** The caller already knows the reading is low, however old it is. */
        lowReading: Boolean = false,
        noHoldOnly: Boolean = false
    ): PranayamaRecommender.Result {
        val seen = at(now, sessions, practices, emptyList(), pressure)
        val moment = seen.copy(lowHrv = seen.lowHrv || lowReading, noHoldOnly = noHoldOnly)
        val pick = pick(moment)
        val practice = PranayamaCatalog.byId(pick.practiceId)!!
        val input = RecommendInput.from(sessions, now, moment.hour)
        return PranayamaRecommender.Result(practice, PranayamaRecommender.topMudras(practice, input),
            pick.why.joinToString(". ") { why -> why.replaceFirstChar { it.uppercase() } })
    }

    /** The moment as the app knows it. */
    fun at(
        now: Long, sessions: List<MeasurementSession>, practices: List<PracticeRecord>,
        exerciseEnds: List<Long>, pressure: Triple<Long, Int, Int>? = null
    ): Now {
        val c = Calendar.getInstance().apply { timeInMillis = now }
        val input = RecommendInput.from(sessions, now, c.get(Calendar.HOUR_OF_DAY))
        val clear = sessions.filter { !it.isLowQuality && !it.isExercise && it.heartRateAvg > 0 && it.timestamp in (now - 30 * DAY)..now }.sortedBy { it.timestamp }
        val latest = clear.lastOrNull()?.takeIf { now - it.timestamp < DAY / 2 }
        val usualHeart = clear.map { it.heartRateAvg }.sorted().let { if (it.size < 7) null else it[it.size / 2] }
        val exercised = (exerciseEnds + sessions.filter { it.isExercise }.map { it.timestamp }).filter { it <= now }.maxOrNull()
        val midnight = (c.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        return Now(
            hour = input.hour,
            sunday = c.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY,
            highStress = input.highStress,
            // A week-old cuff reading says little about today.
            highPressure = pressure != null && now - pressure.first in 0..7 * DAY && (pressure.second >= HIGH_SYSTOLIC || pressure.third >= HIGH_DIASTOLIC),
            lowHrv = input.lowHrv,
            highHeart = latest != null && usualHeart != null && latest.heartRateAvg >= usualHeart + 10,
            minutesSinceExercise = exercised?.let { (now - it) / MINUTE }?.takeIf { it <= 90 },
            lastPracticeId = practices.filter { it.completed && it.timestamp in midnight..now }.maxByOrNull { it.timestamp }?.practiceId
        )
    }
}