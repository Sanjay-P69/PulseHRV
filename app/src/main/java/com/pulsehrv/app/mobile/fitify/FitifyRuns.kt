package com.pulsehrv.app.mobile.fitify

import android.content.Context
import android.util.AtomicFile
import com.google.gson.Gson
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * One run of the long import. It is written when the run starts and again after every week, so a run that
 * Android cuts off still tells how far it got: it is the one without an [outcome].
 */
data class FitifyRun(
    val started: Long,
    val ended: Long? = null,
    val lastSaved: Long? = null,
    val testMinutes: Int? = null,
    val outcome: String? = null,
    /** Plain words for why it ended. */
    val why: String? = null,
    val weeks: Int = 0,
    val weeksFailed: Int = 0,
    val workouts: Int = 0,
    val exercises: Int = 0
) {
    companion object {
        const val FINISHED = "finished"
        const val TIME_UP = "time up"
        const val STOPPED = "stopped"
        const val PROBLEM = "problem"
    }
}

/** The run log as text, and what Settings says about it. No Android, so it is unit tested. */
object FitifyRuns {
    private const val KEPT = 30

    /** Newest first; a run already in the log (same start) is replaced. */
    fun put(runs: List<FitifyRun>, run: FitifyRun): List<FitifyRun> =
        (runs.filter { it.started != run.started } + run).sortedByDescending { it.started }.take(KEPT)

    fun toJson(runs: List<FitifyRun>): String = Gson().toJson(runs)

    fun fromJson(json: String?): List<FitifyRun> =
        json?.let { runCatching { Gson().fromJson(it, Array<FitifyRun>::class.java)?.toList() }.getOrNull() } ?: emptyList()

    /** [reached]: every week from today back to this day is in. */
    fun progressLine(reached: String?, runs: List<FitifyRun>, today: LocalDate): String? {
        val first = LocalDate.of(FitifyHistoryStore.FIRST_YEAR, 1, 1)
        if (runs.any { it.outcome == FitifyRun.FINISHED && it.weeksFailed == 0 }) return "All of your Fitify record since ${first.year} is in."
        val back = reached?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        val share = (ChronoUnit.DAYS.between(back, today) * 100.0 / ChronoUnit.DAYS.between(first, today)).roundToInt().coerceIn(0, 100)
        val month = back.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))
        return "Read back to $month, about $share % of ${first.year} to today."
    }

    /** A heading and the details of one run. */
    fun describe(run: FitifyRun, running: Boolean): Pair<String, String> {
        val title = time(run.started) + (run.testMinutes?.let { " · $it-minute test" } ?: "")
        val how = when {
            run.outcome != null -> "${run.why.orEmpty()} Ended ${time(run.ended ?: run.started)}."
            running -> "Running now."
            else -> "Cut off: Android or the phone stopped it. Last saved ${time(run.lastSaved ?: run.started)}."
        }
        val missed = if (run.weeksFailed > 0) " ${count(run.weeksFailed, "week")} could not be read." else ""
        return title to "$how ${count(run.weeks, "week")}, ${count(run.workouts, "workout")}, ${count(run.exercises, "exercise")} read.$missed"
    }

    private fun count(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"

    private fun time(at: Long) = SimpleDateFormat("d MMM, h:mm a", Locale.ENGLISH).format(Date(at)).replace("AM", "am").replace("PM", "pm")
}

/** The log's file on this phone. */
class FitifyRunStore(context: Context) {
    private val file = AtomicFile(File(context.applicationContext.filesDir, "fitify_runs.json"))

    fun read(): List<FitifyRun> = synchronized(lock) { FitifyRuns.fromJson(runCatching { file.readFully().decodeToString() }.getOrNull()) }

    /** A log that can't be written must not stop the import itself. */
    fun save(run: FitifyRun) = synchronized(lock) {
        runCatching {
            val next = FitifyRuns.toJson(FitifyRuns.put(read(), run))
            val out = file.startWrite()
            try { out.write(next.toByteArray()); file.finishWrite(out) } catch (e: java.io.IOException) { file.failWrite(out) }
        }
        Unit
    }

    companion object { private val lock = Any() }
}
