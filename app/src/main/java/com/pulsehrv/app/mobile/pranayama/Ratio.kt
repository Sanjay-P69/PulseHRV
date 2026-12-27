package com.pulsehrv.app.mobile.pranayama

import kotlin.math.abs
import kotlin.math.roundToInt

/** In : Hold : Out : Hold out as parts of the in-breath, the way teachers write it. Pure. */
object Ratio {
    /** The ratio the exercise is taught with; stage [i], the finish last. */
    fun normal(p: PranayamaPractice, i: Int = 0): List<Double> = of((p.stages.getOrNull(i) ?: p.finish ?: p.stages[0]).ratio)

    fun of(secs: List<Double>): List<Double> = secs.map { it / secs[0] }

    /** "1 : 0 : 2 : 0". [grows]: the last pause gets longer during the session, so it has no one number. */
    fun text(r: List<Double>, grows: Boolean = false): String =
        r.mapIndexed { k, v -> if (k == 3 && grows) "grows" else number(v) }.joinToString(" : ")

    /** The growing last pause is left out; tenths of a second lost in rounding are not a change. */
    fun same(a: List<Double>, b: List<Double>, grows: Boolean = false): Boolean =
        a.indices.all { k -> k == 3 && grows || abs(a[k] - b[k]) < 0.06 }

    private fun number(v: Double): String = (v * 100).roundToInt().let { n ->
        when { n % 100 == 0 -> "${n / 100}"; n % 10 == 0 -> "${n / 100}.${n / 10 % 10}"; else -> "${n / 100}.${"%02d".format(n % 100)}" }
    }
}

/** Why "Slow down during this session" is not offered; null when it is. */
val SessionConfig.noSlowDown: String? get() = when {
    canGrow -> null
    practice.isMultiStage -> "Its stages have set speeds."
    else -> "Its pause already grows during the session."
}

/** Why "Build up over days" is not offered; null when it is. */
val SessionConfig.noBuildUp: String? get() {
    if (canBuildUp) return null
    noSlowDown?.let { return it }
    val secs = parts?.getOrNull(0) ?: practice.stages[0].ratio.map { it * effectiveBaseSec }
    return when {
        secs[1] > 0.0 || secs[3] > 0.0 -> "It has a hold, and PulseHRV never makes a hold longer from day to day."
        practice.id == "calm_six" -> "Its steady pace of about six breaths a minute is the exercise."
        secs[0] < 3.0 -> "Its in-breath is under 3 seconds, so there is nothing to build on."
        else -> "It is a strong exercise. Its timing stays as set."
    }
}
