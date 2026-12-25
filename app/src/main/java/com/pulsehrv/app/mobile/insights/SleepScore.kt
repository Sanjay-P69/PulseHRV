package com.pulsehrv.app.mobile.insights

import kotlin.math.roundToInt

/** PulseHRV's own sleep score (not Samsung's): four parts of 25, each with the sum that made it. */
object SleepScore {
    /** [points] is null when there is not enough history; [working] is shown to the owner as it is. */
    data class Part(val name: String, val points: Int?, val working: String, val rule: String)
    data class Score(val total: Int, val parts: List<Part>)

    /** Normal sleep in minutes for the age (National Sleep Foundation 2015, PubMed 29073412). 0 = age not entered. */
    fun need(age: Int): Pair<Long, Long> = 420L to if (age >= 65) 480L else 540L

    fun of(asleepMin: Long, inBedMin: Long, lateMin: Long?, lowest: Int?, usualLowest: Int?, needMin: Long, hasStages: Boolean = true): Score {
        fun part(share: Double) = (share.coerceIn(0.0, 1.0) * 25).roundToInt()
        val length = part(asleepMin.toDouble() / needMin)
        val timing = lateMin?.let { part(1 - (kotlin.math.abs(it) - 30) / 90.0) }
        val asleepShare = if (inBedMin > 0) asleepMin * 100.0 / inBedMin else 0.0
        val unbroken = if (hasStages) part((asleepShare - 75) / 20) else null
        val heart = if (lowest != null && usualLowest != null) (25 - 3 * (lowest - usualLowest).coerceAtLeast(0)).coerceAtLeast(0) else null
        val parts = listOf(
            Part("Length", length, "$asleepMin ÷ $needMin min × 25 = $length" + if (asleepMin > needMin) " (25 at most)" else "", "Full marks for ${needMin / 60} hours or more."),
            Part("Timing", timing, lateMin?.let { "${kotlin.math.abs(it)} min ${if (it >= 0) "after" else "before"} your usual time = $timing" } ?: "Needs 3 earlier nights",
                "Full marks within 30 min of your usual time, none at 2 hours."),
            Part("Unbroken", unbroken, if (hasStages) "${asleepShare.roundToInt()}% asleep in bed = $unbroken" else "No sleep stages were shared", "Full marks at 95% asleep, none at 75%."),
            Part("Heart", heart, heart?.let { "lowest $lowest, usual $usualLowest bpm = $heart" } ?: "Needs heart rate for this night and 3 earlier ones",
                "Full marks at or under your usual lowest, 3 off for each beat above.")
        )
        val known = parts.mapNotNull { it.points }
        return Score((known.sum() * 100.0 / (25 * known.size)).roundToInt(), parts)
    }
}
