package com.pulsehrv.app.mobile.pranayama

import com.pulsehrv.app.mobile.pranayama.CueRoute.*
import com.pulsehrv.app.mobile.pranayama.PracticeGroup.*

/** The 24 breathing practices. Ratios are In : HoldIn : Exhale : HoldOut. */
object PranayamaCatalog {
    private val N = BreathCue(NOSE)
    private val M = BreathCue(MOUTH)
    private val H = BreathCue(HOLD)
    private val E = BreathCue(EMPTY)
    private fun mouth(sound: String) = BreathCue(MOUTH, sound)
    private fun nose(sound: String) = BreathCue(NOSE, sound)
    private val L = BreathCue(LEFT_NOSTRIL)
    private val R = BreathCue(RIGHT_NOSTRIL)

    private fun r(i: Double, h: Double, e: Double, o: Double) = listOf(i, h, e, o)

    private fun single(
        id: String, name: String, subtitle: String, group: PracticeGroup, ratio: List<Double>, base: Double,
        cycles: Int, cues: List<BreathCue>, tags: List<String>,
        avoidAtNight: Boolean = false, avoidHighStress: Boolean = false, hasLongHold: Boolean = false,
        nostrils: NostrilPattern = NostrilPattern.NONE, calming: Boolean = false,
        rampFrom: Double? = null, rampTo: Double? = null
    ) = PranayamaPractice(
        id, name, subtitle, group, PracticeKind.SINGLE_STAGE, listOf(BreathStage(name, cycles, ratio, cues)),
        defaultBaseInhaleSec = base, defaultCycles = cycles, tags = tags, avoidAtNight = avoidAtNight,
        avoidHighStress = avoidHighStress, hasLongHold = hasLongHold, nostrils = nostrils, calming = calming,
        holdOutRampFrom = rampFrom, holdOutRampTo = rampTo
    )

    private val boxCues = listOf(N, H, N, E)
    private val twoCues = listOf(N, H, N, E)   // a 0 s phase is skipped, so the same four cues fit every shape

    // Bright Morning stage seconds at base 2.0 s, expressed as multiples of the base.
    private fun s(i: Double, h: Double, e: Double, o: Double, base: Double) = r(i / base, h / base, e / base, o / base)

