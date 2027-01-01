package com.pulsehrv.app.mobile.strap

import android.content.Context
import com.google.gson.Gson
import com.pulsehrv.app.IbiArtifactFilter
import com.pulsehrv.app.RawIbi
import java.io.File
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Every beat of one strap session: [beats] as [running number, interval in ms, seconds from the start]; a skipped number means beats were lost. */
data class StrapSession(val start: Long, val end: Long, val kind: String, val beats: List<List<Int>>,
    /** A night recording only: the holes in it, and why it ended; [ended] stays null if the app was closed on it. */
    val breaks: List<NightLog.Break>? = null, val ended: String? = null,
    /** Recorded inside the strap and collected later: complete, so it stands for the live pieces of the same time. */
    val memory: Boolean = false) {
    data class Figures(val beats: Int, val average: Int, val lowest: Int, val highest: Int, val rmssd: Int?, val sdnn: Int?, val unusablePct: Int)

    val raw: List<RawIbi> get() = beats.map { RawIbi(it[0], it[1]) }

    /** The part recorded between [from] and [to]; older files without times are placed by adding up the intervals. */
    fun between(from: Long, to: Long): StrapSession {
        val begin = maxOf(start, from)
        val part = timed().filter { it.first in from..to }.map { listOf(it.second[0], it.second[1], ((it.first - begin) / 1000).toInt()) }
        return copy(start = begin, end = minOf(end, to), beats = part)
    }

    /** Each beat with the clock time it arrived; older files without times are placed by adding up the intervals. */
    private fun timed(): List<kotlin.Pair<Long, List<Int>>> {
        var ms = 0L
        val at = LongArray(beats.size) { i -> ms += beats[i][1]; start + (beats[i].getOrNull(2)?.times(1000L) ?: ms) }
        // The phone often receives beats late and in a bunch: none can be later than the next one less that one's interval.
        for (i in beats.size - 2 downTo 0) at[i] = maxOf(start, minOf(at[i], at[i + 1] - beats[i + 1][1]))
        return beats.mapIndexed { i, b -> at[i] to b }
    }

    /** Several pieces of one night as one, each beat keeping its own clock time. */
    fun joined(others: List<StrapSession>): StrapSession {
        val all = (listOf(this) + others).sortedBy { it.start }
        val origin = all.first().start
        return copy(start = origin, end = all.maxOf { it.end }, beats = all.flatMap { s -> s.timed().map { listOf(it.second[0], it.second[1], ((it.first - origin) / 1000).toInt()) } })
    }

    /**
     * Minutes heard properly (20 beats or more, so a half-lost minute still counts but a stray beat does not), out of all
     * the minutes from [from] to [to]; give the watch's sleep to measure against the night instead of the recording.
     */
    fun captured(from: Long = start, to: Long = end): kotlin.Pair<Int, Int> {
        val heard = timed().filter { it.first in from..to }.groupingBy { (it.first - from) / 60_000L }.eachCount().count { it.value >= 20 }
        val all = maxOf(1, ((to - from + 59_999L) / 60_000L).toInt())
        return minOf(heard, all) to all
    }

    data class Window(val time: Long, val heart: Int, val hrv: Int?)

    /** The stretch in five-minute steps, for a night graph. Steps with too few beats are left out. */
    fun windows(): List<Window> {
        var ms = 0L
        val at = beats.map { b -> ms += b[1]; (b.getOrNull(2)?.times(1000L) ?: ms) to b }
        return at.groupBy { it.first / 300_000L }.toSortedMap().mapNotNull { (k, v) ->
            if (v.size < 100) return@mapNotNull null
            val f = copy(beats = v.map { it.second }).figures() ?: return@mapNotNull null
            Window(start + k * 300_000L, f.average, f.rmssd)
        }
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

/** Night pieces without the live ones that a recording from the strap's own memory covers for more than half their time. Pure. */
fun preferMemory(all: List<StrapSession>): List<StrapSession> {
    val whole = all.filter { it.kind == "Night" && it.memory }
    return all.filterNot { s -> s.kind == "Night" && !s.memory && whole.sumOf { (minOf(it.end, s.end) - maxOf(it.start, s.start)).coerceAtLeast(0) } * 2 > s.end - s.start }
}

/** One file per session, kept on the phone only. */
object StrapBeats {
    private fun dir(c: Context) = File(c.filesDir, "strap_beats").apply { mkdirs() }

    @Synchronized
    fun save(context: Context, start: Long, kind: String, beats: List<RawIbi>, seconds: List<Int>, breaks: List<NightLog.Break>? = null, ended: String? = null, endAt: Long = System.currentTimeMillis(), memory: Boolean = false) {
        if (beats.size < 30) return
        val s = StrapSession(start, endAt, kind, beats.mapIndexed { i, b -> listOfNotNull(b.seq, b.ibiMs, seconds.getOrNull(i)) }, breaks, ended, memory)
        val file = android.util.AtomicFile(File(dir(context), "$start.json"))
        var out: java.io.FileOutputStream? = null
        try { out = file.startWrite(); out.write(Gson().toJson(s).toByteArray()); file.finishWrite(out); if (kind == "Night") StrapNights.set(all(context)); changes.value++; com.pulsehrv.app.mobile.data.Received.note(context, com.pulsehrv.app.mobile.data.Received.STRAP) } catch (e: Exception) { out?.let(file::failWrite) }
    }

    /** Goes up with every save, for screens that list recordings. */
    val changes = kotlinx.coroutines.flow.MutableStateFlow(0)

    fun nightSince(context: Context, since: Long) = all(context).any { it.kind == "Night" && it.end > since }

    @Synchronized
    fun all(context: Context): List<StrapSession> = dir(context).listFiles().orEmpty().filter { it.name.endsWith(".json") }
        .mapNotNull { f -> runCatching { Gson().fromJson(f.readText(), StrapSession::class.java) }.getOrNull() }
        .sortedByDescending { it.start }

    /**
     * The recordings and the strap's own raw files, named as on the phone, for the backup. Each is packed on its own as
     * it is read: a full night is over half a megabyte as text, and a year of them must not be in memory at once.
     */
    fun exportFiles(context: Context): Map<String, String> = files(context).keys.associateWith { exportFile(context, it) }

    /** One recording as the backup holds it. */
    @Synchronized
    fun exportFile(context: Context, name: String): String = pack(File(context.filesDir, name))

    /** Every recording's backup name and size on the phone. */
    @Synchronized
    fun files(context: Context): Map<String, Long> = listOf("strap_beats", "strap_memory")
        .flatMap { folder -> File(context.filesDir, folder).listFiles().orEmpty().map { "$folder/${it.name}" to it.length() } }
        .filter { (name, _) -> BACKED_UP.matches(name) }.toMap()

    private const val PACKED = "gzip:"
    private fun pack(file: File): String {
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.GZIPOutputStream(out).use { zip -> file.inputStream().use { it.copyTo(zip) } }
        return PACKED + java.util.Base64.getEncoder().encodeToString(out.toByteArray())
    }
    private fun unpack(text: String): ByteArray = if (!text.startsWith(PACKED)) text.toByteArray()
        else java.util.zip.GZIPInputStream(java.util.Base64.getDecoder().decode(text.removePrefix(PACKED)).inputStream()).use { it.readBytes() }

    /** With [merge], a file already on this phone stays; else the backup's takes its place. A night the backup lacks is never removed. */
    @Synchronized
    fun importFiles(context: Context, files: Map<String, String>, merge: Boolean) {
        for ((name, text) in files) {
            // The name comes from a file anyone could have edited: only our own two folders, only numbers.
            if (!BACKED_UP.matches(name)) continue
            val target = File(context.filesDir, name)
            if (merge && target.exists()) continue
            // A damaged recording must not stop the others.
            val bytes = runCatching { unpack(text) }.getOrNull() ?: continue
            target.parentFile?.mkdirs()
            // Written whole beside it first, so a full phone never leaves half a night.
            val part = File(target.path + ".part")
            try { part.writeBytes(bytes); java.nio.file.Files.move(part.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING) } finally { part.delete() }
        }
        StrapNights.set(all(context))
        changes.value++
    }

    private val BACKED_UP = Regex("""strap_beats/\d+\.json|strap_memory/\d+\.txt""")
}
