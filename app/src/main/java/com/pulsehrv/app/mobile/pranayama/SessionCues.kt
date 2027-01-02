package com.pulsehrv.app.mobile.pranayama

/** What the live guide says and shows: spoken words per phase and the one-sentence tips. Pure, no Android. */
object SessionCues {
    /** Below this there is no time for a word, so a soft tone marks the phase. */
    const val MIN_VOICE_SEC = 0.9
    /** Between the two, the short words "In" and "Out" fit (the fast part of Sudarshan Kriya). */
    const val FULL_WORD_SEC = 2.0

    /** A breath in or out this short is too quick for words: a bell marks the breath in and the breath out. */
    const val FAST_SEC = 1.0
    fun isFast(phase: BreathPhase) = (phase.type == BreathPhaseType.INHALE || phase.type == BreathPhaseType.EXHALE) && phase.durationSec <= FAST_SEC

    /** One clear word as each phase begins: Inhale, Hold in, Exhale, Hold out; plus the side for nostril breathing. */
    fun voiceFor(phase: BreathPhase): String? {
        if (phase.type == BreathPhaseType.REST) return "Rest. Lie down and breathe normally."
        if (isFast(phase) || phase.durationSec < MIN_VOICE_SEC) return null
        if (phase.durationSec < FULL_WORD_SEC) return when (phase.type) {
            BreathPhaseType.INHALE -> "In"; BreathPhaseType.EXHALE -> "Out"; else -> "Hold"
        }
        val side = when (phase.cue.route) {
            CueRoute.LEFT_NOSTRIL -> ", left"
            CueRoute.RIGHT_NOSTRIL -> ", right"
            else -> ""
        }
        return phase.type.label + side
    }

    private val ROUTE_WORDS = Regex("\\b(nose|nostrils?|mouth|lips|teeth|tongue)\\b", RegexOption.IGNORE_CASE)
    private val MOVE_WORDS = Regex("^(breathe|hold|sigh|close|let the air|right hand|same hand|pull)", RegexOption.IGNORE_CASE)
    /** A tip stays up through every phase, so one that names a step would contradict the screen. */
    private val STEP_WORDS = Regex("\\b(inhale|exhale|in-breath|out-breath|empty|lungs|hold|rest|hum)\\b|\\bbreath(?:e|es|ed|ing)? (?:in|out)\\b|^in through\\b", RegexOption.IGNORE_CASE)

    /**
     * Short reminders under the breath line. The wave already says when to breathe, so the steps that only repeat it are left out,
     * and so is every "through the nose / mouth" (owner's request); those are on the exercise's own page.
     */
    fun tips(practice: PranayamaPractice): List<String> {
        val own = practice.guide?.howTo.orEmpty().flatMap(::splitSentences).filterNot { ROUTE_WORDS.containsMatchIn(it) || MOVE_WORDS.containsMatchIn(it) || STEP_WORDS.containsMatchIn(it) }
        val calm = if (practice.advanced || practice.section == PracticeSection.ENERGY) listOf("Keep the face and shoulders loose.", "Stop and breathe normally if you feel dizzy.")
            else listOf("Keep the belly soft.", "Keep the shoulders loose.", "Follow the line; do not strain.")
        return (own + calm).distinct()
    }

    /** A new tip every two cycles, looping round. */
    fun tipAt(tips: List<String>, cycle: Int): String? =
        if (tips.isEmpty()) null else tips[((cycle.coerceAtLeast(1) - 1) / 2) % tips.size]

    fun splitSentences(text: String): List<String> =
        text.split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
}
