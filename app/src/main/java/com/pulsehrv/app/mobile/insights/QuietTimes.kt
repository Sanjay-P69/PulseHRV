package com.pulsehrv.app.mobile.insights

/** Stretches without heart rate, with the reason the watch gave for its hourly reading in that time. Pure. */
object QuietTimes {
    enum class Why(val word: String) { CHARGING("Charging"), OFF_WRIST("Off wrist"), LOW_BATTERY("Low battery"), UNKNOWN("No heart data") }
    data class Quiet(val from: Long, val to: Long, val why: Why)

    /** [skips]: when an automatic reading was skipped, and the watch's reason. [live]: [to] is now, and the last stretch may only not have arrived yet. */
    fun of(samples: List<Pair<Long, Int>>, skips: List<Pair<Long, String>>, from: Long, to: Long, live: Boolean): List<Quiet> =
        HeartTimeline.gaps(samples, from, to).mapNotNull { (a, b) ->
            val said = skips.filter { it.first in a..b }.mapNotNull { reason(it.second) }
            val why = said.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            if (why == null && live && b == to) null else Quiet(a, b, why ?: Why.UNKNOWN)
        }

    private fun reason(code: String) = when (code) { "CHARGING" -> Why.CHARGING; "OFF_BODY" -> Why.OFF_WRIST; "LOW_BATTERY" -> Why.LOW_BATTERY; else -> null }
}
