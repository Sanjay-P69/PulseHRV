package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.HealthConnectRepository.Sleep
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.PersonalNormal
import com.pulsehrv.app.mobile.ReadingInsights
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/** One night's HRV as the average of its readings, and the user's own normal nights (owner, 26 Dec 2026). Pure. */
object NightHrv {
    /** A night needs this many good readings taken while asleep. */
    const val MIN_READINGS = 4
    /** Nights the normal range looks back over, and how many are needed before it is used. */
    const val RANGE_DAYS = 30
    const val MIN_NIGHTS = 14
    /** The weekly average and the fewest nights it is worked out from (Australian Institute of Sport HRV guidelines). */
    const val WEEK = 7
    const val WEEK_MIN = 3

    data class Night(val average: Float, val count: Int)

    /** A clear reading with a good signal. Readings from before the signal was recorded count as good. */
    fun good(s: MeasurementSession): Boolean =
        !s.isLowQuality && !s.isExercise && s.rmssdStandard > 0f && ReadingInsights.quality(s).label != "Fair"

    /** Good watch readings that began and ended inside [sleep]. A reading's time is when it ended. */
    fun readings(all: List<MeasurementSession>, sleep: Sleep): List<MeasurementSession> =
        all.filter { !it.isCamera && good(it) && it.timestamp - it.durationSeconds * 1000L >= sleep.start && it.timestamp <= sleep.end }

    fun of(all: List<MeasurementSession>, sleep: Sleep): Night? =
        readings(all, sleep).takeIf { it.size >= MIN_READINGS }?.let { l -> Night(l.map { it.rmssdStandard }.average().toFloat(), l.size) }

    /**
     * Normal: the average plus or minus half the usual variation, worked out on the logarithm because HRV is skewed
     * (smallest worthwhile change, same guidelines). Null under [MIN_NIGHTS] nights.
     */
    fun usual(nights: List<Float>): PersonalNormal.Range? {
        val v = nights.filter { it > 0f }.map { ln(it.toDouble()) }
        if (v.size < MIN_NIGHTS) return null
        val mean = v.average()
        val sd = sqrt(v.sumOf { (it - mean) * (it - mean) } / (v.size - 1))
        return PersonalNormal.Range(exp(mean - sd / 2).toFloat(), exp(mean + sd / 2).toFloat(), v.size, RANGE_DAYS, exp(mean).toFloat())
    }

    /** The average of the week's nights; null under [WEEK_MIN]. */
    fun week(nights: List<Float>): Float? = nights.takeIf { it.size >= WEEK_MIN }?.average()?.toFloat()
}
