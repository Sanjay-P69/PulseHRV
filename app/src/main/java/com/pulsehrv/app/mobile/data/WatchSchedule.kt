package com.pulsehrv.app.mobile.data

/**
 * The watch's automatic-reading timer can stop, leaving no reading and no "missed" entry. It arms itself again only
 * when the schedule it is sent is a change, so after a long silence the phone sends another one and then the right one.
 */
object WatchSchedule {
    private const val SILENT_MS = 3 * 3_600_000L

    /** What to send to restart the timer, or nothing when readings are off or something was heard lately. */
    fun restart(mode: String, lastHeard: Long?, now: Long): List<String> =
        if (mode == "OFF" || lastHeard == null || now - lastHeard < SILENT_MS) emptyList()
        else listOf(if (mode == "30M") "1H" else "30M", mode)
}
