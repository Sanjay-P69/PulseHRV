package com.pulsehrv.app.mobile.pranayama

import kotlin.math.abs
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
    /** "Get slower as you go": see [BreathTimeline.grown]. */
    val grow: Boolean = false,
    /** Breaths of each stage when the user changed them (the finish last); null = the practice's own. */
    val stageCycles: List<Int>? = null,
    /** Quiet rest after the last breath, with music only. */
    val restSec: Int = 0,
    /** Advanced: each part's seconds (in, hold, out, hold) for each stage, the finish last; null = in proportion. */
    val parts: List<List<Double>>? = null,
    /** Practices whose pause after the out-breath grows: start, step per breath and top, in seconds. */
    val ramp: Ramp? = practice.defaultRamp(),
    /** Ask the watch for HRV while breathing. */
    val measureHrv: Boolean = true,
    /** Longer breaths earned over days. */
    val build: BuildUp = BuildUp()
) {
    /** "Box 9" follows its seconds when the parts were changed: a 10-second box is called Box 10. */
    val stages: List<BreathStage> get() = practice.stages.mapIndexed { i, s -> named(s.copy(cycles = stageCycles?.getOrNull(i) ?: s.cycles), parts?.getOrNull(i)) }
    private fun named(s: BreathStage, p: List<Double>?): BreathStage =
        if (p != null && BOX.matches(s.name) && p.distinct().size == 1) s.copy(name = "Box ${BreathTimeline.fmt(p[0])}") else s
    /** Seconds of each part of stage [i] (the finish is index stages.size), as the session will run them. */
    fun secondsOf(i: Int): List<Double> {
        val st = if (i < practice.stages.size) practice.stages[i] else practice.finish ?: practice.stages[0]
        return built(parts?.getOrNull(i) ?: st.ratio.map { it * effectiveBaseSec })
    }
    fun built(secs: List<Double>): List<Double> = if (canBuildUp) build.apply(secs) else secs
    /** Slow in-and-out practices only: not those with holds, a fixed pace, stages, or advanced ones. */
    val canBuildUp: Boolean get() {
        if (practice.advanced || !canGrow || practice.id in NO_BUILD) return false
        val secs = parts?.getOrNull(0) ?: practice.stages[0].ratio.map { it * effectiveBaseSec }
        return secs[0] >= 3.0 && secs[1] == 0.0 && secs[3] == 0.0
    }
    val finish: BreathStage? get() = practice.finish?.let { f -> f.copy(cycles = stageCycles?.getOrNull(practice.stages.size) ?: f.cycles) }
    val effectiveBaseSec: Double get() = baseInhaleSec * difficulty.factor
    val passes: Int get() = if (practice.isMultiStage) max(1, cycles / practice.cyclesPerPass) else 1
    /** Breaths in one set, with the user's own counts. */
    val cyclesPerSet: Int get() = stages.sumOf { it.cycles }
    val isAdvanced: Boolean get() = parts != null
    /** Not for stages (their pace is the exercise) or for pauses that already grow. */
    val canGrow: Boolean get() = !practice.isMultiStage && ramp == null

    private companion object { val NO_BUILD = setOf("calm_six", "surya_bhedana"); val BOX = Regex("""Box \d+(\.\d)?""") }
}

/** The pause after the out-breath: [startSec] on the first breath, [stepSec] more each breath, never over [stopSec]. */
data class Ramp(val startSec: Double, val stepSec: Double, val stopSec: Double) {
    fun at(breath: Int): Double = (startSec + stepSec * breath).coerceAtMost(stopSec).coerceAtLeast(0.0)
}

