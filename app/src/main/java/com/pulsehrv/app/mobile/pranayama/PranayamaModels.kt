package com.pulsehrv.app.mobile.pranayama

/**
 * Breathing practices: plain data, no Android. A practice is a list of stages; each stage repeats one
 * breath shape (inhale, hold, exhale, empty) a number of times. Times are in seconds.
 */
enum class BreathPhaseType(val label: String) { INHALE("Inhale"), HOLD_IN("Hold in"), EXHALE("Exhale"), HOLD_OUT("Hold out"),
    /** Lying down at the end of a session, with music only. Not part of a breath. */
    REST("Rest") }

enum class CueRoute { NOSE, MOUTH, LEFT_NOSTRIL, RIGHT_NOSTRIL, HOLD, EMPTY }

/** What to do in one phase: the route of the breath, plus an optional sound ("Hhhaa", "Hmmm", "Ommm"). */
data class BreathCue(val route: CueRoute, val sound: String? = null, val tongueOut: Boolean = false) {
    val label: String get() = sound ?: when (route) {
        CueRoute.NOSE, CueRoute.MOUTH -> null
        CueRoute.LEFT_NOSTRIL -> "Left nostril"
        CueRoute.RIGHT_NOSTRIL -> "Right nostril"
        CueRoute.HOLD -> "Hold"
        CueRoute.EMPTY -> "Empty"
    } ?: ""
}

enum class PracticeKind { SINGLE_STAGE, MULTI_STAGE }
enum class PracticeGroup { FEATURED, GOAL, CLASSICAL }

/** The six shelves of the Breathing tab: practices of the same nature sit together. */
enum class PracticeSection(val label: String) {
    CALM("Calm & de-stress"), SLEEP("Sleep"), BALANCE("Balance"), TEMPERATURE("Cool or warm"),
    FOCUS("Focus & quick reset"), ENERGY("Energy & advanced")
}

/** Plain-language guide text shown on the practice page and, one sentence at a time, during a session. */
data class PracticeGuide(
    val traditionalName: String,
    val howTo: List<String>,
    val benefits: String,
    val takeCare: String,
    /** Words people type in search: situations ("can't sleep", "cold") and old names. */
    val searchWords: List<String>
)

/** How the nostril cues change from cycle to cycle. */
enum class NostrilPattern { NONE, ALTERNATE, LEFT_IN_RIGHT_OUT }

/**
 * One stage. [ratio] is In : HoldIn : Exhale : HoldOut as multiples of the practice's inhale base.
 * For multi-stage practices the multiples are taken against [PranayamaPractice.defaultBaseInhaleSec],
 * so a stage keeps its exact seconds at the default base and scales together with the others.
 */
data class BreathStage(
    val name: String,
    val cycles: Int,
    val ratio: List<Double>,
    val cues: List<BreathCue>
) {
    init { require(ratio.size == 4 && cues.size == 4) }
}

data class PranayamaPractice(
    val id: String,
    val name: String,
    val subtitle: String,
    val group: PracticeGroup,
    val kind: PracticeKind,
    val stages: List<BreathStage>,
    /** Multi-stage: how many times the stage list repeats by default. */
    val defaultPasses: Int = 1,
    /** Multi-stage: one last stage after all the rounds (Sudarshan Kriya's slow finish). */
    val finish: BreathStage? = null,
    val defaultBaseInhaleSec: Double,
    /** Single-stage default cycles (multi-stage: passes × stage cycles). */
    val defaultCycles: Int = stages.sumOf { it.cycles } * defaultPasses,
    val tags: List<String>,
    val avoidAtNight: Boolean = false,
    val avoidHighStress: Boolean = false,
    val hasLongHold: Boolean = false,
    /** Ramp HoldOut from [holdOutRampFrom]× to [holdOutRampTo]× across the session (Progressive Empty Pause). */
    val holdOutRampFrom: Double? = null,
    val holdOutRampTo: Double? = null,
    val nostrils: NostrilPattern = NostrilPattern.NONE,
    /** Calming practices get a slower wave on the pacer. */
    val calming: Boolean = false,
    val section: PracticeSection = PracticeSection.CALM,
    val guide: PracticeGuide? = null,
    /** Strong breathing or holds over 10 s: a warning and a tick box before Start. */
    val advanced: Boolean = false
) {
    val isMultiStage get() = kind == PracticeKind.MULTI_STAGE
    val cyclesPerPass get() = stages.sumOf { it.cycles }
}

enum class MudraCategory(val label: String) {
    ENERGY("Energy"), CALM_SLEEP("Calm & sleep"), STRESS_RELIEF("Stress relief"),
    FOCUS_CLARITY("Focus & clarity"), DIGESTION_DETOX("Digestion"), HEART_RECOVERY("Heart & recovery")
}

enum class Finger { INDEX, MIDDLE, RING, LITTLE }

/** How the line-art diagram is drawn. One hand: which fingertips meet the thumb, which fold into the palm. */
sealed interface HandDiagram {
    data class OneHand(
        val touchThumb: Set<Finger> = emptySet(),
        val foldedUnderThumb: Set<Finger> = emptySet(),
        val foldedInPalm: Set<Finger> = emptySet(),
        val thumbTucked: Boolean = false
    ) : HandDiagram
    enum class TwoHands : HandDiagram { PALMS_TOGETHER, INTERLACED_STEEPLE, INTERLACED_POINT_DOWN, CUPPED, CROSSED_WRISTS, FINGERTIPS_TOUCH, THUMB_UP_CLASP, THUMB_WRAPPED }
}

data class Mudra(
    val id: String,
    val name: String,
    val focus: String,
    val category: MudraCategory,
    val steps: List<String>,
    val diagram: HandDiagram,
    /** Weight (0..1) per context tag; same tag words as the practices. */
    val tagWeights: Map<String, Double>,
    val avoidAtNight: Boolean = false,
    val avoidHighStress: Boolean = false
) {
    /** The hand in a few words ("Thumb tip touches index tip"), for the live screen; the full steps are on its page. */
    val shortHow: String get() {
        val d = diagram as? HandDiagram.OneHand
        fun names(f: Set<Finger>) = f.sorted().map { it.name.lowercase() }.let { if (it.size < 2) it.joinToString("") else it.dropLast(1).joinToString(", ") + " and " + it.last() }
        return when {
            d == null || d.thumbTucked || (d.touchThumb.isEmpty() == d.foldedUnderThumb.isEmpty()) -> focus
            d.touchThumb.size == 4 -> "All fingertips touch the thumb"
            d.touchThumb.isNotEmpty() -> "Thumb tip touches ${names(d.touchThumb)} tip${if (d.touchThumb.size > 1) "s" else ""}"
            else -> "Thumb over the folded ${names(d.foldedUnderThumb)} finger"
        }
    }
}
