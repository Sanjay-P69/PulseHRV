package com.pulsehrv.app.mobile.pranayama

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

enum class Difficulty(val label: String, val factor: Double) {
    L1("L1 Easy", 0.75), L2("L2 Standard", 1.0), L3("L3 Deep", 1.25), L4("L4 Advanced", 1.5)
}

/** Everything the pacer needs to know to lay out one session. */
data class SessionConfig(
    val practice: PranayamaPractice,
    /** The inhale base the user chose (before the difficulty factor). */
    val baseInhaleSec: Double = practice.defaultBaseInhaleSec,
    /** Total cycles. Multi-stage: always a whole number of passes × cycles per pass. */
    val cycles: Int = practice.defaultCycles,
    val difficulty: Difficulty = Difficulty.L2,
    /** First 20 % of cycles ramp from 0.75× to 1.0× of the base. */
    val warmUp: Boolean = false
) {
    val effectiveBaseSec: Double get() = baseInhaleSec * difficulty.factor
    val passes: Int get() = if (practice.isMultiStage) max(1, cycles / practice.cyclesPerPass) else 1
}

/** One timed phase on the session timeline. [cycle] counts from 1. */
data class BreathPhase(
    val type: BreathPhaseType,
    val cue: BreathCue,
    val startSec: Double,
    val durationSec: Double,
    val cycle: Int,
    val stageName: String,
    /** The four phase lengths of this cycle (seconds), for the "Ratio 6 : 10.5 : 12 : 0" line. */
    val cycleSec: List<Double>
) {
    val endSec: Double get() = startSec + durationSec
}

/**
 * Turns a practice + settings into a timeline of phases. Pure maths ("ratio lock"): every phase is
 * base × its ratio multiple, so changing the base scales all phases (and all stages) together.
 */
object BreathTimeline {
    const val MIN_BASE = 1.0
    const val MAX_BASE = 10.0

    fun build(c: SessionConfig): List<BreathPhase> {
        val p = c.practice
        val n = c.cycles.coerceAtLeast(1)
        val rampCycles = if (c.warmUp) ceil(n * 0.2).toInt() else 0
        val out = ArrayList<BreathPhase>(n * 4)
        var t = 0.0
        var i = 0
        val stagesInOrder: List<BreathStage> =
            if (p.isMultiStage) List(c.passes) { p.stages }.flatten() else listOf(p.stages[0].copy(cycles = n))
        for (stage in stagesInOrder) {
            repeat(stage.cycles) {
                val ramp = if (i < rampCycles) 0.75 + 0.25 * i / rampCycles else 1.0
                val unit = c.effectiveBaseSec * ramp
                val ratio = stage.ratio.toMutableList()
                if (p.holdOutRampFrom != null && p.holdOutRampTo != null) {
                    ratio[3] = p.holdOutRampFrom + (p.holdOutRampTo - p.holdOutRampFrom) * (if (n > 1) i.toDouble() / (n - 1) else 0.0)
                }
                val secs = ratio.map { it * unit }
                val cues = cuesFor(p, stage, i)
                BreathPhaseType.entries.forEachIndexed { k, type ->
                    if (secs[k] > 0.0) {
                        out += BreathPhase(type, cues[k], t, secs[k], i + 1, stage.name, secs)
                        t += secs[k]
                    }
                }
                i++
            }
        }
        return out
    }

    private fun cuesFor(p: PranayamaPractice, stage: BreathStage, cycleIndex: Int): List<BreathCue> =
        if (p.nostrils == NostrilPattern.ALTERNATE && cycleIndex % 2 == 1) {
            // Alternate nostril: in through the side you just breathed out of.
            listOf(BreathCue(CueRoute.RIGHT_NOSTRIL), stage.cues[1], BreathCue(CueRoute.LEFT_NOSTRIL), stage.cues[3])
        } else stage.cues

    fun totalSec(c: SessionConfig): Double = build(c).lastOrNull()?.endSec ?: 0.0

    /** Two-way sync: the cycle count that best fills [targetSec]. Multi-stage practices change whole passes. */
    fun cyclesForDuration(c: SessionConfig, targetSec: Double): Int {
        val p = c.practice
        return if (p.isMultiStage) {
            val pass = totalSec(c.copy(cycles = p.cyclesPerPass))
            max(1, (targetSec / pass).roundToInt()) * p.cyclesPerPass
        } else {
            val perCycle = totalSec(c) / c.cycles.coerceAtLeast(1)
            max(1, (targetSec / perCycle).roundToInt())
        }
    }

    /** Index of the phase running at [t] seconds (last phase once finished). */
    fun indexAt(phases: List<BreathPhase>, t: Double): Int {
        if (phases.isEmpty()) return -1
        var lo = 0; var hi = phases.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (phases[mid].startSec <= t) lo = mid else hi = mid - 1
        }
        return lo
    }

    /** Height of the breath line at [t]: 0 = empty lungs (bottom), 1 = full (top). */
    fun levelAt(phase: BreathPhase, t: Double): Double {
        val f = ((t - phase.startSec) / phase.durationSec).coerceIn(0.0, 1.0)
        return when (phase.type) {
            BreathPhaseType.INHALE -> f
            BreathPhaseType.HOLD_IN -> 1.0
            BreathPhaseType.EXHALE -> 1.0 - f
            BreathPhaseType.HOLD_OUT -> 0.0
        }
    }

    /** "6 : 10.5 : 12 : 0" */
    fun ratioText(secs: List<Double>): String = secs.joinToString(" : ") { fmt(it) }

    fun fmt(v: Double): String {
        val r = (v * 10).roundToInt() / 10.0
        return if (r == r.toLong().toDouble()) r.toLong().toString() else r.toString()
    }

    fun durationText(sec: Double): String {
        val s = sec.roundToInt()
        return if (s >= 60) "${s / 60}m ${s % 60}s" else "${s}s"
    }

    /** Across-session progression: +0.5 s inhale base after every 3 uninterrupted completions, capped at 10 s. */
    fun progressedBase(defaultBase: Double, completions: Int): Double =
        (defaultBase + 0.5 * (completions / 3)).coerceAtMost(MAX_BASE)

    fun progressionLevel(completions: Int): Int = completions / 3
}
