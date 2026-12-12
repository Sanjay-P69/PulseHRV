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

    /** Number of states, and the position of [energy]'s state among them: 1 Strained … 4 Calm. */
    const val STEPS = 4
    fun step(energy: Int): Int = when {
        energy >= 80 -> 4
        energy >= 65 -> 3
        energy >= 45 -> 2
        else -> 1
    }

    /** Auto-reading interval in words, as on the redesign canvas ("Every hour"). */
    fun intervalTitle(mode: String) = when (mode) {
        "30M" -> "Every 30 min"
        "2H" -> "Every 2 hours"
        "NIGHT" -> "At night"
        else -> "Every hour"
    }

    fun triggerLabel(trigger: String) = when (trigger) {
        "MANUAL_180S" -> "Manual reading"
        MorningReading.TRIGGER -> "Morning reading"
        else -> "Auto reading"
    }

    /** Why an auto reading was skipped, as one short sentence. */
    fun skipSentence(reason: String) = when (reason) {
        "CHARGING" -> "Watch was charging"
        "OFF_BODY" -> "Not on wrist"
        "LOW_BATTERY" -> "Battery low"
        "BUSY" -> "Watch was busy"
        "START_BLOCKED" -> "Couldn't start"
        else -> reason.lowercase().replaceFirstChar { it.uppercase() }
    }

    /** Newest skip in [log] ("ts|REASON;…") no older than [maxAgeMs], or null. */
    fun lastSkip(log: String, now: Long, maxAgeMs: Long = 24 * 3600_000L): Pair<Long, String>? =
        log.split(';').mapNotNull { e ->
            val p = e.split('|'); val ts = p.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            ts to (p.getOrNull(1) ?: "")
        }.filter { now - it.first in 0..maxAgeMs }.maxByOrNull { it.first }
}
