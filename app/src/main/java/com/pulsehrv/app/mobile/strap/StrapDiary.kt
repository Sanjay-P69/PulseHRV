package com.pulsehrv.app.mobile.strap

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What the strap connection did and when, so a night with nothing in it can be explained. Kept on the phone only. */
object StrapDiary {
    const val KEEP = 600

    /** [lines] with [line] added, oldest dropped beyond [keep]. Pure. */
    fun added(lines: List<String>, line: String, keep: Int = KEEP): List<String> = (lines + line).takeLast(keep)

    fun file(context: Context) = File(context.filesDir, "strap_diary.txt")

    @Synchronized
    fun note(context: Context, what: String) {
        runCatching {
            val f = file(context)
            val line = SimpleDateFormat("d MMM, h:mm:ss a", Locale.US).format(Date()) + "  " + what
            f.writeText(added(if (f.exists()) f.readLines() else emptyList(), line).joinToString("\n"))
        }
    }

    @Synchronized
    fun lines(context: Context): List<String> = runCatching { file(context).readLines() }.getOrDefault(emptyList())
}
