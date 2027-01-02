package com.pulsehrv.app.mobile.report

import java.util.Calendar
import kotlin.math.roundToInt

/** The comparisons the reports add, as plain Kotlin so their figures can be tested. */
object ReportFacts {

    fun startOfDay(t: Long): Long = Calendar.getInstance().apply {
        timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** [days] after the start of the day of [t], by the calendar so a clock change does not shift it. */
    fun plusDays(t: Long, days: Int): Long = Calendar.getInstance().apply { timeInMillis = startOfDay(t); add(Calendar.DAY_OF_YEAR, days) }.timeInMillis

    data class Span(val start: Long, val end: Long)

    /** For each of [days] days ending on [last]'s day, the longest sleep that ended that day; null when none was recorded. */
    fun nights(sleeps: List<Span>, last: Long, days: Int): List<Pair<Long, Span?>> = (days - 1 downTo 0).map { back ->
        val day = plusDays(last, -back)
        // A night ends between 6 pm the evening before and 2 pm on the day it belongs to.
        day to sleeps.filter { it.end >= day - 6 * 3600_000L && it.end < day + 14 * 3600_000L }.maxByOrNull { it.end - it.start }
    }

    /** "Third longest of 7. Week average 5 h 12 min." for the last of [minutes]; nights without sleep are left out. */
    fun placeInWeek(minutes: List<Long?>): String? {
        val tonight = minutes.lastOrNull() ?: return null
        val known = minutes.filterNotNull()
        if (known.size < 2) return "Not enough nights yet to compare."
        val rank = known.count { it > tonight } + 1
        val word = listOf("The longest", "Second longest", "Third longest", "Fourth longest", "Fifth longest", "Sixth longest", "Seventh longest")
        val place = if (rank == known.size && known.size > 2) "The shortest" else word.getOrElse(rank - 1) { "Number $rank" }
        val mean = known.average().roundToInt()
        return "$place of ${known.size} recorded nights. Average ${mean / 60} h ${mean % 60} min."
    }

    /** The reading closest to [at] from the side asked for, within [window]; null when there is none. */
    fun near(readings: List<Pair<Long, Float>>, at: Long, before: Boolean, window: Long = 3 * 3600_000L): Float? =
        readings.filter { if (before) it.first <= at && it.first >= at - window else it.first >= at && it.first <= at + window }
            .minByOrNull { kotlin.math.abs(it.first - at) }?.second

    /** Totals for each of the last [weeks] stretches of seven days ending with [last]'s day, oldest first. */
    fun weeklyMinutes(items: List<Pair<Long, Int>>, last: Long, weeks: Int): List<Int> = (weeks - 1 downTo 0).map { w ->
        val end = plusDays(last, 1 - 7 * w); val start = plusDays(end, -7)
        items.filter { it.first >= start && it.first < end }.sumOf { it.second }
    }
}