/** Stress Relief: 0, 1, 2 … 8 s, then 8 s to the end. Growing Pause: 1 s, half a second more each breath, up to 6 s. */
fun PranayamaPractice.defaultRamp(): Ramp? = when {
    holdOutRampFrom == null || holdOutRampTo == null -> null
    id == "stress_relief" -> Ramp(0.0, 1.0, 8.0)
    else -> Ramp(holdOutRampFrom * defaultBaseInhaleSec, 0.5, holdOutRampTo * defaultBaseInhaleSec)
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
    val cycleSec: List<Double>,
    /** Which round (multi-stage, from 1), and which breath of how many in this stage. */
    val round: Int = 1,
    val breath: Int = cycle,
    val stageBreaths: Int = 0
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
    const val MAX_BREATHS = 900

    fun build(c: SessionConfig): List<BreathPhase> {
        val p = c.practice
        val n = c.cycles.coerceAtLeast(1)
        val out = ArrayList<BreathPhase>(n * 4)
        var t = 0.0
        var i = 0
        val order: List<Int> = if (p.isMultiStage) List(c.passes) { p.stages.indices.toList() }.flatten() + listOfNotNull(c.finish?.let { p.stages.size }) else listOf(0)
        val stagesInOrder: List<BreathStage> =
            if (p.isMultiStage) List(c.passes) { c.stages }.flatten() + listOfNotNull(c.finish) else listOf(p.stages[0].copy(cycles = n))
        stagesInOrder.forEachIndexed { k, stage ->
            val own = c.parts?.getOrNull(order[k])
            val round = k / p.stages.size + 1
            repeat(stage.cycles) { b ->
                val set = c.built(own ?: stage.ratio.map { it * c.effectiveBaseSec })
                val secs = (if (c.grow && c.canGrow) grown(set, i).let { if (c.canBuildUp) c.build.limit(it, set) else it } else set).toMutableList()
                c.ramp?.let { secs[3] = it.at(i) }
                val cues = cuesFor(p, stage, i)
                BREATH.forEachIndexed { j, type ->
                    if (secs[j] > 0.0) {
                        out += BreathPhase(type, cues[j], t, secs[j], i + 1, stage.name, secs, round, b + 1, stage.cycles)
                        t += secs[j]
                    }
                }
                i++
            }
        }
        if (c.restSec > 0) out += BreathPhase(BreathPhaseType.REST, BreathCue(CueRoute.EMPTY), t, c.restSec.toDouble(), i, "Rest", listOf(0.0, 0.0, 0.0, 0.0))
        return out
    }

    const val GROW_EVERY = 5
    const val GROW_STEP = 0.05
    const val GROW_STEPS = 4
    /** A hold is never lengthened past this; one the owner set longer stays as set. */
    const val GROWN_HOLD_MAX = 15.0
    /** A hold longer than this flashes a caution while it is being held. */
    const val HOLD_WARN_SEC = 12.0
    /** The quiet count before breathing starts again after a phone call. */
    const val RESTART_SEC = 3.0

    fun isLongHold(p: BreathPhase): Boolean =
        (p.type == BreathPhaseType.HOLD_IN || p.type == BreathPhaseType.HOLD_OUT) && p.durationSec > HOLD_WARN_SEC

    /** Where the breath being done at [t] began, so that it can be started again from the in-breath. */
    fun breathStart(phases: List<BreathPhase>, t: Double): Double {
        val now = phases.getOrNull(indexAt(phases, t.coerceAtLeast(0.0))) ?: return 0.0
        if (now.type == BreathPhaseType.REST) return t // the closing rest just carries on
        return phases.firstOrNull { it.cycle == now.cycle && it.type == BreathPhaseType.INHALE }?.startSec ?: now.startSec
    }

    /** Breath [i] (from 0): every [GROW_EVERY] breaths each part is [GROW_STEP] of its start longer, [GROW_STEPS] times at most. */
    fun grown(secs: List<Double>, i: Int): List<Double> {
        val f = 1 + GROW_STEP * (i / GROW_EVERY).coerceAtMost(GROW_STEPS)
        return secs.mapIndexed { k, v ->
            val longer = (v * f * 10).roundToInt() / 10.0
            if (k == 1 || k == 3) maxOf(v, minOf(longer, GROWN_HOLD_MAX)) else longer
        }
    }

    private val BREATH = listOf(BreathPhaseType.INHALE, BreathPhaseType.HOLD_IN, BreathPhaseType.EXHALE, BreathPhaseType.HOLD_OUT)

    /** Breaths in the session (the rest at the end isn't one). */
    fun cycles(phases: List<BreathPhase>): Int = phases.lastOrNull()?.cycle ?: 0

    /**
     * "+ 1 set" during a practice with sets: the whole set once more, before the slow finish (Sudarshan Kriya)
     * or at the end. What is done stays where it is.
     */
    fun addSet(phases: List<BreathPhase>, practice: PranayamaPractice): List<BreathPhase> {
        val breaths = phases.filter { it.type != BreathPhaseType.REST }
        val finishName = practice.finish?.name
        val sets = breaths.filter { it.stageName != finishName }
        val last = sets.maxOfOrNull { it.round } ?: return phases
        val one = sets.filter { it.round == last }
        if (one.isEmpty()) return phases
        val len = one.last().endSec - one.first().startSec
        val shift = one.last().endSec - one.first().startSec
        val cyclesIn = one.last().cycle - one.first().cycle + 1
        val added = one.map { it.copy(startSec = it.startSec + shift, round = last + 1, cycle = it.cycle + cyclesIn) }
        val before = phases.filter { it.startSec < one.last().endSec - 1e-9 }
        val after = phases.drop(before.size).map { it.copy(startSec = it.startSec + len, cycle = it.cycle + cyclesIn) }
        return before + added + after
    }

    /**
     * "Add cycle" during a session: one more breath of the kind being done now, at the end of its stage.
     * Everything already done keeps its place, so the clock never jumps.
     */
    fun addCycle(phases: List<BreathPhase>, t: Double): List<BreathPhase> {
        val now = phases.getOrNull(indexAt(phases, t.coerceAtLeast(0.0))) ?: return phases
        val breaths = phases.filter { it.type != BreathPhaseType.REST }
        val at = if (now.type == BreathPhaseType.REST) breaths.lastOrNull() ?: return phases else now
        fun sameStage(p: BreathPhase) = p.type != BreathPhaseType.REST && p.stageName == at.stageName && p.round == at.round
        val stage = phases.filter(::sameStage)
        val lastCycle = stage.last().cycle
        val shape = stage.filter { it.cycle == lastCycle }
        // Alternate nostrils: the new breath uses the side of the breath before the last one.
        val cues = stage.filter { it.cycle == lastCycle - 1 }.takeIf { it.size == shape.size } ?: shape
        val len = shape.sumOf { it.durationSec }
        val end = shape.last().endSec
        val n = shape.last().stageBreaths + 1
        val added = shape.mapIndexed { i, p -> p.copy(startSec = p.startSec + len, cycle = lastCycle + 1, cue = cues[i].cue, breath = p.breath + 1) }
        val before = phases.filter { it.startSec < end - 1e-9 }
        val after = phases.drop(before.size).map { it.copy(startSec = it.startSec + len, cycle = it.cycle + 1) }
        return (before + added + after).map { if (sameStage(it)) it.copy(stageBreaths = n) else it }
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
            val one = totalSec(c.copy(cycles = p.cyclesPerPass))
            val pass = totalSec(c.copy(cycles = p.cyclesPerPass * 2)) - one
            max(1, ((targetSec - (one - pass)) / pass).roundToInt()) * p.cyclesPerPass
        } else {
            // Counted breath by breath, since breaths need not all be the same length.
            // A breath's length depends only on its place, so one long timeline answers for every count.
            build(c.copy(cycles = MAX_BREATHS, restSec = 0)).groupBy { it.cycle }.minBy { abs(it.value.last().endSec + c.restSec - targetSec) }.key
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
            BreathPhaseType.HOLD_OUT, BreathPhaseType.REST -> 0.0
        }
    }

    /** Short breaths are small: how high the line climbs for this breath, 0.45 (one second) to 1 (four seconds or more). */
    fun peakOf(phase: BreathPhase): Double = (0.27 + 0.18 * phase.cycleSec[0]).coerceIn(0.45, 1.0)

    /** "6 : 10.5 : 12 : 0" */
    fun ratioText(secs: List<Double>): String = secs.joinToString(" : ") { fmt(it) }

    fun fmt(v: Double): String {
        val r = (v * 10).roundToInt() / 10.0
        return if (r == r.toLong().toDouble()) r.toLong().toString() else r.toString()
    }

    fun durationText(sec: Double): String {
        val s = sec.roundToInt()
        return if (s < 60) "$s s" else if (s % 60 == 0) "${s / 60} min" else "${s / 60} min ${s % 60} s"
    }
}
