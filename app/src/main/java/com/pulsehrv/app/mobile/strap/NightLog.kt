package com.pulsehrv.app.mobile.strap

/** Why a night recording has holes: notes what was heard between one heartbeat and the next. Pure. */
class NightLog(start: Long) {
    /** [why] is one of [BLUETOOTH], [SKIN], [SILENT], [NOT_YET]. */
    data class Break(val from: Long, val to: Long, val why: String)

    private val done = ArrayList<Break>()
    private var lastBeat = start
    private var linkDown = false
    private var lostLink = false
    private var noSkin = false
    private var connectedOnce = false
    private var heard = false

    fun link(connected: Boolean) {
        // Before the first connection there is no link to lose.
        if (connected) connectedOnce = true else if (!connectedOnce) return
        linkDown = !connected
        if (linkDown) lostLink = true
    }

    fun packet(now: Long, contact: Boolean, hasBeats: Boolean) {
        if (!contact) noSkin = true
        if (!contact || !hasBeats) return
        if (now - lastBeat >= BREAK_MS) done += Break(lastBeat, now, why())
        lastBeat = now
        heard = true
        lostLink = linkDown
        noSkin = false
    }

    /** The holes so far, with one still open at [now]. */
    fun breaks(now: Long): List<Break> = if (now - lastBeat >= BREAK_MS) done + Break(lastBeat, now, why()) else done.toList()

    private fun why() = if (noSkin) SKIN else if (lostLink) BLUETOOTH else if (!heard) NOT_YET else SILENT

    companion object {
        const val BREAK_MS = 120_000L
        const val BLUETOOTH = "BLUETOOTH"
        const val SKIN = "SKIN"
        const val SILENT = "SILENT"
        const val NOT_YET = "NOT_YET"

        fun words(why: String) = when (why) {
            BLUETOOTH -> "Bluetooth link lost"
            SKIN -> "strap not touching skin"
            NOT_YET -> "strap not connected yet"
            else -> "strap sent no beats"
        }
    }
}
