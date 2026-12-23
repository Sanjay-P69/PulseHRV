package com.pulsehrv.app.mobile.insights

/** Which cards History shows under a day, in which order, and which five events its short note keeps. Pure. */
object DayCards {
    enum class Card { SLEEP, EXERCISE, PREVIOUS_HEART, HRV, BREATHING }

    /**
     * The owner's order (23 Dec): sleep leads until 5 pm; the day's HRV moves above yesterday's heart at 3 pm,
     * and leads in the evening. A past day reads like a morning.
     */
    fun order(isToday: Boolean, hour: Int): List<Card> = when {
        !isToday || hour < 15 -> listOf(Card.SLEEP, Card.EXERCISE, Card.PREVIOUS_HEART, Card.HRV, Card.BREATHING)
        hour < 17 -> listOf(Card.SLEEP, Card.EXERCISE, Card.HRV, Card.PREVIOUS_HEART, Card.BREATHING)
        else -> listOf(Card.HRV, Card.EXERCISE, Card.BREATHING, Card.SLEEP, Card.PREVIOUS_HEART)
    }

    /** Sleep, the workout, up to two practices and the latest reading first; any room left goes to the latest others. */
    fun top(events: List<DayStory.Event>, n: Int = 5): List<DayStory.Event> {
        if (events.size <= n) return events
        fun of(k: DayStory.Kind) = events.filter { it.kind == k }
        val first = of(DayStory.Kind.SLEEP).take(1) + of(DayStory.Kind.EXERCISE).take(1) + of(DayStory.Kind.BREATHING).take(2) + of(DayStory.Kind.HRV).takeLast(1)
        val rest = events.filterNot { e -> first.any { it === e } }.takeLast((n - first.size).coerceAtLeast(0))
        return (first.take(n) + rest).sortedBy { it.time }
    }
}
