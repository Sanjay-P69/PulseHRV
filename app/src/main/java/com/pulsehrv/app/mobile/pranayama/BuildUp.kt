package com.pulsehrv.app.mobile.pranayama

import kotlin.math.roundToInt

/**
 * "Build up over days": after every [EVERY] full sessions the in-breath is 0.1 s longer, the out-breath in
 * proportion, up to [maxInSec]. Holds are never lengthened. A session stopped early changes nothing.
 */
data class BuildUp(val on: Boolean = false, val steps: Int = 0, val done: Int = 0, val maxInSec: Int = 8) {
    val extraSec: Double get() = if (on) steps * STEP_SEC else 0.0

    /** The longest in-breath [secs] may reach: the chosen top, and never an out-breath over [MAX_OUT_SEC]. */
    private fun top(secs: List<Double>): Double {
        val byOut = if (secs[2] > 0) MAX_OUT_SEC * secs[0] / secs[2] else MAX_OUT_SEC
        return minOf(maxInSec.toDouble(), byOut)
    }

    /** [secs] (in, hold, out, hold) with the steps taken so far; never shorter than given. */
    fun apply(secs: List<Double>): List<Double> {
        if (extraSec <= 0.0) return secs
        return capped(secs, minOf(secs[0] + extraSec, maxOf(secs[0], top(secs))))
    }

    /** [secs] no longer than the top, for a session that also slows down as it goes; [start] is how it began. */
    fun limit(secs: List<Double>, start: List<Double>): List<Double> =
        if (!on) secs else capped(secs, minOf(secs[0], maxOf(start[0], top(start))))

    private fun capped(secs: List<Double>, inSec: Double): List<Double> =
        if (secs[0] <= 0.0) secs else listOf(tenth(inSec), secs[1], tenth(secs[2] * inSec / secs[0]), secs[3])

    fun atTop(secs: List<Double>) = secs[0] + STEP_SEC / 2 > top(secs)

    /** After a full session breathed as [secs]. */
    fun afterSession(secs: List<Double>): BuildUp = when {
        !on || atTop(secs) -> this
        done + 1 >= EVERY -> copy(steps = steps + 1, done = 0)
        else -> copy(done = done + 1)
    }

    companion object {
        const val STEP_SEC = 0.1
        const val EVERY = 3
        const val MAX_OUT_SEC = 16.0
        val MAX_CHOICES = 4..10
        private fun tenth(v: Double) = (v * 10).roundToInt() / 10.0
    }
}
