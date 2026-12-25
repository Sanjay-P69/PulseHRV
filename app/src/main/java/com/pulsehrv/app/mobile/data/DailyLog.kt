package com.pulsehrv.app.mobile.data

import android.content.Context
import android.util.AtomicFile
import com.google.gson.Gson
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * One record a day: what the user says (how the morning felt, how hard the exercise was) beside what was measured.
 * Kept so that patterns can be looked for after about 8 weeks. It stays on the phone and in the user's own backup.
 */
data class DayEntry(
    /** yyyy-MM-dd, local. */
    val date: String,
    /** 1 low, 2 okay, 3 good. */
    val feel: Int? = null,
    /** 0 rest day, else 1 very easy … 5 very hard. */
    val effort: Int? = null,
    val sleepScore: Int? = null,
    val sleepMin: Long? = null,
    val restingHr: Int? = null,
    val morningHrv: Int? = null,
    val exerciseMin: Long? = null,
    val breathingMin: Int? = null,
    /** What was different that day, as tapped (see [DayNotes]); null = not answered. */
    val notes: List<String>? = null,
    /** The user's own answer to "fell asleep late" for the night after this day; null = as the sleep record says. */
    val asleepLate: Boolean? = null,
    /** What "Ready for exercise?" said that morning: 0 easy, 1 normal, 2 hard. */
    val ready: Int? = null
) {
    /** [other]'s values where it has them; an empty one never erases what is known. */
    fun filledWith(other: DayEntry) = copy(
        feel = other.feel ?: feel, effort = other.effort ?: effort, sleepScore = other.sleepScore ?: sleepScore,
        sleepMin = other.sleepMin ?: sleepMin, restingHr = other.restingHr ?: restingHr, morningHrv = other.morningHrv ?: morningHrv,
        exerciseMin = other.exerciseMin ?: exerciseMin, breathingMin = other.breathingMin ?: breathingMin,
        notes = other.notes ?: notes, asleepLate = other.asleepLate ?: asleepLate, ready = other.ready ?: ready
    )
}

/** The notes a day can carry. Own ones are kept by simply having been used. */
object DayNotes {
    const val LATE_DINNER = "Late dinner"
    /** Not in [DayEntry.notes]: it comes from the sleep record unless the user says otherwise. */
    const val ASLEEP_LATE = "Fell asleep late"
    const val UNWELL = "Unwell"
    val presets = listOf(LATE_DINNER, ASLEEP_LATE, "Tea", "Coffee", "Travel", UNWELL, "Stressful day", "Fasting", "Guests at home")

    /** The user's own notes, newest first. */
    fun own(log: DailyData): List<String> = log.days.asReversed().flatMap { it.notes.orEmpty() }.distinct().filterNot { it in presets }

    fun toggled(notes: List<String>?, note: String): List<String> = notes.orEmpty().let { if (note in it) it - note else it + note }

    /** An own note as it is kept: trimmed, short, and never a second spelling of one that exists. */
    fun clean(text: String, known: List<String>): String? {
        val t = text.trim().replace(Regex("\\s+"), " ").take(24).trim().ifEmpty { return null }
        return known.firstOrNull { it.equals(t, ignoreCase = true) } ?: t.replaceFirstChar { it.uppercase() }
    }
}

data class DailyData(val days: List<DayEntry> = emptyList()) {
    fun day(date: String) = days.firstOrNull { it.date == date } ?: DayEntry(date)
    fun put(e: DayEntry) = DailyData((days.filterNot { it.date == e.date } + e).sortedBy { it.date })
    /** A measured value joins the day's record. */
    fun fill(e: DayEntry) = put(day(e.date).filledWith(e))

    /** Restore: merge keeps every day, this phone's answers winning; replace takes the backup as it is. */
    fun mergedWith(other: DailyData, merge: Boolean): DailyData = if (!merge) other else days.fold(other) { all, e -> all.fill(e) }

    fun toJson(): String = gson.toJson(this)

    companion object {
        private val gson = Gson()

        /** Null when the text is damaged, which must never be mistaken for an empty record. */
        @Suppress("SENSELESS_COMPARISON") // Gson leaves missing fields null
        fun parse(json: String): DailyData? {
            val d = runCatching { gson.fromJson(json, DailyData::class.java) }.getOrNull() ?: return null
            return if (d.days == null) null else DailyData(d.days.filter { it != null && it.date != null })
        }

        /** Minutes exercised: workouts from both sources, time they share counted once. [spans] are start to end. */
        fun exerciseMinutes(spans: List<Pair<Long, Long>>): Long {
            var total = 0L; var until = Long.MIN_VALUE
            spans.sortedBy { it.first }.forEach { (a, b) ->
                if (b > until) { total += b - maxOf(a, until); until = b }
            }
            return total / 60_000L
        }
    }
}

object DailyLog {
    private val state = MutableStateFlow<DailyData?>(null)
    private val shown = MutableStateFlow(DailyData())

    fun today(): String = LocalDate.now().toString()

    private fun file(context: Context) = AtomicFile(File(context.applicationContext.filesDir, "daily_log.json"))

    fun data(context: Context): StateFlow<DailyData> { read(context); return shown }

    @Synchronized
    fun read(context: Context): DailyData = state.value ?: load(context).also { state.value = it; shown.value = it }

    private fun load(context: Context): DailyData {
        val text = runCatching { file(context).readFully().decodeToString() }
        val missing = text.exceptionOrNull() is java.io.FileNotFoundException
        val data = text.getOrNull()?.let(DailyData::parse)
        // A damaged record is set aside before anything new is written over it.
        if (data == null && !missing) runCatching {
            val f = java.io.File(context.applicationContext.filesDir, "daily_log.json")
            f.copyTo(java.io.File(f.parentFile, "daily_log.bad.json"), overwrite = true)
        }
        return data ?: DailyData()
    }

    @Synchronized
    fun change(context: Context, how: (DailyData) -> DailyData) {
        val before = read(context)
        val next = how(before)
        if (next == before) return
        val f = file(context)
        val out = f.startWrite()
        try { out.write(next.toJson().toByteArray()); f.finishWrite(out) } catch (e: Exception) { f.failWrite(out); throw e }
        state.value = next; shown.value = next
    }

    fun importJson(context: Context, json: String, merge: Boolean) {
        val other = DailyData.parse(json) ?: return
        change(context) { it.mergedWith(other, merge) }
    }
}
