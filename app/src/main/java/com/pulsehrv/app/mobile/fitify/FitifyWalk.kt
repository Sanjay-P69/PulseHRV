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
    /** On Stats: the Workouts chart one week back (a finger drawn from left to right). */
    fun olderWeek(): Boolean = false
    /** On an exercise's page, at its end: the muscles on Fitify's body picture; null when there is none. */
    suspend fun muscles(): Muscles? = null
}

/** Why an import ended early, in words for the owner. */
class FitifyImportException(message: String) : Exception(message)

/** The steps both imports share: opening Stats, a workout and an exercise, waiting for a screen, and coming back. */
abstract class FitifyWalk(protected val screen: FitifyScreen, protected val dayFirst: Boolean) {

    protected suspend fun openStats() {
        screen.openStats()
        waitFor("Fitify's Stats screen didn't open. Open Fitify once, check you are signed in, then try again.", OPEN_MS) { onStats() }
    }

    protected fun onStats() = screen.texts().let { "Stats" in it && "Workouts" in it }

    protected fun visibleCards() = FitifyParser.cards(screen.texts(), dayFirst)

    protected suspend fun openCard(card: FitifyCard) {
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

    protected fun onInstructions(name: String) = screen.hasId(ID_CATEGORY) && name in screen.textsById(ID_EXERCISE)

    protected suspend fun backTo(what: String, arrived: () -> Boolean) {
        screen.back()
        waitFor("Lost the way back to $what in Fitify.", OPEN_MS, arrived)
    }

    /** True when the screen moved. */
    protected suspend fun scrollAndSettle(forward: Boolean): Boolean {
        val before = screen.texts()
        if (!screen.scroll(forward)) return false
        poll(SHORT_MS) { screen.texts() != before }
        settle()
        return screen.texts() != before
    }

    /** Waits until two looks in a row agree, so a moving list is never read. */
    protected suspend fun settle() {
        var last = screen.texts()
        repeat(SETTLE_LOOKS) {
            delay(POLL_MS)
            val now = screen.texts()
            if (now == last && now.isNotEmpty()) return
            last = now
        }
    }

    protected suspend fun poll(timeoutMs: Long, condition: () -> Boolean): Boolean {
        var waited = 0L
        while (!condition()) {
            if (waited >= timeoutMs) return false
            delay(POLL_MS); waited += POLL_MS
        }
        return true
    }

    protected suspend fun waitFor(problem: String, timeoutMs: Long, condition: () -> Boolean) {
        if (!poll(timeoutMs, condition)) throw FitifyImportException(problem)
    }

    companion object {
        internal const val ID_WORKOUT = "txtWorkout"
        internal const val ID_EXERCISE = "txtExerciseName"
        internal const val ID_CATEGORY = "txtExerciseCategory"
        internal const val ID_HISTORY_CARD = "exerciseHistoryCard"
        internal const val POLL_MS = 100L
        internal const val SHORT_MS = 1_500L
        internal const val OPEN_MS = 10_000L
        internal const val SETTLE_LOOKS = 15
        internal const val MAX_LIST_PAGES = 4

        internal fun dayOf(ms: Long): Long = Calendar.getInstance().apply {
            timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
