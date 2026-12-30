package com.pulsehrv.app.mobile.insights

/**
 * Which boxes Today shows, in what order, and which are open (owner, 29 Dec 2026). Pure, unit-tested.
 * The other boxes fold to one line; everything else on Today is under "More".
 */
object TodayLayout {
    enum class Part { MORNING, AFTERNOON, EVENING, NIGHT }
    /** The three orders of the page: until exercise or 10 am, then by day, then from 5 pm to 1 am. */
    enum class Page { MORNING, DAY, EVENING }
    enum class Box { LATEST, EXERCISE, RECOVERY, MORNINGS, PROGRESS, HEART, READINGS, BREATHING, FITNESS }
    data class Place(val box: Box, val open: Boolean)

    /** A reading is low when it is more than this far under the 7-day figure for its hour. */
    const val SAME_MS = 3

    /** The page's day runs until this hour, so the evening stays on screen after midnight. */
    const val DAY_TURNS_H = 1
    /** After this hour it is late to start exercising: no more suggestion. */
    const val NO_ADVICE_H = 21

    fun part(hour: Int): Part = when (hour) { in 4..12 -> Part.MORNING; in 13..16 -> Part.AFTERNOON; in 17..21 -> Part.EVENING; else -> Part.NIGHT }

    fun page(hour: Int, exercised: Boolean): Page = when {
        hour >= 17 || hour < DAY_TURNS_H -> Page.EVENING
        hour < 10 && !exercised -> Page.MORNING
        else -> Page.DAY
    }

    /** [now], or the last moment of yesterday while its page is still up. */
    fun pageTime(now: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Long {
        val at = java.time.Instant.ofEpochMilli(now).atZone(zone)
        return if (at.hour < DAY_TURNS_H) at.toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli() - 1 else now
    }

    /** True while an exercise suggestion still makes sense. */
    fun adviceTime(hour: Int): Boolean = hour in DAY_TURNS_H until NO_ADVICE_H

    fun low(value: Int, usual7: Int?): Boolean = usual7 != null && usual7 - value > SAME_MS

    /** A box open for the hour stays; one the user opened stays open too. So none can vanish when the hour moves on. */
    fun isOpen(place: Place, opened: List<String>): Boolean = place.open || place.box.name in opened

    /** [breathe]: the latest reading is low and its suggestion not yet seen. It is offered from 5 pm only, closed. */
    fun of(page: Page, breathe: Boolean): List<Place> {
        fun open(b: Box) = Place(b, true)
        fun shut(b: Box) = Place(b, false)
        return listOf(open(Box.LATEST)) + when (page) {
            Page.MORNING -> listOf(open(Box.EXERCISE), open(Box.RECOVERY), open(Box.MORNINGS), shut(Box.PROGRESS), shut(Box.HEART), shut(Box.READINGS), shut(Box.FITNESS))
            Page.DAY -> listOf(open(Box.PROGRESS), open(Box.EXERCISE), shut(Box.HEART), shut(Box.READINGS), shut(Box.RECOVERY), shut(Box.MORNINGS), shut(Box.FITNESS))
            Page.EVENING -> listOf(open(Box.PROGRESS), shut(Box.HEART), open(Box.EXERCISE)) + (if (breathe) listOf(shut(Box.BREATHING)) else emptyList()) +
                listOf(shut(Box.READINGS), shut(Box.RECOVERY), shut(Box.MORNINGS), shut(Box.FITNESS))
        }
    }

    /** The one sentence at the top. [advice]: the exercise advice, 0 easy, 1 normal, 2 hard. */
    fun headline(part: Part, low: Boolean, busy: Boolean, advice: Int?, readToday: Boolean = true): String = if (!readToday) "No reading yet today. Tap Measure below." else when (part) {
        // A low or busy reading wins over advice to do more.
        Part.MORNING -> when (if ((low || busy) && advice != 0) null else advice) { 0 -> "Take it easy today."; 1 -> "A normal day."; 2 -> "Good to go today."; else -> if (low || busy) "Go gently this morning." else "A steady start." }
        Part.AFTERNOON -> if (low || busy) "Go gently for a while." else "You are holding steady."
        Part.EVENING -> if (low) "Time to slow down." else "Time to wind down."
        Part.NIGHT -> "Time to sleep."
    }

    fun greeting(hour: Int): String = when (hour) { in 4..12 -> "Good morning"; in 13..16 -> "Good afternoon"; in 17..21 -> "Good evening"; else -> "Good night" }

    /** True when the three latest mornings were all clearly under their weekday's usual. [days]: oldest first. */
    fun lowRun(days: List<Pair<Float?, Float?>>): Boolean =
        days.takeLast(3).let { last -> last.size == 3 && last.all { (v, usual) -> v != null && usual != null && usual - v > SAME_MS } }
}
