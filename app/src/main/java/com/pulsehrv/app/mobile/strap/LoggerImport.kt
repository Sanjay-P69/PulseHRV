package com.pulsehrv.app.mobile.strap

import android.content.Context
import android.net.Uri
import com.pulsehrv.app.RawIbi
import java.time.LocalDateTime
import java.time.ZoneId
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The beat file Polar Sensor Logger writes (`…_RR.txt`), so a night it recorded is not lost to PulseHRV. */
object LoggerImport {
    data class Parsed(val start: Long, val end: Long, val beats: List<RawIbi>, val seconds: List<Int>)

    /** Lines of `2026-12-31T22:44:17.140;956`; anything else is passed over. Null unless it is a beat file; it may hold too few to use. Pure. */
    fun parse(lines: Sequence<String>, zone: ZoneId = ZoneId.systemDefault()): Parsed? {
        val it = lines.iterator()
        if (!it.hasNext() || !it.next().contains("RR-interval")) return null
        var start = 0L
        var end = 0L
        var seq = 0
        val beats = ArrayList<RawIbi>()
        val seconds = ArrayList<Int>()
        while (it.hasNext()) {
            val parts = it.next().split(';')
            val at = runCatching { LocalDateTime.parse(parts[0]).atZone(zone).toInstant().toEpochMilli() }.getOrNull() ?: continue
            val ms = parts.getOrNull(1)?.trim()?.toIntOrNull()?.takeIf { v -> v in 200..3000 } ?: continue
            if (start == 0L) start = at
            // A silence in the file is a break in the beat numbers, so no figure is worked out across it.
            else if (at - end > 10_000L) seq++
            end = at
            beats += RawIbi(seq++, ms)
            seconds += ((at - start) / 1000).toInt().coerceAtLeast(0)
        }
        return Parsed(start, end, beats, seconds)
    }

    /** Saves the file's beats as a recording; says what happened. Reads the file, so not on the main thread. */
    fun bringIn(context: Context, file: Uri): String = runCatching {
        val p = context.contentResolver.openInputStream(file)?.bufferedReader()?.use { parse(it.lineSequence()) }
            ?: return "That is not a beat file. Choose the file ending in _RR.txt."
        if (p.beats.size < 30) return "This file has too few heartbeats to use (under 30)."
        val kind = StrapMemory.kindFor(p.start, p.end).let { if (it == "Memory") "Imported" else it }
        StrapBeats.save(context, p.start, kind, p.beats, p.seconds, endAt = p.end, memory = true)
        if (StrapBeats.all(context).none { it.start == p.start && it.beats.size >= p.beats.size }) "The beats could not be saved."
        else "Added ${if (kind == "Night") "the night" else "the recording"} of ${SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(p.start))}, ${(p.end - p.start) / 60_000} minutes. It is in the list on this page."
    }.getOrElse { "The file could not be read." }
}
