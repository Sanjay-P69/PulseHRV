package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import kotlin.math.roundToInt

/**
 * A day told in order: the night's sleep, the morning reading, workouts, breathing practices and readings after them.
 * And for the calendar, which of the four (HRV, sleep, breathing, exercise) the day has. Pure.
 */
object DayStory {
    enum class Kind { SLEEP, HRV, EXERCISE, BREATHING }
    /** [name] and [value] are the same event for a row with its number on the right. */
    data class Event(val time: Long, val kind: Kind, val title: String, val sub: String, val reading: MeasurementSession? = null, val name: String = title, val value: String = "")
    data class Parts(val hrv: Boolean, val sleep: Boolean, val breathing: Boolean, val exercise: Boolean)

    private const val DAY = 24 * 3_600_000L

    private fun hm(min: Long) = if (min < 60) "$min min" else "${min / 60} h ${"%02d".format(min % 60)} m"

    fun parts(day: Long, sessions: List<MeasurementSession>, sleep: List<HealthConnectRepository.Sleep>, practices: List<PracticeRecord>, workouts: List<FitifyWorkout>, hcWorkouts: List<HealthConnectRepository.Workout>) = Parts(
        hrv = sessions.any { it.timestamp in day until day + DAY && !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f },
        sleep = sleep.any { it.end in day until day + 14 * 3_600_000L },
        breathing = practices.any { it.timestamp in day until day + DAY && it.completed },
        exercise = workouts.any { it.start in day until day + DAY } || hcWorkouts.any { it.start in day until day + DAY && !it.type.contains("walk", true) }
    )

    fun of(
        day: Long, sessions: List<MeasurementSession>, b: ReadingInsights.Baseline, sleep: List<HealthConnectRepository.Sleep>,
        practices: List<PracticeRecord>, workouts: List<FitifyWorkout>, hcWorkouts: List<HealthConnectRepository.Workout>, timeOf: (Long) -> String
    ): List<Event> {
        val out = mutableListOf<Event>()
        sleep.filter { it.end in day until day + 14 * 3_600_000L }.maxByOrNull { it.durationMin }?.let { s ->
            val asleep = s.durationMin - (s.stages["Awake"] ?: 0L)
            out += Event(s.start, Kind.SLEEP, "Slept ${hm(asleep)}", "Until ${timeOf(s.end)}" + (s.stages["Deep"]?.let { ", deep ${hm(it)}" } ?: ""), name = "Sleep", value = hm(asleep))
        }
        val dayWorkouts = workouts.filter { it.start in day until day + DAY }.sortedBy { it.start }
        // Workouts close together (a warm-up, the main one, a stretch) are one block.
        val blocks = mutableListOf<MutableList<FitifyWorkout>>()
        dayWorkouts.forEach { w -> val last = blocks.lastOrNull()?.last(); if (last != null && w.start - (last.start + last.minutes * 60_000L) < 30 * 60_000L) blocks.last() += w else blocks += mutableListOf(w) }
        blocks.forEach { bl -> out += Event(bl.first().start, Kind.EXERCISE, "${bl.sumOf { it.minutes }} min, ${bl.sumOf { it.calories }} cal", bl.joinToString { it.name }, name = "Workout", value = "${bl.sumOf { it.minutes }} min") }
        hcWorkouts.filter { it.start in day until day + DAY && !it.type.contains("walk", true) && dayWorkouts.none { f -> kotlin.math.abs(f.start - it.start) < 15 * 60_000L } }
            .forEach { out += Event(it.start, Kind.EXERCISE, "${it.durationMin} min, ${it.title ?: it.type}", "From Health Connect", name = it.title ?: it.type, value = "${it.durationMin} min") }
        practices.filter { it.timestamp in day until day + DAY && it.completed }.forEach { p ->
            val m = p.durationSec / 60; val s = p.durationSec % 60
            out += Event(p.timestamp, Kind.BREATHING, p.name ?: p.practiceId, "${if (m > 0) "$m min " else ""}${if (s > 0) "$s s" else ""}".trim() + ", ${p.completedCycles} breaths", name = p.name ?: p.practiceId, value = if (m > 0) "$m min" else "$s s")
        }
        val practiceEnds = out.filter { it.kind == Kind.BREATHING }.map { it.time }
        sessions.filter { it.timestamp in day until day + DAY && !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }.forEach { r ->
            val st = ReadingInsights.state(r, b)
            val after = when {
                r.isMorning -> "Morning reading"
                practiceEnds.any { r.timestamp - it in 0 until 45 * 60_000L } -> "After the practice"
                blocks.any { bl -> r.timestamp - (bl.last().start + bl.last().minutes * 60_000L) in 0 until 60 * 60_000L } -> "Soon after the workout"
                r.isCamera -> "Phone camera"
                r.sensorSource == com.pulsehrv.app.mobile.strap.StrapPairs.SOURCE -> "Polar H10"
                else -> if (r.triggerType.contains("HOURLY")) "Automatic" else "Manual"
            }
            out += Event(r.timestamp, Kind.HRV, "${r.rmssdStandard.roundToInt()} ms, ${st.title}", after, r, name = st.title, value = "${r.rmssdStandard.roundToInt()} ms")
        }
        // Too many automatic readings make the story long: keep the morning one, those with a reason, and at most four others.
        val auto = out.filter { it.kind == Kind.HRV && (it.sub == "Automatic") }
        val dropped = if (auto.size > 4) auto.sortedBy { it.time }.let { a -> a - a.filterIndexed { i, _ -> i % ((a.size + 3) / 4) == 0 }.toSet() } else emptyList()
        return (out - dropped.toSet()).sortedBy { it.time }
    }
}
