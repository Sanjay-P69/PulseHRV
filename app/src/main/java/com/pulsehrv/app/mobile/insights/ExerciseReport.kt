package com.pulsehrv.app.mobile.insights

/** Whether Today has an exercise report to show: only then does "Ready for exercise?" make way. Pure. */
object ExerciseReport {
    /**
     * Fitify and shared workouts count only with workouts switched on, and shared ones (source app to start) only
     * from the apps the user chose, because only those are drawn. A strap exercise always shows.
     */
    fun has(today: Long, showWorkouts: Boolean, fitify: List<Long>, shared: List<Pair<String, Long>>, chosen: Set<String>, strap: List<Long>): Boolean =
        strap.any { it >= today } || showWorkouts && (fitify.any { it >= today } || shared.any { it.first in chosen && it.second >= today })
}
