package com.pulsehrv.app.mobile.insights

/** Which five events the day's timeline keeps before "Show more". Pure. */
object DayCards {
    /** Sleep, the workout, up to two practices and the latest reading first; any room left goes to the latest others. */
    fun top(events: List<DayStory.Event>, n: Int = 5): List<DayStory.Event> {
        if (events.size <= n) return events
        fun of(k: DayStory.Kind) = events.filter { it.kind == k }
        val first = of(DayStory.Kind.SLEEP).take(1) + of(DayStory.Kind.EXERCISE).take(1) + of(DayStory.Kind.BREATHING).take(2) + of(DayStory.Kind.HRV).takeLast(1)
        val rest = events.filterNot { e -> first.any { it === e } }.takeLast((n - first.size).coerceAtLeast(0))
        return (first.take(n) + rest).sortedBy { it.time }
    }
}
