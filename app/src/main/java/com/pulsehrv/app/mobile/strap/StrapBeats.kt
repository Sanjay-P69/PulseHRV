package com.pulsehrv.app.mobile.strap

import android.content.Context
import com.google.gson.Gson
import com.pulsehrv.app.IbiArtifactFilter
import com.pulsehrv.app.RawIbi
import java.io.File
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Every beat of one strap session: [beats] as [running number, interval in ms, seconds from the start]; a skipped number means beats were lost. */
data class StrapSession(val start: Long, val end: Long, val kind: String, val beats: List<List<Int>>) {
    data class Figures(val beats: Int, val average: Int, val lowest: Int, val highest: Int, val rmssd: Int?, val sdnn: Int?, val unusablePct: Int)

    val raw: List<RawIbi> get() = beats.map { RawIbi(it[0], it[1]) }

    /** The part recorded between [from] and [to]; older files without times are placed by adding up the intervals. */
    fun between(from: Long, to: Long): StrapSession {
        var ms = 0L
        val part = beats.filter { b -> ms += b[1]; val at = start + (b.getOrNull(2)?.times(1000L) ?: ms); at in from..to }
        return copy(start = maxOf(start, from), end = minOf(end, to), beats = part)
    }

    /** HRV for a long stretch such as a night: the middle value of its five-minute pieces. */
    fun nightHrv(): Int? = beats.chunked(300).mapNotNull { if (it.size < 100) null else copy(beats = it).figures()?.rmssd }
        .sorted().let { it.getOrNull(it.size / 2) }

    /** Cleaned as readings are. Lowest and highest are the steadiest and fastest 10-beat stretches. */
    fun figures(): Figures? {
        if (beats.size < 30) return null
        val all = raw
        val bpm = (60_000.0 / all.map { it.ibiMs }.average()).roundToInt()
        val clean = IbiArtifactFilter.filter(all, all.last().seq - all.first().seq + 1, bpm)
        val ibis = clean.cleanedIbis
        if (ibis.size < 20) return null
        val mean = ibis.average()
        val runs = ibis.windowed(10).map { (600_000.0 / it.sum()).roundToInt() }
        return Figures(all.size, (60_000.0 / mean).roundToInt(), runs.minOrNull() ?: bpm, runs.maxOrNull() ?: bpm,
            IbiArtifactFilter.rmssd(clean.consecutivePairs).roundToInt().takeIf { it > 0 },
            sqrt(ibis.sumOf { (it - mean) * (it - mean) } / (ibis.size - 1)).roundToInt(),
            (100.0 * (all.size - ibis.size) / all.size).roundToInt())
    }

    /** For checking in a spreadsheet: seconds into the session (from the intervals), interval, beat number. */
    fun csv(): String {
        var ms = 0L
        return "seconds,interval_ms,beat\n" + beats.joinToString("\n") { ms += it[1]; "${ms / 1000.0},${it[1]},${it[0]}" }
    }
}

/** One file per session, kept on the phone only. */
object StrapBeats {
    private fun dir(c: Context) = File(c.filesDir, "strap_beats").apply { mkdirs() }

    @Synchronized
    fun save(context: Context, start: Long, kind: String, beats: List<RawIbi>, seconds: List<Int>) {
        if (beats.size < 30) return
        val s = StrapSession(start, System.currentTimeMillis(), kind, beats.mapIndexed { i, b -> listOfNotNull(b.seq, b.ibiMs, seconds.getOrNull(i)) })
        val file = android.util.AtomicFile(File(dir(context), "$start.json"))
        var out: java.io.FileOutputStream? = null
        try { out = file.startWrite(); out.write(Gson().toJson(s).toByteArray()); file.finishWrite(out) } catch (e: Exception) { out?.let(file::failWrite) }
    }

    fun nightSince(context: Context, since: Long) = all(context).any { it.kind == "Night" && it.end > since }

    @Synchronized
    fun all(context: Context): List<StrapSession> = dir(context).listFiles().orEmpty().filter { it.name.endsWith(".json") }
        .mapNotNull { f -> runCatching { Gson().fromJson(f.readText(), StrapSession::class.java) }.getOrNull() }
        .sortedByDescending { it.start }
}
