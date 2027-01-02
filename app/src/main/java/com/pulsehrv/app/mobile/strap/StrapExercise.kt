package com.pulsehrv.app.mobile.strap

import android.content.Context
import android.util.AtomicFile
import com.google.gson.Gson
import java.io.File

/** An exercise recorded with the chest strap: heart rate as [seconds from the start, bpm]. */
data class StrapExercise(
    val start: Long,
    val end: Long,
    val samples: List<List<Int>>,
    /** Heart-rate drop in the minute after finishing; null when it was not measured. */
    val recovery: Int? = null
) {
    val times: List<Pair<Long, Int>> get() = samples.map { start + it[0] * 1000L to it[1] }

    companion object {
        private const val NEAR_MS = 10_000L

        /** [shared] heart rate with the strap's put in its place wherever the strap recorded. */
        fun overlay(shared: List<Pair<Long, Int>>, mine: List<StrapExercise>, from: Long, to: Long): List<Pair<Long, Int>> {
            val here = mine.filter { it.end >= from && it.start <= to && it.samples.isNotEmpty() }
            if (here.isEmpty()) return shared
            return lay(shared, here.flatMap { it.times }.sortedBy { it.first }, from, to)
        }

        /** The same for strap figures already in time order. */
        fun lay(shared: List<Pair<Long, Int>>, strap: List<Pair<Long, Int>>, from: Long, to: Long): List<Pair<Long, Int>> {
            if (strap.isEmpty()) return shared.filter { it.first in from..to }
            val covered = covered(strap)
            // Only where the strap really recorded; a gap in it keeps the watch's numbers.
            return (shared.filter { it.first in from..to && !covered(it.first) } + strap.filter { it.first in from..to }).sortedBy { it.first }
        }

        /** Whether the strap (figures in time order) was heard at a moment. */
        fun covered(strap: List<Pair<Long, Int>>): (Long) -> Boolean {
            val at = LongArray(strap.size) { strap[it].first }
            return { t ->
                val i = at.binarySearch(t).let { if (it < 0) -it - 1 else it }
                (i < at.size && at[i] - t <= NEAR_MS) || (i > 0 && t - at[i - 1] <= NEAR_MS)
            }
        }

        fun parse(json: String?): List<StrapExercise>? = if (json == null) emptyList() else
            runCatching { Gson().fromJson(json, Array<StrapExercise>::class.java)?.toList() }.getOrNull()
        fun toJson(all: List<StrapExercise>): String = Gson().toJson(all)

        /** One per start; the longer of two of the same is kept. */
        fun merged(a: List<StrapExercise>, b: List<StrapExercise>) =
            (a + b).groupBy { it.start }.map { (_, same) -> same.maxByOrNull { it.end }!! }.sortedBy { it.start }
    }
}

/** The recordings on this phone, one file. */
object StrapExercises {
    private var cache: List<StrapExercise>? = null
    private fun file(c: Context) = File(c.filesDir, "strap_exercise.json")

    @Synchronized
    fun read(context: Context): List<StrapExercise> = cache ?: run {
        val text = runCatching { AtomicFile(file(context)).readFully().decodeToString() }.getOrNull()
        val all = StrapExercise.parse(text)
        // A damaged file is set aside, never written over.
        if (all == null) file(context).renameTo(File(context.filesDir, "strap_exercise.bad.json"))
        (all ?: emptyList()).also { cache = it }
    }

    @Synchronized
    private fun write(context: Context, all: List<StrapExercise>) {
        cache = all
        val f = AtomicFile(file(context))
        var out: java.io.FileOutputStream? = null
        try {
            out = f.startWrite(); out.write(StrapExercise.toJson(all).toByteArray()); f.finishWrite(out)
        } catch (e: Exception) { out?.let(f::failWrite) }
    }

    /** Adds or replaces the recording that began at the same moment. */
    @Synchronized
    fun save(context: Context, e: StrapExercise) {
        val old = read(context).firstOrNull { it.start == e.start }
        // A late part-save must not undo the finished one.
        if (old != null && (old.end > e.end || (old.recovery != null && e.recovery == null))) return
        write(context, (read(context).filterNot { it.start == e.start } + e).sortedBy { it.start })
        com.pulsehrv.app.mobile.data.Received.note(context, com.pulsehrv.app.mobile.data.Received.STRAP)
    }

    @Synchronized
    fun importJson(context: Context, json: String, merge: Boolean) {
        val theirs = StrapExercise.parse(json) ?: return
        write(context, if (merge) StrapExercise.merged(read(context), theirs) else theirs)
    }
}
