package com.pulsehrv.app.mobile.fitify

import com.google.gson.Gson
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** What the long import keeps so that it can go on after a break. [reached]: every week from now back to this day is in. */
data class FitifyProgress(val reached: String? = null, val histories: Map<String, List<DatedSets>> = emptyMap(), /** The day each history was read. */ val readOn: Map<String, String> = emptyMap()) {
    fun toJson(): String = Gson().toJson(this)

    companion object {
        @Suppress("SENSELESS_COMPARISON") // Gson leaves missing fields null
        fun fromJson(json: String?): FitifyProgress =
            json?.let { runCatching { Gson().fromJson(it, FitifyProgress::class.java) }.getOrNull() }?.let { FitifyProgress(it.reached, it.histories ?: emptyMap(), it.readOn ?: emptyMap()) } ?: FitifyProgress()
    }
}

/** One exercise's sets in one workout; [day] is yyyy-mm-dd. */
data class DatedSets(val day: String, val workout: String, val sets: List<FitifySet>)

/**
 * Brings in every workout back to [until]. It goes through Stats week by week, newest first. An exercise's own page is
 * opened only the first time its name is met: its whole history is read there, and serves every older workout too.
 * What has been read is handed to [save] after each week, so a break loses at most one week.
 */
class FitifyHistoryImporter(
    screen: FitifyScreen,
    dayFirst: Boolean,
    private val today: LocalDate,
    private val until: LocalDate,
    /** False when it should stop (the 5-minute test is over). */
    private val goOn: () -> Boolean,
    private val onProgress: (String) -> Unit,
    private val save: suspend (workouts: List<FitifyWorkout>, muscles: Map<String, Muscles>, progress: FitifyProgress) -> Unit
) : FitifyWalk(screen, dayFirst) {
    data class Result(val workouts: Int, val exercises: Int, val finished: Boolean, val reached: LocalDate?, val weeksFailed: Int)

    private class TimeUp : Exception()

    private val zone = ZoneId.systemDefault()
    private val histories = LinkedHashMap<String, List<DatedSets>>()
    private val readOn = HashMap<String, String>()
    private val muscles = LinkedHashMap<String, Muscles>()
    private val names = mutableSetOf<String>()
    private var at = 0 // weeks back on the Stats chart
    private var saved = 0
    private var readNow = 0
    /** Weeks brought in by this run, and those it could not read; for the run log. */
    var weeksRead = 0
        private set
    var weeksFailed = 0
        private set
    val exercisesRead get() = readNow
    private var swiped = false
    private var nothingOlder = false
    private var reached: LocalDate? = null

    private fun weekEnd(k: Int) = today.minusDays(7L * k)
    private fun weekStart(k: Int) = weekEnd(k).minusDays(6)
    private fun dayOf(card: FitifyCard) = Instant.ofEpochMilli(card.start).atZone(zone).toLocalDate()

    suspend fun run(known: List<FitifyWorkout>, before: FitifyProgress): Result {
        histories += before.histories; readOn += before.readOn
        names += known.map { it.name }
        val have = known.filter { it.exercises.size >= it.expectedExercises }.map { it.key }.toMutableSet()
        reached = before.reached?.let(LocalDate::parse)
        var gap = false; var failedInARow = 0
        fun result(finished: Boolean) = Result(saved, readNow, finished, reached, weeksFailed)
        onProgress("Opening Fitify")
        openStats(); settle(); at = shownWeek() ?: 0
        var k = 0
        while (!weekEnd(k).isBefore(until)) {
            if (!goOn()) return result(false)
            // Done before the break: pass it by.
            if (reached?.let { !weekStart(k).isBefore(it) } == true) { k++; continue }
            onProgress("${weekEnd(k).month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }} ${weekEnd(k).year}, $saved workouts, ${histories.size} exercises")
            val ok = tryTwice { readWeek(k, have) }
            if (nothingOlder) break
            if (ok == false) return result(false) // time is over
            if (ok == null) {
                weeksFailed++; gap = true
                if (++failedInARow >= 3) throw FitifyImportException("Fitify's screens could not be read for three weeks in a row, around ${weekEnd(k)}. $lastProblem")
            } else {
                failedInARow = 0; weeksRead++
                if (!gap) reached = weekStart(k)
            }
            save(emptyList(), emptyMap(), progress())
            k++
        }
        return result(true)
    }

    private fun progress() = FitifyProgress(reached?.toString(), histories.toMap(), readOn.toMap())
    private var lastProblem = ""

    /** Fitify is opened afresh after a problem, and the week tried once more; null when that fails too. */
    private suspend fun tryTwice(week: suspend () -> Boolean): Boolean? {
        repeat(2) {
            try { return week() } catch (e: TimeUp) { return false } catch (e: FitifyImportException) { lastProblem = e.message.orEmpty(); openStats(); settle(); at = shownWeek() ?: 0 }
        }
        return null
    }

    /** True when the week is in, false when the time ran out in it. */
    private suspend fun readWeek(k: Int, have: MutableSet<String>): Boolean {
        if (!goTo(k)) { if (nothingOlder) return true; throw FitifyImportException("The swipe to the week of ${weekEnd(k)} didn't work. The chart says: ${workoutsPart().take(4).joinToString()}.") }
        if ("No data" in workoutsPart()) return true
        screen.tap("Workouts")
        if (!poll(SHORT_MS * 3) { visibleCards().isNotEmpty() }) {
            if (!onStats()) backTo("Stats") { onStats() }
            return true // a week without workouts
        }
        settle()
        // The list names its week; it is the last word on where we are.
        weekOf(screen.texts())?.let { if (it != k) throw FitifyImportException("Fitify shows another week than ${weekEnd(k)}.") }
        val cards = LinkedHashMap<String, FitifyCard>()
        do { visibleCards().forEach { cards[it.dateText + it.name] = it } } while (scrollAndSettle(forward = true))
        val all = cards.values.sortedByDescending { it.start }
        names += all.map { it.name }
        val done = mutableListOf<FitifyWorkout>()
        try {
            for (card in all) {
                if ("${card.start}|${card.name}" in have) continue
                if (!goOn()) return false
                openCard(card)
                val twins = all.filter { it.name == card.name && dayOf(it) == dayOf(card) }
                val w = readWorkout(card, twins.indexOf(card), twins.size)
                done += w; have += w.key
                backTo("the workout list") { visibleCards().isNotEmpty() }
            }
        } finally {
            // Also when something stopped it half way: what has been read is kept.
            saved += done.size
            withContext(NonCancellable) { save(done, muscles.toMap(), progress()) }
        }
        backTo("Stats") { onStats() }
        settle(); shownWeek()?.let { at = it }
        return true
    }

    private suspend fun readWorkout(card: FitifyCard, position: Int, twins: Int): FitifyWorkout {
        settle()
        val day = dayOf(card).toString()
        val expected = screen.texts().let { t -> t.getOrNull(t.indexOf("EXERCISES") + 1)?.toIntOrNull() } ?: 0
        val found = LinkedHashSet<String>()
        while (true) {
            val here = screen.textsById(ID_EXERCISE)
            val new = here.firstOrNull { it !in histories || (readOn[it] ?: "") <= day && readOn[it] != today.toString() }
            if (new != null) { readExercise(new, card.name); continue } // then look at the same place again
            found += here
            if (!scrollAndSettle(forward = true)) break
        }
        val exercises = found.map { name ->
            val mine = histories[name].orEmpty().filter { it.day == day && it.workout == card.name }
            if (mine.size == twins) FitifyExercise(name, mine[position].sets) else FitifyExercise(name, setsRead = false)
        }
        return FitifyWorkout(card.start, card.name, card.minutes, card.calories, exercises, expected, tries = 3)
    }

    /** Opens an exercise for the first time: all its history, then its muscles. */
    private suspend fun readExercise(name: String, workout: String) {
        if (!goOn()) throw TimeUp()
        screen.tap(name, ID_EXERCISE)
        waitFor("Couldn't open $name in Fitify.", OPEN_MS) { onInstructions(name) }
        histories[name] = if (poll(SHORT_MS) { screen.hasId(ID_HISTORY_CARD) }) {
            screen.tapId(ID_HISTORY_CARD)
            val opened = poll(OPEN_MS) { screen.texts().let { FitifyParser.HISTORY_TITLE in it && name in it && FitifyParser.historyDates(it).isNotEmpty() } }
            if (!opened) throw FitifyImportException("The history of $name didn't open in Fitify.")
            val all = wholeHistory()
            backTo(name) { onInstructions(name) }
            all
        } else emptyList()
        readOn[name] = today.toString(); readNow++
        for (page in 1..4) if (!scrollAndSettle(forward = true)) break
        screen.muscles()?.let { muscles[name] = it }
        backTo(workout) { !screen.hasId(ID_CATEGORY) && name in screen.textsById(ID_EXERCISE) }
        settle()
    }

    private suspend fun wholeHistory(): List<DatedSets> {
        var all = emptyList<HistoryEntry>()
        for (page in 0 until MAX_HISTORY_PAGES) {
            settle()
            val texts = screen.texts()
            all = join(all, FitifyParser.history(texts, names))
            if (all.isNotEmpty() && dated(all, today).last().day < until.toString()) break
            // The last block is usually cut by the edge: bring just that one in, so none falls between two pages.
            val cut = texts.lastOrNull { FitifyParser.historyDates(listOf(it)).isNotEmpty() }
            val whole = cut != null && FitifyParser.history(texts.drop(texts.lastIndexOf(cut)), names).isNotEmpty()
            if (!whole && cut != null && screen.reveal(cut) && poll(SHORT_MS) { screen.texts() != texts }) continue
            if (!scrollAndSettle(forward = true)) break
        }
        return dated(all, today)
    }

    // ---- the Stats chart ----

    private fun workoutsPart(): List<String> = screen.texts().let { t ->
        val from = t.indexOf("Workouts"); val to = t.indexOf("Steps").takeIf { it > from } ?: t.size
        if (from < 0) emptyList() else t.subList(from, to)
    }

    private fun shownWeek(): Int? = workoutsPart().let { weekOf(it) ?: if ("Last 7 days" in it) 0 else null }

    private fun weekOf(texts: List<String>): Int? = texts.firstNotNullOfOrNull(FitifyParser::rangeEnd)?.let { (d, m, y) ->
        val near = weekEnd(at)
        val end = (if (y != null) listOf(y) else listOf(near.year - 1, near.year, near.year + 1))
            .mapNotNull { runCatching { LocalDate.of(it, m + 1, d) }.getOrNull() }.minByOrNull { abs(ChronoUnit.DAYS.between(it, near)) } ?: return null
        (ChronoUnit.DAYS.between(end, today) / 7.0).roundToInt()
    }

    private suspend fun goTo(k: Int): Boolean {
        if (at > k) { openStats(); settle(); at = shownWeek() ?: 0 }
        var misses = 0
        while (at < k) {
            if (!goOn()) throw TimeUp()
            val before = workoutsPart()
            val moved = screen.olderWeek() && poll(SHORT_MS * 2) { workoutsPart().let { it.isNotEmpty() && it != before } }
            if (moved) { settle(); at = weekOf(workoutsPart()) ?: (at + 1); misses = 0; swiped = true }
            else if (++misses >= 3) { nothingOlder = swiped; return false } // it moved before, so this is where Fitify's record begins
        }
        return at == k
    }

    companion object {
        private const val MAX_HISTORY_PAGES = 500

        /** Adds a page to what was read; the two overlap by the blocks that were on both. */
        internal fun join(all: List<HistoryEntry>, page: List<HistoryEntry>): List<HistoryEntry> {
            val same = (minOf(all.size, page.size) downTo 1).firstOrNull { all.takeLast(it) == page.take(it) } ?: 0
            return all + page.drop(same)
        }

        /** Fitify leaves the year out; the blocks are newest first, so a later day than the one before it is a year earlier. */
        internal fun dated(entries: List<HistoryEntry>, today: LocalDate): List<DatedSets> {
            var last = today
            return entries.mapNotNull { e ->
                var day = runCatching { LocalDate.of(e.year ?: last.year, e.month + 1, e.day) }.getOrNull() ?: runCatching { LocalDate.of(last.year - 1, e.month + 1, e.day) }.getOrNull() ?: return@mapNotNull null
                if (e.year == null && day.isAfter(last)) day = runCatching { LocalDate.of(last.year - 1, e.month + 1, e.day) }.getOrNull() ?: return@mapNotNull null
                last = day
                DatedSets(day.toString(), e.workout, e.sets)
            }
        }
    }
}
