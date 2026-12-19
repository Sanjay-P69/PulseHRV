package com.pulsehrv.app.mobile.fitify

import kotlinx.coroutines.delay
import java.util.Calendar

/** What the importer can see and do on Fitify's current screen. Implemented by [FitifyImportService]. */
interface FitifyScreen {
    /** Visible texts in reading order, cleaned; empty while Fitify is not in front. */
    fun texts(): List<String>
    /** Texts of the views with this id (the part after "id/"). */
    fun textsById(id: String): List<String>
    fun hasId(id: String): Boolean
    /** Taps the element showing exactly [text] (or its tappable parent); with [id], only views with that id count. */
    fun tap(text: String, id: String? = null): Boolean
    fun tapId(id: String): Boolean
    fun scroll(forward: Boolean): Boolean
    /** Scrolls just enough to show the whole block that contains [text]. */
    fun reveal(text: String): Boolean
    fun back()
    fun openStats()
}

/** Why an import ended early, in words for the owner. */
class FitifyImportException(message: String) : Exception(message)

/**
 * Walks Fitify's own screens: Stats > Workouts > each new workout > each exercise > Exercise History.
 * It only opens screens, scrolls and goes back. It never touches Fitify's rating, share or menu buttons.
 */
class FitifyImporter(
    private val screen: FitifyScreen,
    private val dayFirst: Boolean,
    private val onProgress: (workout: String, done: Int, total: Int) -> Unit
) {
    /** Imports workouts not in [known] yet, oldest first, handing each finished one to [save]. Returns how many. */
    suspend fun run(known: List<FitifyWorkout>, save: (FitifyWorkout) -> Unit): Int {
        onProgress("Opening Fitify", 0, 0)
        screen.openStats()
        waitFor("Fitify's Stats screen didn't open. Open Fitify once, check you are signed in, then try again.", OPEN_MS) {
            screen.texts().let { "Stats" in it && "Workouts" in it }
        }
        screen.tap("Workouts")
        waitFor("Fitify's workout list didn't open.", OPEN_MS) { visibleCards().isNotEmpty() }

        val all = collectCards(known)
        val todo = newCards(all, known)
        todo.forEach { card ->
            openCard(card)
            val sameDay = all.filter { it.name == card.name && dayOf(it.start) == dayOf(card.start) }
            val before = known.firstOrNull { it.start == card.start && it.name == card.name }
            save(readWorkout(card, position = sameDay.indexOf(card), twins = sameDay.size, triesBefore = before?.tries ?: 0))
            backTo("the workout list") { visibleCards().isNotEmpty() }
        }
        return todo.size
    }

    private fun visibleCards() = FitifyParser.cards(screen.texts(), dayFirst)

    private suspend fun collectCards(known: List<FitifyWorkout>): List<FitifyCard> {
        val found = LinkedHashMap<String, FitifyCard>()
        repeat(MAX_LIST_PAGES) {
            visibleCards().forEach { found[it.dateText + it.name] = it }
            val cutoff = cutoff(found.values, known)
            if (found.values.any { it.start < cutoff } || !scrollAndSettle(forward = true)) return found.values.sortedByDescending { it.start }
        }
        return found.values.sortedByDescending { it.start }
    }

    private suspend fun openCard(card: FitifyCard) {
        for (forward in listOf(false, true)) {
            repeat(MAX_LIST_PAGES + 1) {
                if (card in visibleCards()) {
                    screen.tap(card.dateText)
                    waitFor("Couldn't open ${card.name} in Fitify.", OPEN_MS) { card.name in screen.textsById(ID_WORKOUT) }
                    return
                }
                if (!scrollAndSettle(forward)) return@repeat
            }
        }
        throw FitifyImportException("Couldn't find ${card.name} in Fitify's list again.")
    }

    private suspend fun readWorkout(card: FitifyCard, position: Int, twins: Int, triesBefore: Int): FitifyWorkout {
        settle()
        val expected = screen.texts().let { t -> t.getOrNull(t.indexOf("EXERCISES") + 1)?.toIntOrNull() } ?: 0
        val done = LinkedHashMap<String, FitifyExercise>()
        onProgress(card.name, 0, expected)
        repeat(2) { pass ->
            // Fewer than Fitify counts: go back to the top and look once more.
            if (pass > 0) { if (done.size >= expected) return@repeat; repeat(MAX_LIST_PAGES) { if (!scrollAndSettle(forward = false)) return@repeat } }
            while (true) {
                val next = screen.textsById(ID_EXERCISE).firstOrNull { it !in done }
                if (next != null) {
                    done[next] = readExercise(next, card, position, twins)
                    onProgress(card.name, done.size, expected)
                } else if (!scrollAndSettle(forward = true)) break
            }
        }
        return FitifyWorkout(card.start, card.name, card.minutes, card.calories, done.values.toList(), expected, tries = triesBefore + 1)
    }

    private suspend fun readExercise(name: String, card: FitifyCard, position: Int, twins: Int): FitifyExercise {
        screen.tap(name, ID_EXERCISE)
        waitFor("Couldn't open $name in Fitify.", OPEN_MS) { onInstructions(name) }
        val hasHistory = poll(SHORT_MS) { screen.hasId(ID_HISTORY_CARD) }
        val sets = if (hasHistory) {
            screen.tapId(ID_HISTORY_CARD)
            val opened = poll(OPEN_MS) { screen.texts().let { FitifyParser.HISTORY_TITLE in it && name in it && FitifyParser.historyDates(it).isNotEmpty() } }
            val found = if (opened) findSets(card, position, twins) else null
            backTo(name) { onInstructions(name) }
            found
        } else null
        // The exercise's own page also shows its name under the same id, so its category must be gone first;
        // without this the page being left was taken for the list, and the workout ended early (2 of 7).
        backTo(card.name) { !screen.hasId(ID_CATEGORY) && name in screen.textsById(ID_EXERCISE) }
        settle()
        return FitifyExercise(name, sets.orEmpty(), setsRead = sets != null)
    }

    private fun onInstructions(name: String) = screen.hasId(ID_CATEGORY) && name in screen.textsById(ID_EXERCISE)

    /**
     * This workout's sets in the open history. History shows only the day, so when the same workout was done
     * twice that day ([twins]) the blocks are matched by order, and only if their number agrees.
     */
    private suspend fun findSets(card: FitifyCard, position: Int, twins: Int): List<FitifySet>? {
        val target = Calendar.getInstance().apply { timeInMillis = card.start }.let { it.get(Calendar.DAY_OF_MONTH) to it.get(Calendar.MONTH) }
        repeat(MAX_HISTORY_PAGES) {
            settle()
            val texts = screen.texts()
            val dates = FitifyParser.historyDates(texts)
            val blocks = FitifyParser.history(texts, card.name).filter { (it.day to it.month) == target }
            val mine = blocks.filter { it.workout == card.name }
            if (mine.size == twins) return mine[position].sets
            // Every block of that day is fully on screen, and none (or too few) is this workout.
            val dayFinished = target in dates && dates.last() != target && blocks.size == dates.count { it == target }
            if (dayFinished) return null
            val cut = texts.lastOrNull { FitifyParser.historyDates(listOf(it)) == listOf(target) }
            if (cut == null || !screen.reveal(cut)) if (!scrollAndSettle(forward = true)) return null
        }
        return null
    }

    private suspend fun backTo(what: String, arrived: () -> Boolean) {
        screen.back()
        waitFor("Lost the way back to $what in Fitify.", OPEN_MS, arrived)
    }

    /** True when the screen moved. */
    private suspend fun scrollAndSettle(forward: Boolean): Boolean {
        val before = screen.texts()
        if (!screen.scroll(forward)) return false
        poll(SHORT_MS) { screen.texts() != before }
        settle()
        return screen.texts() != before
    }

    /** Waits until two looks in a row agree, so a moving list is never read. */
    private suspend fun settle() {
        var last = screen.texts()
        repeat(SETTLE_LOOKS) {
            delay(POLL_MS)
            val now = screen.texts()
            if (now == last && now.isNotEmpty()) return
            last = now
        }
    }

    private suspend fun poll(timeoutMs: Long, condition: () -> Boolean): Boolean {
        var waited = 0L
        while (!condition()) {
            if (waited >= timeoutMs) return false
            delay(POLL_MS); waited += POLL_MS
        }
        return true
    }

    private suspend fun waitFor(problem: String, timeoutMs: Long, condition: () -> Boolean) {
        if (!poll(timeoutMs, condition)) throw FitifyImportException(problem)
    }

    companion object {
        private const val ID_WORKOUT = "txtWorkout"
        private const val ID_EXERCISE = "txtExerciseName"
        private const val ID_CATEGORY = "txtExerciseCategory"
        private const val ID_HISTORY_CARD = "exerciseHistoryCard"
        private const val POLL_MS = 100L
        private const val SHORT_MS = 1_500L
        private const val OPEN_MS = 10_000L
        private const val SETTLE_LOOKS = 15
        private const val MAX_LIST_PAGES = 4
        private const val MAX_HISTORY_PAGES = 6

        private fun dayOf(ms: Long): Long = Calendar.getInstance().apply {
            timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        /** First import: the latest workout day. Later: everything since the last imported day, or since a workout that was cut short. */
        private fun cutoff(cards: Collection<FitifyCard>, known: List<FitifyWorkout>): Long =
            dayOf(minOf(known.maxOfOrNull { it.start } ?: cards.maxOfOrNull { it.start } ?: 0L, known.filter { it.readAgain }.minOfOrNull { it.start } ?: Long.MAX_VALUE))

        /** Workouts to read, oldest first, so an interrupted import never leaves a gap behind it. */
        fun newCards(cards: List<FitifyCard>, known: List<FitifyWorkout>): List<FitifyCard> {
            val from = cutoff(cards, known)
            return cards.filter { c -> c.start >= from && known.none { it.start == c.start && it.name == c.name && !it.readAgain } }.sortedBy { it.start }
        }
    }
}
