package com.pulsehrv.app.mobile.strap

import com.pulsehrv.app.mobile.MeasurementSession
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A chest strap reading and a watch reading of the same moment are one moment: only the strap one counts, the watch
 * one is kept to compare. A weak strap reading replaces nothing. Pure.
 */
object StrapPairs {
    const val SOURCE = "Polar H10"
    const val TRIGGER = "STRAP"
    /** Both are stamped at their end; started together they finish within seconds. */
    private const val SAME_MS = 90_000L

    val MeasurementSession.isStrap: Boolean get() = sensorSource == SOURCE
    private fun good(s: MeasurementSession) = s.isStrap && !s.isLowQuality && s.rmssdStandard > 0f
    private fun isWatch(s: MeasurementSession) = !s.isStrap && !s.isCamera && !s.isExercise

    private fun same(a: MeasurementSession, b: MeasurementSession) = abs(a.timestamp - b.timestamp) <= SAME_MS

    /** Everything but the watch readings that only compare with a strap reading. */
    fun counted(all: List<MeasurementSession>): List<MeasurementSession> {
        val straps = all.filter(::good)
        return if (straps.isEmpty()) all else all.filterNot { w -> isWatch(w) && straps.any { same(it, w) } }
    }

    fun watchFor(strap: MeasurementSession, all: List<MeasurementSession>): MeasurementSession? =
        all.filter { isWatch(it) && same(strap, it) }.minByOrNull { abs(it.timestamp - strap.timestamp) }

    /** For each good strap reading, the watch reading of the same moment, shown beside it and never counted. */
    fun companions(all: List<MeasurementSession>): Map<String, MeasurementSession> {
        val watch = all.filter { isWatch(it) && !it.isLowQuality && it.rmssdStandard > 0f }
        if (watch.isEmpty()) return emptyMap()
        return all.filter(::good).mapNotNull { s -> watchFor(s, watch)?.let { s.id to it } }.toMap()
    }

    /** [ids] plus the watch readings that would start to count once these strap readings are gone. */
    fun deleteTogether(ids: Set<String>, all: List<MeasurementSession>): Set<String> {
        val before = counted(all).mapTo(HashSet()) { it.id }
        return ids + counted(all.filterNot { it.id in ids }).filter { it.id !in before }.map { it.id }
    }

    data class Difference(val pairs: Int, /** Strap minus watch, average RMSSD in ms. */ val rmssdMs: Int)

    fun difference(all: List<MeasurementSession>): Difference? {
        val d = all.filter(::good).mapNotNull { s ->
            watchFor(s, all)?.takeIf { !it.isLowQuality && it.rmssdStandard > 0f }?.let { s.rmssdStandard - it.rmssdStandard }
        }
        return if (d.isEmpty()) null else Difference(d.size, d.average().roundToInt())
    }
}
