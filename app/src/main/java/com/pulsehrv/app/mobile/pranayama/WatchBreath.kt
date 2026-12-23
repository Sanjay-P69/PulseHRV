package com.pulsehrv.app.mobile.pranayama

/** What the watch needs to draw one part of a breath. Pure. */
object WatchBreath {
    private fun word(t: BreathPhaseType) = when (t) { BreathPhaseType.INHALE -> "Inhale"; BreathPhaseType.EXHALE -> "Exhale"; BreathPhaseType.REST -> "Rest"; else -> "Hold" }

    /** Full lungs are 1, empty 0; a hold or rest stays where the breath left off. */
    private fun after(level: Int, t: BreathPhaseType) = when (t) { BreathPhaseType.INHALE -> 1; BreathPhaseType.EXHALE -> 0; else -> level }

    /** "word|secondsLeft|seconds|levelBefore|from|to|levelNext" for phase [index], with [secondsLeft] still to go. */
    fun message(phases: List<BreathPhase>, index: Int, secondsLeft: Double): String? {
        val phase = phases.getOrNull(index) ?: return null
        var before = 0; var from = 0
        phases.take(index).forEach { before = from; from = after(from, it.type) }
        val to = after(from, phase.type)
        val next = phases.getOrNull(index + 1)?.let { after(to, it.type) } ?: to
        return "${word(phase.type)}|$secondsLeft|${phase.durationSec}|$before|$from|$to|$next"
    }
}
