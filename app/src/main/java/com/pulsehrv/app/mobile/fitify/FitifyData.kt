package com.pulsehrv.app.mobile.fitify

import com.google.gson.Gson

/** One set: [amount] seconds or reps. [target] is what Fitify planned when the set was cut short. */
data class FitifySet(val amount: Int, val seconds: Boolean, val target: Int? = null) {
    val text: String get() = if (seconds) durationText(amount) else "$amount reps"

    companion object {
        fun durationText(sec: Int): String = if (sec < 60) "$sec s" else "%d:%02d min".format(sec / 60, sec % 60)
    }
}

/** One exercise of a workout. [setsRead] is false when Fitify's history for it could not be matched for certain. */
data class FitifyExercise(val name: String, val sets: List<FitifySet> = emptyList(), val setsRead: Boolean = true) {
    /** "3 sets · 10, 10, 10 reps", "30 s" — what the card shows next to the name. */
    val summary: String get() = when {
        !setsRead || sets.isEmpty() -> "sets not read"
        sets.size == 1 -> sets.first().text
        sets.all { !it.seconds } -> "${sets.size} sets · ${sets.joinToString(", ") { "${it.amount}" }} reps"
        else -> "${sets.size} sets · ${sets.joinToString(", ") { it.text }}"
    }
}

/** How strongly an exercise uses each muscle, 1 (light) to 5; [stretch] when it stretches them instead. */
data class Muscles(val stretch: Boolean, val levels: Map<String, Int>)

/** One finished Fitify workout. [start] is the time shown in Fitify's list, which has no seconds. */
data class FitifyWorkout(
    val start: Long,
    val name: String,
    val minutes: Int,
    val calories: Int,
    val exercises: List<FitifyExercise>,
    /** Fitify's own exercise count, to show when the import read fewer. */
    val expectedExercises: Int,
    /** How often it was read. Workouts saved before 19 Dec 2026 have 0. */
    val tries: Int = 0
) {
    val key: String get() = "$start|$name"
    /** Cut short: the next import reads it again, at most three times in all. */
    val readAgain: Boolean get() = exercises.size < expectedExercises && tries < 3
    val complete: Boolean get() = exercises.size >= expectedExercises && exercises.all { it.setsRead }
}

/** All imported workouts, newest first. Stored as one JSON file and carried in the backup. */
data class FitifyData(val workouts: List<FitifyWorkout> = emptyList(), /** By exercise name, read once from its page. */ val muscles: Map<String, Muscles> = emptyMap()) {

    fun with(w: FitifyWorkout): FitifyData = withAll(listOf(w))

    fun withAll(new: List<FitifyWorkout>): FitifyData {
        val keys = new.map { it.key }.toSet()
        return copy(workouts = (workouts.filter { it.key !in keys } + new).sortedByDescending { it.start })
    }

    /** Restore: merge keeps what is already on the phone; replace takes the backup as it is. */
    fun mergedWith(other: FitifyData, merge: Boolean): FitifyData =
        if (!merge) other else FitifyData((workouts + other.workouts).distinctBy { it.key }.sortedByDescending { it.start }, other.muscles + muscles)

    fun toJson(): String = gson.toJson(this)

    companion object {
        private val gson = Gson()

        @Suppress("SENSELESS_COMPARISON") // Gson leaves missing fields null
        fun fromJson(json: String?): FitifyData {
            val d = json?.let { runCatching { gson.fromJson(it, FitifyData::class.java) }.getOrNull() } ?: return FitifyData()
            return FitifyData(d.workouts ?: return FitifyData(), d.muscles ?: emptyMap())
        }
    }
}
