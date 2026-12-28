package com.pulsehrv.app.mobile.insights

/**
 * Which boxes Today shows at what hour, and which are open (owner, 28 Dec 2026). Pure, unit-tested.
 * The other boxes fold to one line; everything else on Today is under "More".
 */
object TodayLayout {
    enum class Part { MORNING, AFTERNOON, EVENING, NIGHT }
    enum class Box { LATEST, RECOVERY, MORNINGS, PROGRESS, READINGS, BREATHING }
    data class Place(val box: Box, val open: Boolean)

    /** A reading is low when it is more than this far under the 7-day figure for its hour. */
    const val SAME_MS = 3

    fun part(hour: Int): Part = when (hour) { in 4..12 -> Part.MORNING; in 13..16 -> Part.AFTERNOON; in 17..21 -> Part.EVENING; else -> Part.NIGHT }

    fun low(value: Int, usual7: Int?): Boolean = usual7 != null && usual7 - value > SAME_MS

    /** A box open for the hour stays; one the user opened stays open too. So none can vanish when the hour moves on. */
    fun isOpen(place: Place, opened: List<String>): Boolean = place.open || place.box.name in opened

    /** [low] brings the breathing box up, any time from 1 pm. */
    fun of(part: Part, low: Boolean): List<Place> {
        fun open(b: Box) = Place(b, true)
        fun shut(b: Box) = Place(b, false)
        val up = low && part != Part.MORNING
        val rest = when (part) {
            Part.MORNING -> listOf(open(Box.RECOVERY), open(Box.MORNINGS), shut(Box.PROGRESS), shut(Box.READINGS))
            Part.AFTERNOON -> listOf(open(Box.PROGRESS), open(Box.READINGS), shut(Box.RECOVERY), shut(Box.MORNINGS))
            Part.EVENING -> listOf(open(Box.PROGRESS), shut(Box.READINGS), shut(Box.RECOVERY), shut(Box.MORNINGS))
            Part.NIGHT -> listOf(shut(Box.PROGRESS), shut(Box.READINGS), shut(Box.RECOVERY), shut(Box.MORNINGS))
        }
        return listOf(open(Box.LATEST)) + (if (up) listOf(open(Box.BREATHING)) else emptyList()) + rest + (if (up) emptyList() else listOf(shut(Box.BREATHING)))
    }

    /** The one sentence at the top. [advice]: the exercise advice, 0 easy, 1 normal, 2 hard. */
    fun headline(part: Part, low: Boolean, busy: Boolean, advice: Int?, readToday: Boolean = true): String = if (!readToday) "No reading yet today. Tap Measure below." else when (part) {
        // A low or busy reading wins over advice to do more.
        Part.MORNING -> when (if ((low || busy) && advice != 0) null else advice) { 0 -> "Take it easy today."; 1 -> "A normal day."; 2 -> "Good to go today."; else -> if (low || busy) "Go gently this morning." else "A steady start." }
        Part.AFTERNOON -> if (low) "A few slow minutes would help." else if (busy) "Go gently for a while." else "You are holding steady."
        Part.EVENING -> if (low) "Time to slow down." else "Time to wind down."
        Part.NIGHT -> "Time to sleep."
    }

    fun greeting(hour: Int): String = when (hour) { in 4..12 -> "Good morning"; in 13..16 -> "Good afternoon"; in 17..21 -> "Good evening"; else -> "Good night" }

    /** True when the three latest mornings were all clearly under their weekday's usual. [days]: oldest first. */
    fun lowRun(days: List<Pair<Float?, Float?>>): Boolean =
        days.takeLast(3).let { last -> last.size == 3 && last.all { (v, usual) -> v != null && usual != null && usual - v > SAME_MS } }
}
