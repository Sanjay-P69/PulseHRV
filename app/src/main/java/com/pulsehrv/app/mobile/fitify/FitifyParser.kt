package com.pulsehrv.app.mobile.fitify

import java.util.Calendar
import java.util.TimeZone

/** A row of Fitify's Workouts list. */
data class FitifyCard(val dateText: String, val start: Long, val name: String, val minutes: Int, val calories: Int)

/** One dated block of an exercise's "Exercise History" screen. */
data class HistoryEntry(val day: Int, val month: Int, val workout: String, val sets: List<FitifySet>)

/**
 * Turns the texts on Fitify's screens, in reading order, into data. Pure Kotlin, so it is tested against
 * real captured screens. Anything half scrolled off the screen is left out, never guessed.
 */
object FitifyParser {
    private val cardDate = Regex("""(\d{1,2})[/.\-](\d{1,2})[/.\-](\d{2,4}),?\s+(\d{1,2}):(\d{2})(?:\s*([AaPp])\.?[Mm]\.?)?""")
    private val cardSummary = Regex("""(\d+)\s+minutes?\s*•\s*(\d+)\s+calories?""")
    private val header = Regex("""(\d{1,2})\s+(\p{L}{3,})\.?(?:\s+\d{4})?\s+·\s+(\d+)\s+rounds?(?:\s+·.*)?""")
    private val measure = Regex("""(?:(\d+):(\d{2})|(\d+)\s*(s|×|x))""")
    private val statLabel = Regex("""(?:Max|Total|Average)\s.+|Strength|Volume""")
    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    const val HISTORY_TITLE = "Exercise History"

    /** Fitify uses non-breaking spaces in places; make them ordinary ones. */
    fun clean(text: CharSequence): String = text.toString().replace(Regex("""[\s\p{Z}]+"""), " ").trim()

    fun isCardDate(text: String) = cardDate.matches(text)

    /** Workouts on the list screen, newest first. [dayFirst] follows the phone's date order. */
    fun cards(texts: List<String>, dayFirst: Boolean = true, zone: TimeZone = TimeZone.getDefault()): List<FitifyCard> =
        texts.indices.mapNotNull { i ->
            val start = cardStart(texts[i], dayFirst, zone) ?: return@mapNotNull null
            val name = texts.getOrNull(i + 1) ?: return@mapNotNull null
            val m = texts.getOrNull(i + 2)?.let { cardSummary.matchEntire(it) } ?: return@mapNotNull null
            FitifyCard(texts[i], start, name, m.groupValues[1].toInt(), m.groupValues[2].toInt())
        }

    private fun cardStart(text: String, dayFirst: Boolean, zone: TimeZone): Long? {
        val g = cardDate.matchEntire(text)?.groupValues ?: return null
        val a = g[1].toInt(); val b = g[2].toInt()
        val year = g[3].toInt().let { if (it < 100) 2000 + it else it }
        val hour = g[4].toInt().let { h -> when (g[6].lowercase()) { "p" -> h % 12 + 12; "a" -> h % 12; else -> h } }
        return runCatching {
            Calendar.getInstance(zone).apply {
                clear(); isLenient = false
                set(year, (if (dayFirst) b else a) - 1, if (dayFirst) a else b, hour, g[5].toInt())
            }.timeInMillis
        }.getOrNull()
    }

    /**
     * The fully visible blocks of an Exercise History screen, newest first. A block reads: date and rounds,
     * two or three value/label pairs, one value per round, workout name. It only counts when the number of
     * values equals the number of rounds and the name has been reached.
     */
    fun history(texts: List<String>, workoutName: String): List<HistoryEntry> = texts.indices.mapNotNull { at ->
        val h = header.matchEntire(texts[at])?.groupValues ?: return@mapNotNull null
        val month = months.indexOf(h[2].take(3).lowercase()).takeIf { it >= 0 } ?: return@mapNotNull null
        var i = at + 1
        var stats = 0
        while (i + 1 < texts.size && set(texts[i]) != null && texts[i + 1] != workoutName && statLabel.matches(texts[i + 1])) { i += 2; stats++ }
        val sets = mutableListOf<FitifySet>()
        while (i < texts.size) { sets += set(texts[i]) ?: break; i++ }
        val name = texts.getOrNull(i)?.takeIf { it != HISTORY_TITLE && !header.matches(it) } ?: return@mapNotNull null
        if (stats == 0 || sets.size != h[3].toInt()) null else HistoryEntry(h[1].toInt(), month, name, sets)
    }

    /** Day and month of every block that has at least its date on screen, for knowing when to stop scrolling. */
    fun historyDates(texts: List<String>): List<Pair<Int, Int>> = texts.mapNotNull { t ->
        val h = header.matchEntire(t)?.groupValues ?: return@mapNotNull null
        months.indexOf(h[2].take(3).lowercase()).takeIf { it >= 0 }?.let { h[1].toInt() to it }
    }

    /** "10 ×", "30 s", "1:30", or "29 s 30 s" for a set stopped at 29 of 30 seconds. */
    fun set(text: String): FitifySet? {
        val found = measure.findAll(text).toList()
        if (found.isEmpty() || found.size > 2 || text.replace(measure, "").isNotBlank()) return null
        val parts = found.map { m ->
            val g = m.groupValues
            if (g[1].isNotEmpty()) (g[1].toInt() * 60 + g[2].toInt()) to true else g[3].toInt() to (g[4] == "s")
        }
        val (amount, seconds) = parts[0]
        val target = parts.getOrNull(1)?.also { if (it.second != seconds) return null }?.first
        return FitifySet(amount, seconds, target)
    }
}
