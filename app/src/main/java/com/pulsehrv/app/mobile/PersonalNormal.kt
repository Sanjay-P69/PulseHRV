package com.pulsehrv.app.mobile

/**
 * "Your normal": the middle half (25th to 75th percentile) of your own clean readings over the last
 * 30 days. Like a tolerance band on a drawing: inside it is normal for you, outside it is worth a look.
 * The interquartile range ignores the odd unusual day, so one bad night does not stretch the band.
 * Pure logic, no Android.
 */
object PersonalNormal {
    const val MIN_READINGS = 7
    private const val DAY_MS = 24L * 60 * 60 * 1000

    data class Range(val low: Float, val high: Float, val count: Int) {
        fun place(value: Float): Place = when {
            value < low -> Place.BELOW
            value > high -> Place.ABOVE
            else -> Place.WITHIN
        }
    }

    enum class Place { BELOW, WITHIN, ABOVE }

    data class Ranges(val rmssd: Range, val hr: Range)

    fun ranges(all: List<MeasurementSession>, now: Long): Ranges? {
        val clean = all.filter {
            // Camera readings stay out until the owner has compared them with the watch
            !it.isLowQuality && !it.isExercise && !it.isCamera && it.rmssdStandard > 0f &&
                it.timestamp <= now && it.timestamp > now - 30 * DAY_MS
        }
        val rmssd = range(clean.map { it.rmssdStandard }) ?: return null
        val hr = range(clean.map { it.heartRateAvg.toFloat() }.filter { it > 0f }) ?: return null
        return Ranges(rmssd, hr)
    }

    /** Interquartile range with linear interpolation; null under [MIN_READINGS] values. */
    fun range(values: List<Float>): Range? {
        if (values.size < MIN_READINGS) return null
        val v = values.sorted()
        fun q(p: Float): Float {
            val pos = p * (v.size - 1)
            val i = pos.toInt()
            val f = pos - i
            return if (i + 1 < v.size) v[i] + (v[i + 1] - v[i]) * f else v[i]
        }
        return Range(q(0.25f), q(0.75f), v.size)
    }
}
