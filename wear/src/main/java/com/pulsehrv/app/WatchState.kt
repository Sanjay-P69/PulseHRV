package com.pulsehrv.app

import androidx.compose.ui.graphics.Color

/**
 * Energy → state, symbol and colour shared by the watch screens and the tile, matching the phone:
 * ● good (teal), ◆ middle (amber), ▲ low (vermillion). Symbols keep states readable without colour.
 */
object WatchState {
    val Teal = Color(0xFF2DD4BF)
    val Amber = Color(0xFFFBBF24)
    val Vermillion = Color(0xFFFF8A5B)
    val Surface = Color(0xFF161B22)
    val Border = Color(0xFF2D3643)
    val TextMain = Color(0xFFE6EDF3)
    val TextDim = Color(0xFF9CA3AF)
    val StopRed = Color(0xFFEF4444)

    enum class Tone { GOOD, MID, LOW }

    data class State(val title: String, val tone: Tone) {
        val symbol get() = when (tone) { Tone.GOOD -> "●"; Tone.MID -> "◆"; Tone.LOW -> "▲" }
        val color get() = when (tone) { Tone.GOOD -> Teal; Tone.MID -> Amber; Tone.LOW -> Vermillion }
    }

    /** Same thresholds as the Energy tile. */
    fun of(energy: Int): State = when {
        energy >= 80 -> State("Calm", Tone.GOOD)
        energy >= 65 -> State("Balanced", Tone.GOOD)
        energy >= 45 -> State("Busy", Tone.MID)
        else -> State("Strained", Tone.LOW)
    }

    fun intervalLabel(mode: String) = when (mode) {
        "30M" -> "every 30 min"
        "2H" -> "every 2 hr"
        "NIGHT" -> "at night"
        else -> "every 1 hr"
    }

    fun triggerLabel(trigger: String) = when (trigger) {
        "MANUAL_180S" -> "Manual reading"
        MorningReading.TRIGGER -> "Morning reading"
        else -> "Auto reading"
    }

    fun skipReason(reason: String) = when (reason) {
        "CHARGING" -> "charging"
        "OFF_BODY" -> "not on wrist"
        "LOW_BATTERY" -> "battery low"
        "BUSY" -> "busy"
        "START_BLOCKED" -> "blocked"
        else -> reason.lowercase()
    }

    /** Newest skip in [log] ("ts|REASON;…") no older than [maxAgeMs], or null. */
    fun lastSkip(log: String, now: Long, maxAgeMs: Long = 24 * 3600_000L): Pair<Long, String>? =
        log.split(';').mapNotNull { e ->
            val p = e.split('|'); val ts = p.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            ts to (p.getOrNull(1) ?: "")
        }.filter { now - it.first in 0..maxAgeMs }.maxByOrNull { it.first }
}
