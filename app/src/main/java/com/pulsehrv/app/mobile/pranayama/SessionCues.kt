package com.pulsehrv.app.mobile.pranayama

/** What the live guide says and shows: spoken words per phase and the one-sentence tips. Pure, no Android. */
object SessionCues {
    /** Phases shorter than this get a tone only; words would still be playing when the next phase starts. */
    const val MIN_VOICE_SEC = 2.5

    fun voiceFor(phase: BreathPhase): String? {
        if (phase.durationSec < MIN_VOICE_SEC) return null
        val side = when (phase.cue.route) {
            CueRoute.LEFT_NOSTRIL -> " through the left nostril"
            CueRoute.RIGHT_NOSTRIL -> " through the right nostril"
            CueRoute.MOUTH -> " through the mouth"
            else -> ""
        }
        return when (phase.type) {
            BreathPhaseType.INHALE -> "Breathe in$side"
            BreathPhaseType.HOLD_IN -> "Hold"
            BreathPhaseType.EXHALE -> if (phase.cue.sound != null) "Breathe out, ${phase.cue.sound}" else "Breathe out$side"
            BreathPhaseType.HOLD_OUT -> "Rest"
        }
    }

    /** The guide's how-to steps, then the benefits, split into single sentences. */
    fun tips(practice: PranayamaPractice): List<String> {
        val g = practice.guide ?: return splitSentences(practice.subtitle + ".")
        return (g.howTo + splitSentences(g.benefits)).map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** A new tip every two cycles, looping round. */
    fun tipAt(tips: List<String>, cycle: Int): String? =
        if (tips.isEmpty()) null else tips[((cycle.coerceAtLeast(1) - 1) / 2) % tips.size]

    fun splitSentences(text: String): List<String> =
        text.split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
}
