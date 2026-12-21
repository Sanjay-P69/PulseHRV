package com.pulsehrv.app.mobile.workout

import kotlin.math.roundToInt

/**
 * Fitness as VO2 max (ml of oxygen per kg per minute; higher is fitter). [measured] = a watch or app measured it and
 * shared it through Health Connect. Otherwise it is a rough estimate from the morning resting pulse:
 * Uth et al. 2004, VO2 max ≈ 15.3 × HRmax / HRrest, with HRmax = 208 − 0.7 × age (Tanaka 2001, same as the zones). Pure.
 */
data class Vo2Max(val value: Double, val measured: Boolean, val date: Long, val restingBpm: Int? = null) {
    val shown: String get() = if (measured) "${(value * 10).roundToInt() / 10.0}" else "about ${value.roundToInt()}"

    companion object {
        private const val DAY = 86_400_000L

        /** [mornings] = (time, average pulse) of clean morning readings. Needs at least 3 in the last 30 days. */
        fun estimate(age: Int?, mornings: List<Pair<Long, Int>>, now: Long): Vo2Max? {
            val recent = mornings.filter { it.second in 35..110 && it.first in (now - 30 * DAY)..now }
            if (recent.size < 3) return null
            val rest = recent.map { it.second }.sorted()[recent.size / 2]
            val hrMax = 208 - 0.7 * (age ?: 40)
            return Vo2Max(15.3 * hrMax / rest, measured = false, date = recent.maxOf { it.first }, restingBpm = rest)
        }

        /** A measured value comes first; the estimate only when there is none. */
        fun pick(measured: Vo2Max?, estimate: Vo2Max?): Vo2Max? = measured ?: estimate
    }
}
