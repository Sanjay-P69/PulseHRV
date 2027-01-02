package com.pulsehrv.app.mobile.report

import android.content.Context
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.fitify.FitifyStore
import com.pulsehrv.app.mobile.fitify.FitifyWorkout

/** What surrounds one day's workouts: the four weeks up to it, and HRV before and after. */
data class ExerciseContext(val weeks: List<Int>, val before: Float?, val after: Float?, val nextMorning: Float?) {
    companion object {
        fun of(workouts: List<FitifyWorkout>, all: List<Pair<Long, Int>>, sessions: List<MeasurementSession>): ExerciseContext {
            val from = workouts.minOf { it.start }; val to = workouts.maxOf { it.start + it.minutes * 60_000L }
            val clean = sessions.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }
            val readings = clean.map { it.timestamp to it.rmssdStandard }
            val next = ReportFacts.plusDays(from, 1)
            val morning = clean.filter { it.isMorning && it.timestamp in next until ReportFacts.plusDays(next, 1) }.minByOrNull { it.timestamp }
            return ExerciseContext(ReportFacts.weeklyMinutes(all, from, 4), ReportFacts.near(readings, from, before = true),
                ReportFacts.near(readings, to, before = false), morning?.rmssdStandard)
        }

        fun of(context: Context, workouts: List<FitifyWorkout>, sessions: List<MeasurementSession>) =
            of(workouts, FitifyStore(context).data.value.workouts.map { it.start to it.minutes }, sessions)
    }
}