    val all: List<PranayamaPractice> = listOf(
        PranayamaPractice(
            "bright_morning", "Bright Morning", "Multi-stage energising breath", FEATURED, PracticeKind.MULTI_STAGE,
            stages = listOf(
                BreathStage("Warm-up", 8, s(2.0, 0.0, 2.0, 0.0, 2.0), twoCues),
                BreathStage("Hold & focus", 2, s(4.0, 4.0, 4.0, 4.0, 2.0), boxCues),
                BreathStage("Fast rhythmic", 10, s(1.5, 0.0, 1.5, 0.0, 2.0), twoCues),
                BreathStage("Deep retention", 3, s(6.0, 4.0, 6.0, 4.0, 2.0), boxCues),
                BreathStage("Peak rhythm", 10, s(1.0, 0.0, 1.0, 0.0, 2.0), twoCues),
                BreathStage("Long retention", 2, s(8.0, 4.0, 8.0, 4.0, 2.0), boxCues)
            ),
            defaultPasses = 2, defaultBaseInhaleSec = 2.0, tags = listOf("Morning Rest", "Morning Power"),
            avoidAtNight = true, avoidHighStress = true
        ),
        single("before_sleep", "Before Sleep", "Long hold and slow sighing out-breath", FEATURED,
            r(1.0, 1.75, 2.0, 0.0), 6.0, 16, listOf(N, H, mouth("Hhhaa"), E), listOf("Before Sleep", "Poor Sleep"), calming = true),

        single("ext_exhale_3", "3x Extended Exhale", "Out-breath three times the in-breath", GOAL,
            r(1.0, 0.0, 3.0, 0.0), 4.0, 10, listOf(N, H, M, E), listOf("Work Focus", "Office Break"), calming = true),
        single("ext_exhale_4", "4x Extended Exhale", "Very long sighing out-breath", GOAL,
            r(1.0, 0.0, 4.0, 0.0), 3.5, 10, listOf(N, H, mouth("Hhhaa"), E), listOf("Work Focus", "Afternoon Dip"), calming = true),
        single("progressive_empty", "Progressive Empty Pause", "The pause after breathing out grows slowly", GOAL,
            r(1.0, 0.0, 0.75, 0.25), 4.0, 25, listOf(N, H, N, E), listOf("High Stress"), calming = true,
            rampFrom = 0.25, rampTo = 1.5),
        single("deep_calm", "Deep Calm", "Long out-breath and a rest", GOAL,
            r(1.0, 0.0, 2.0, 2.0), 4.0, 22, listOf(N, H, N, E), listOf("Evening", "Wind Down"), calming = true),
        single("balanced_holds", "Balanced Holds", "Equal holds after in and out", GOAL,
            r(1.0, 2.0, 1.0, 2.0), 3.0, 21, boxCues, listOf("High Stress", "Anxiety"), calming = true),
        single("energizing_retention", "Energizing Retention", "Hold full, then breathe out", GOAL,
            r(1.0, 3.0, 2.0, 0.0), 3.5, 21, listOf(N, H, N, E), listOf("Morning Rest", "Pre-Workout"), avoidAtNight = true),
        single("harmonic_retention", "Harmonic Retention", "Steady holds for focus", GOAL,
            r(1.0, 3.0, 2.0, 1.0), 3.5, 21, boxCues, listOf("Work Focus", "Midday")),
        single("classic_kumbhaka", "Classic Kumbhaka", "Traditional 1 : 4 : 2 retention", GOAL,
            r(1.0, 4.0, 2.0, 0.0), 3.5, 10, listOf(N, H, N, E), listOf("Morning Rest"), avoidAtNight = true, hasLongHold = true),
        single("craving_reset", "Craving Reset", "Even rhythm to ride out an urge", GOAL,
            r(1.0, 1.0, 1.0, 0.0), 5.0, 40, listOf(N, H, N, E), listOf("Impulse Control")),
        single("habit_breaker", "2-Minute Habit Breaker", "A short reset between tasks", GOAL,
            r(1.0, 0.5, 1.25, 0.25), 4.0, 10, listOf(N, H, M, E), listOf("Quick Reset")),
        single("bedtime_unwind", "Bedtime Unwind", "Sighing out-breath and a long rest", GOAL,
            r(1.0, 0.0, 2.0, 3.0), 3.5, 16, listOf(N, H, mouth("Hhhaa"), E), listOf("Before Sleep"), calming = true),
        single("morning_energy_flow", "Morning Energy Flow", "Hold and long out-breath to wake up", GOAL,
            r(1.0, 2.0, 2.0, 0.0), 4.0, 18, listOf(N, H, N, E), listOf("Morning Rest"), avoidAtNight = true),

        single("box", "Square / Box Breathing", "Four equal sides", CLASSICAL,
            r(1.0, 1.0, 1.0, 1.0), 4.0, 21, boxCues, listOf("Work Focus", "High Stress")),
        single("four_seven_eight", "4-7-8 Relaxing Breath", "In 4, hold 7, out 8", CLASSICAL,
            r(1.0, 1.75, 2.0, 0.0), 4.0, 19, listOf(N, H, mouth("Hhhaa"), E), listOf("Before Sleep", "High Stress"), calming = true),
        single("anulom_vilom", "Anulom Vilom", "Alternate nostrils, no hold", CLASSICAL,
            r(1.0, 0.0, 1.0, 0.0), 4.0, 27, listOf(L, H, R, E), listOf("Exercise", "Daily Balance"),
            nostrils = NostrilPattern.ALTERNATE, calming = true),
        single("nadi_shodhana", "Nadi Shodhana", "Alternate nostrils with a hold", CLASSICAL,
            r(1.0, 1.0, 1.0, 0.0), 4.0, 20, listOf(L, H, R, E), listOf("Morning Rest", "Evening"),
            nostrils = NostrilPattern.ALTERNATE, calming = true),
        single("bhramari", "Bhramari (Humming)", "Humming bee out-breath", CLASSICAL,
            r(1.0, 0.5, 2.0, 0.0), 4.0, 24, listOf(N, H, nose("Hmmm"), E), listOf("High Stress", "Before Sleep"), calming = true),
        single("udgeeth", "Udgeeth (Om Breath)", "Chant Om on the out-breath", CLASSICAL,
            r(1.0, 0.0, 3.0, 0.0), 4.0, 17, listOf(N, H, mouth("Ommm"), E), listOf("Before Sleep", "Evening"), calming = true),
        single("ujjayi", "Ujjayi (Ocean Breath)", "Soft throat sound breathing out", CLASSICAL,
            r(1.0, 0.0, 1.5, 0.0), 4.0, 20, listOf(N, H, nose("Haaa"), E), listOf("Exercise", "Work Focus")),
        single("chandra_bhedana", "Chandra Bhedana", "In through the left, out through the right", CLASSICAL,
            r(1.0, 2.0, 2.0, 0.0), 4.0, 18, listOf(L, H, R, E), listOf("Before Sleep", "Cooling"),
            nostrils = NostrilPattern.LEFT_IN_RIGHT_OUT, calming = true),
        single("simha", "Simha (Lion's Breath)", "Strong open-mouth out-breath", CLASSICAL,
            r(1.0, 0.0, 1.5, 0.0), 2.0, 12, listOf(N, H, mouth("Haaa"), E), listOf("Morning Rest"), avoidAtNight = true),
        PranayamaPractice(
            "three_speed", "3-Speed Rhythmic Breath", "Slow, medium, then fast", CLASSICAL, PracticeKind.MULTI_STAGE,
            stages = listOf(
                BreathStage("Slow", 20, s(4.0, 0.0, 4.0, 0.0, 4.0), twoCues),
                BreathStage("Medium", 20, s(2.0, 0.0, 2.0, 0.0, 4.0), twoCues),
                BreathStage("Fast", 40, s(1.0, 0.0, 1.0, 0.0, 4.0), twoCues)
            ),
            defaultPasses = 1, defaultBaseInhaleSec = 4.0, tags = listOf("Morning Rest"),
            avoidAtNight = true, avoidHighStress = true
        )
    )

    fun byId(id: String): PranayamaPractice? = all.firstOrNull { it.id == id }
}
