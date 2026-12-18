package com.pulsehrv.app.mobile

import java.util.Calendar

/**
 * "Your normal": the middle half (25th to 75th percentile) of your own clean readings over the last
 * 30 days. Like a tolerance band on a drawing: inside it is normal for you, outside it is worth a look.
 * The interquartile range ignores the odd unusual day, so one bad night does not stretch the band.
 *
 * Like is compared with like: a morning reading with your morning normal, a daytime reading with your
 * daytime normal, a night reading with your night normal (HRV is naturally higher at rest and in sleep,
 * so one mixed range would make every afternoon look low). Pure logic, no Android.
 */
object PersonalNormal {
    const val MIN_READINGS = 7
    private const val DAY_MS = 24L * 60 * 60 * 1000

    /** [days]: how many days back these readings reach (at most 30). [mid]: the middle value. */
    data class Range(val low: Float, val high: Float, val count: Int, val days: Int = 0, val mid: Float = (low + high) / 2f) {
        fun place(value: Float): Place = when {
            value < low -> Place.BELOW
            value > high -> Place.ABOVE
            else -> Place.WITHIN
        }
    }

    enum class Place { BELOW, WITHIN, ABOVE }

    /** The three times of day that are compared separately. */
    enum class Kind(val word: String) { MORNING("morning"), DAYTIME("daytime"), NIGHT("night") }

    fun kindOf(s: MeasurementSession): Kind {
        if (s.isMorning) return Kind.MORNING
        val hour = Calendar.getInstance().apply { timeInMillis = s.timestamp }.get(Calendar.HOUR_OF_DAY)
        return if (hour >= 22 || hour < 6) Kind.NIGHT else Kind.DAYTIME
    }

    /** [rmssd] and [hr] cover all readings; [byKind] holds the RMSSD range of each time of day that has enough readings. */
    data class Ranges(val rmssd: Range, val hr: Range, val byKind: Map<Kind, Range> = emptyMap())

    /** The range one reading is judged by, with the words the screen uses to name it. */
    data class Reference(val range: Range, val name: String)

    /** Typical adult range, only until you have [MIN_READINGS] clean readings of your own. */
    val TYPICAL = Range(36f, 48f, 0)

    fun reference(kind: Kind, r: Ranges?): Reference {
        fun named(range: Range, word: String) =
            if (range.days >= 30) Reference(range, "your 30-day ${word}normal") else Reference(range, "your ${word}normal, ${range.days} ${if (range.days == 1) "day" else "days"} so far")
        val own = r?.byKind?.get(kind)
        return when {
            own != null -> named(own, kind.word + " ")
            r != null -> named(r.rmssd, "")
            else -> Reference(TYPICAL, "the typical adult range")
        }
    }

    /** Clean readings of the last 30 days: the only ones any normal range is worked out from. */
    fun clean(all: List<MeasurementSession>, now: Long) = all.filter {
        // Camera readings stay out until the owner has compared them with the watch
        !it.isLowQuality && !it.isExercise && !it.isCamera && it.rmssdStandard > 0f &&
            it.timestamp <= now && it.timestamp > now - 30 * DAY_MS
    }

    fun ranges(all: List<MeasurementSession>, now: Long): Ranges? {
        val clean = clean(all, now)
        fun days(list: List<MeasurementSession>) = (((now - list.minOf { it.timestamp }) / DAY_MS).toInt() + 1).coerceAtMost(30)
        val rmssd = range(clean.map { it.rmssdStandard }) ?: return null
        val hr = range(clean.map { it.heartRateAvg.toFloat() }.filter { it > 0f }) ?: return null
        val byKind = clean.groupBy(::kindOf).mapNotNull { (kind, list) ->
            range(list.map { it.rmssdStandard })?.let { kind to it.copy(days = days(list)) }
        }.toMap()
        return Ranges(rmssd.copy(days = days(clean)), hr.copy(days = days(clean)), byKind)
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
        return Range(q(0.25f), q(0.75f), v.size, mid = q(0.5f))
    }
}
