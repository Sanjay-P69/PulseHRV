package com.pulsehrv.app.mobile.insights

/** How one day's average HRV stands against the week before it, in words for History. Pure. */
object DayStanding {
    fun word(day: Int, week: Int?): String = when {
        week == null -> "Day average"
        day - week > TodayLayout.SAME_MS -> "Above your week"
        week - day > TodayLayout.SAME_MS -> "Below your week"
        else -> "About your usual"
    }

    /** The sentence at the top; null when the day has neither readings nor sleep. */
    fun sentence(day: Int?, week: Int?, asleepMin: Long?): String? {
        val short = asleepMin != null && asleepMin < SHORT_MIN
        val main = when {
            day == null -> if (asleepMin == null) return null else return if (short) "A short night." else "A night of sleep, no readings."
            week == null -> "Still learning your usual"
            day - week > TodayLayout.SAME_MS -> "A better day than your week"
            week - day > TodayLayout.SAME_MS -> "A lower day than your week"
            else -> "A steady day"
        }
        return when { !short -> "$main."; week == null -> "$main. The night was short."; else -> "$main after a short night." }
    }

    private const val SHORT_MIN = 6 * 60L
}
