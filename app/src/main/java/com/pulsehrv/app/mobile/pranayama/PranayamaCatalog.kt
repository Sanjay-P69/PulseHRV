package com.pulsehrv.app.mobile.pranayama

import com.pulsehrv.app.mobile.pranayama.CueRoute.*
import com.pulsehrv.app.mobile.pranayama.PracticeGroup.*
import com.pulsehrv.app.mobile.pranayama.PracticeSection.*

/**
 * The 27 breathing practices, with plain names first and the traditional name underneath.
 * Ratios are In : HoldIn : Out : HoldOut in units of the inhale base. Guide text is written fresh
 * (plain words, "may help"), from the agreed features document of 17 Dec 2026.
 */
object PranayamaCatalog {
    private val N = BreathCue(NOSE)
    private val M = BreathCue(MOUTH)
    private val H = BreathCue(HOLD)
    private val E = BreathCue(EMPTY)
    private fun mouth(sound: String) = BreathCue(MOUTH, sound)
    private fun nose(sound: String) = BreathCue(NOSE, sound)
    private val L = BreathCue(LEFT_NOSTRIL)
    private val R = BreathCue(RIGHT_NOSTRIL)
    private val NOSE_CUES = listOf(N, H, N, E)
    private val BOX_CUES = listOf(N, H, M, E)

    private fun r(i: Double, h: Double, e: Double, o: Double) = listOf(i, h, e, o)
    private fun g(trad: String, how: List<String>, benefits: String, care: String, vararg words: String) =
        PracticeGuide(trad, how, benefits, care, words.toList())

    private const val HOLD_CARE = "If your blood pressure is high or not controlled, shorten the hold or skip it. Stop and breathe normally if you feel dizzy."
    private const val SAFE_CARE = "Gentle and safe for most people. Stop and breathe normally if you feel lightheaded."
    const val SUDARSHAN_KRIYA = "sudarshan_kriya"
    const val MORNING = "bright_morning"
    /** The safety note on its setup page. */
    const val KRIYA_CARE = "Practise it as your teacher taught you, sitting down. If you feel dizzy or unwell, stop and breathe normally. " +
        "Ask your doctor first if you have high blood pressure or heart disease, are pregnant, had recent surgery, " +
        "or have had seizures, bipolar disorder or schizophrenia."
    private const val STRONG_CARE = "Skip it if you have high blood pressure, heart disease, glaucoma, epilepsy, a hernia, recent surgery, or are pregnant. " +
        "Practise on an empty stomach, seated, never while driving or in water. Stop at once if dizzy."

    private fun single(
        id: String, name: String, subtitle: String, section: PracticeSection, ratio: List<Double>, base: Double,
        cycles: Int, cues: List<BreathCue>, tags: List<String>, guide: PracticeGuide,
        group: PracticeGroup = GOAL, avoidAtNight: Boolean = false, avoidHighStress: Boolean = false,
        hasLongHold: Boolean = false, nostrils: NostrilPattern = NostrilPattern.NONE, calming: Boolean = false,
        rampFrom: Double? = null, rampTo: Double? = null, advanced: Boolean = false
    ) = PranayamaPractice(
        id, name, subtitle, group, PracticeKind.SINGLE_STAGE, listOf(BreathStage(name, cycles, ratio, cues)),
        defaultBaseInhaleSec = base, defaultCycles = cycles, tags = tags, avoidAtNight = avoidAtNight,
        avoidHighStress = avoidHighStress, hasLongHold = hasLongHold, holdOutRampFrom = rampFrom, holdOutRampTo = rampTo,
        nostrils = nostrils, calming = calming, section = section, guide = guide, advanced = advanced
    )

    // Stage seconds written as plain seconds, turned into multiples of the base.
    private fun s(i: Double, h: Double, e: Double, o: Double, base: Double) = r(i / base, h / base, e / base, o / base)

    val all: List<PranayamaPractice> = listOf(
        // ---- Calm & de-stress
        single("calm_six", "Calm Six", "Six slow, even breaths a minute", CALM, r(1.0, 0.0, 1.0, 0.0), 5.0, 30, NOSE_CUES,
            listOf("High Stress", "Anxiety", "Daily Balance"), calming = true, group = FEATURED, guide = g("Coherent / resonance breathing",
                listOf("Sit comfortably with your back supported and shoulders loose.",
                    "Breathe in through the nose, letting the belly rise first.",
                    "Breathe out through the nose at the same slow speed.",
                    "Keep it smooth and quiet; there is no pause at the top or bottom."),
                "May raise your HRV and settle the heart rate. Slow breathing near six a minute is the best-studied breathing method for HRV.",
                SAFE_CARE, "stress", "stressed", "anxious", "calm", "before reading", "coherent", "resonance", "hrv")),
        single("long_out", "Long Out-breath", "Out-breath twice as long as the in-breath", CALM, r(1.0, 0.0, 2.0, 0.0), 4.0, 25, listOf(N, H, M, E),
            listOf("High Stress", "Anxiety", "Work Focus"), calming = true, guide = g("Extended exhale (1 : 2)",
                listOf("Breathe in through the nose, gently.", "Breathe out slowly through soft, slightly parted lips.",
                    "Let the out-breath be twice as long, without forcing the end."),
                "May calm a racing heart quickly; a long out-breath slows the heart on each breath.",
                SAFE_CARE, "stress", "anxious", "panic", "nervous", "exhale")),
        single("stress_relief", "Stress Relief", "In 9, quick out 2, then a rest that grows to 8", CALM, r(1.0, 0.0, 2.0 / 9, 0.0), 9.0, 25,
            listOf(N, H, M, E), listOf("High Stress", "Anxiety"), calming = true, rampFrom = 0.0, rampTo = 8.0 / 9, guide = g("Long in, short out, growing empty pause",
                listOf("Breathe in slowly through the nose for the full count.", "Let the air out quickly through the mouth in two seconds.",
                    "Rest with empty lungs; the rest grows from nothing to eight seconds over the session.",
                    "If you need to gasp, breathe normally for a moment, then carry on."),
                "May release stress quickly and leave you calm and steady.", SAFE_CARE, "stress", "stress relief", "tense", "anxious", "pressure")),
        single("sigh", "Sigh Release", "Two sniffs in, one long sigh out", CALM, r(1.0, 0.0, 3.0, 0.0), 2.0, 20, listOf(nose("Sniff, sniff"), H, mouth("Haaa"), E),
            listOf("High Stress", "Anxiety", "Quick Reset"), calming = true, guide = g("Physiological sigh",
                listOf("Breathe in through the nose, then take a second short sniff on top.", "Let it all go in one long, slow sigh through the mouth.",
                    "Repeat calmly; one or two minutes is enough."),
                "May bring calm within a minute or two when stress hits suddenly.",
                SAFE_CARE, "stress", "panic", "sudden", "upset", "sigh", "quick")),
        single("progressive_empty", "Growing Pause", "The rest after breathing out grows slowly", CALM, r(1.0, 0.0, 0.75, 0.25), 4.0, 25, listOf(N, H, N, E),
            listOf("High Stress"), calming = true, rampFrom = 0.25, rampTo = 1.5, guide = g("Progressive empty pause",
                listOf("Breathe in through the nose.", "Breathe out through the nose, easily.",
                    "Rest with empty lungs; the rest grows a little each cycle.", "If you need to gasp, the pause was too long: breathe normally for a moment."),
                "May build calm tolerance to the urge to breathe and settle the nervous system.",
                SAFE_CARE, "stress", "calm", "co2", "pause")),
        single("deep_calm", "Relaxation", "In 4, out 8, rest 8", CALM, r(1.0, 0.0, 2.0, 2.0), 4.0, 22, listOf(N, H, N, E),
            listOf("Evening", "Wind Down"), calming = true, guide = g("Deep calm 1 : 2 : 2",
                listOf("Breathe in through the nose.", "Breathe out slowly through the nose for twice as long.", "Rest with empty lungs, relaxed."),
                "May lower the day's tension before evening.", SAFE_CARE, "evening", "wind down", "relax", "after work")),
        // ---- Sleep
        single("four_seven_eight", "Sleep Unwind", "In 4, hold 7, out 8", SLEEP, r(1.0, 1.75, 2.0, 0.0), 4.0, 16, listOf(N, H, mouth("Whoosh"), E),
            listOf("Before Sleep", "Poor Sleep", "High Stress"), calming = true, guide = g("4-7-8 / Visama Vritti",
                listOf("Sit or lie down; rest the tongue behind the top teeth.", "Breathe in quietly through the nose.",
                    "Hold the breath gently, throat soft.", "Breathe out through the mouth with a soft whoosh."),
                "May help you fall asleep and slow a racing mind.", HOLD_CARE, "can't sleep", "sleep", "insomnia", "bed", "night", "4-7-8")),
        single("before_sleep", "Bedtime Slow-Down", "A slower 4-7-8 for deep wind-down", SLEEP, r(1.0, 1.75, 2.0, 0.0), 6.0, 16, listOf(N, H, mouth("Hhhaa"), E),
            listOf("Before Sleep", "Poor Sleep"), calming = true, group = FEATURED, guide = g("Before Sleep (4-7-8, slow)",
                listOf("Lie down with the lights low.", "Breathe in through the nose.", "Hold gently.", "Sigh out through the mouth, long and slow."),
                "May deepen the wind-down when ordinary 4-7-8 feels too quick.", HOLD_CARE, "can't sleep", "sleep", "bedtime", "night", "poor sleep")),
        single("bhramari", "Humming Bee", "Hum on the out-breath", SLEEP, r(1.0, 0.0, 2.0, 0.0), 4.0, 15, listOf(N, H, nose("Hmmm"), E),
            listOf("High Stress", "Before Sleep"), calming = true, guide = g("Bhramari",
                listOf("Sit tall, eyes closed; gently close the ears with the thumbs if you like.", "Breathe in through the nose.",
                    "Breathe out with a steady, low humming sound, lips closed.", "Feel the hum in the face and head."),
                "May calm the mind and ease a tension headache; humming may also help airflow in the nose.",
                "Skip it with an ear infection. Keep the hum soft.", "can't sleep", "stress", "headache", "hum", "bee", "bhramari")),
        single("udgeeth", "Om Breath", "Chant Om on a long out-breath", SLEEP, r(1.0, 0.0, 3.0, 0.0), 4.0, 15, listOf(N, H, mouth("Ommm"), E),
            listOf("Before Sleep", "Evening"), calming = true, guide = g("Udgeeth",
                listOf("Sit tall and relaxed.", "Breathe in deeply through the nose.", "Chant a long \"Ooo\" that closes into \"mmm\" as you breathe out."),
                "May slow breathing to about four a minute and bring a quiet mind.", SAFE_CARE, "evening", "low mood", "om", "chant", "udgeeth", "sleep")),
        // ---- Balance
        single("anulom_vilom", "Side-to-Side", "Alternate nostrils, no hold", BALANCE, r(1.0, 0.0, 1.0, 0.0), 4.0, 27, listOf(L, H, R, E),
            listOf("Exercise", "Daily Balance"), nostrils = NostrilPattern.ALTERNATE, calming = true, guide = g("Anulom Vilom",
                listOf("Right hand: fold the index and middle fingers in (Vishnu mudra).", "Close the right nostril with the thumb and breathe in through the left.",
                    "Close the left with the ring finger, open the right, breathe out.", "Breathe in through the right, swap, and keep alternating."),
                "May bring calm balance; a good cool-down after exercise.",
                "Practise only when both nostrils are clear. Press lightly; never block the nose hard.", "balance", "after exercise", "alternate nostril", "anulom")),
        single("nadi_shodhana", "Side-to-Side with Hold", "Alternate nostrils with a short hold", BALANCE, r(1.0, 1.0, 2.0, 0.0), 4.0, 20, listOf(L, H, R, E),
            listOf("Morning Rest", "Evening"), nostrils = NostrilPattern.ALTERNATE, calming = true, guide = g("Nadi Shodhana",
                listOf("Same hand position as Side-to-Side.", "Breathe in through one nostril.", "Close both and hold gently.",
                    "Breathe out through the other nostril, slowly.", "In through the side you just breathed out of."),
                "May steady attention and calm the mind.", HOLD_CARE, "balance", "morning", "evening", "nadi", "alternate nostril")),
        single("ujjayi", "Ocean Breath", "A soft ocean sound in the throat", BALANCE, r(1.0, 0.0, 1.5, 0.0), 4.0, 20, listOf(N, H, nose("Haaa"), E),
            listOf("Exercise", "Work Focus"), guide = g("Ujjayi",
                listOf("Breathe through the nose, mouth closed.", "Narrow the back of the throat slightly, as if fogging a mirror.",
                    "Let both breaths make a soft ocean sound."),
                "May help focus and slow the breath; often used in yoga and to cool down after exercise.",
                "Never strain the throat; the sound should be soft.", "focus", "after exercise", "ocean", "ujjayi", "yoga")),
        // ---- Cool or warm
        single("chandra_bhedana", "Cooling Left", "In through the left, out through the right", TEMPERATURE, r(1.0, 2.0, 2.0, 0.0), 4.0, 18, listOf(L, H, R, E),
            listOf("Before Sleep", "Cooling"), nostrils = NostrilPattern.LEFT_IN_RIGHT_OUT, calming = true, guide = g("Chandra Bhedana",
                listOf("Right hand in Vishnu mudra.", "Close the right nostril; breathe in through the left.", "Hold gently.", "Close the left; breathe out through the right."),
                "Traditionally cooling and calming; may help on hot days or before bed.",
                "Avoid when you feel cold or low. $HOLD_CARE", "hot", "feeling hot", "cool", "sleep", "chandra")),
        single("sheetali", "Cool Tongue", "Breathe in through a curled tongue", TEMPERATURE, r(1.0, 0.0, 2.0, 0.0), 4.0, 15, listOf(mouth("Sss"), H, N, E),
            listOf("Cooling"), calming = true, guide = g("Sheetali / Sitkari",
                listOf("Curl the tongue like a tube (or breathe through closed teeth if you can't).", "Breathe in slowly through it, feeling the cool air.",
                    "Close the mouth and breathe out through the nose."),
                "May cool you down on a hot day or after effort.",
                "Avoid with a cold, a sore throat or asthma, and in cold weather.", "hot", "feeling hot", "heat", "summer", "sheetali", "sitkari")),
        single("surya_bhedana", "Warming Right", "In through the right, out through the left", TEMPERATURE, r(1.0, 2.0, 2.0, 0.0), 4.0, 18, listOf(R, H, L, E),
            listOf("Morning Rest", "Pre-Workout"), avoidAtNight = true, avoidHighStress = true, guide = g("Surya Bhedana",
                listOf("Right hand in Vishnu mudra.", "Close the left nostril; breathe in through the right.", "Hold gently.", "Close the right; breathe out through the left."),
                "Traditionally warming and alerting; may help when you feel cold or sluggish.",
                "Avoid at night and with high blood pressure: it is stimulating.", "cold", "feeling cold", "warm", "sluggish", "surya")),
        // ---- Focus & quick reset
        single("box", "Four Corners", "Four equal sides: in, hold, out, rest", FOCUS, r(1.0, 1.0, 1.0, 1.0), 4.0, 20, listOf(N, H, N, E),
            listOf("Work Focus", "High Stress"), guide = g("Sama Vritti / box breathing",
                listOf("Breathe in through the nose.", "Hold, throat soft.", "Breathe out through the nose.", "Rest empty. All four sides take the same time."),
                "May steady attention and calm nerves before a task.", HOLD_CARE, "focus", "work", "exam", "meeting", "box", "sama vritti")),
        single("harmonic_retention", "Focus Holds", "In, long hold, out, short rest", FOCUS, r(1.0, 3.0, 2.0, 1.0), 3.5, 15, listOf(N, H, N, E),
            listOf("Work Focus", "Midday"), hasLongHold = true, guide = g("Harmonic retention",
                listOf("Breathe in through the nose.", "Hold calmly; keep the shoulders and face loose.", "Breathe out slowly.", "Rest briefly empty."),
                "May sharpen alertness for focused work.", HOLD_CARE, "focus", "concentrate", "work", "midday")),
        single("craving_reset", "Craving Reset", "Even in, hold, out to ride out an urge", FOCUS, r(1.0, 1.0, 1.0, 0.0), 5.0, 12, listOf(N, H, N, E),
            listOf("Impulse Control"), guide = g("Even 1 : 1 : 1",
                listOf("Notice the urge without acting on it.", "Breathe in, hold, breathe out, all the same length.", "Keep going until the urge fades."),
                "May help an urge pass; most cravings peak and fade within minutes.", SAFE_CARE, "craving", "urge", "smoking", "snack", "impulse")),
        single("habit_breaker", "Two-Minute Reset", "A short reset between tasks", FOCUS, r(1.0, 0.5, 1.25, 0.25), 4.0, 10, listOf(N, H, M, E),
            listOf("Quick Reset", "Office Break"), guide = g("Habit breaker",
                listOf("Stop what you are doing and sit back.", "Breathe in, a short hold, a longer out through the mouth, a short rest."),
                "May clear the head between tasks.", SAFE_CARE, "break", "office", "quick", "reset", "tired")),
        single("simha", "Lion's Release", "Mouth wide, tongue out, \"haaa\"", FOCUS, r(1.0, 0.0, 1.5, 0.0), 2.0, 8, listOf(N, H, BreathCue(MOUTH, "Haaa", tongueOut = true), E),
            listOf("Morning Rest"), avoidAtNight = true, guide = g("Simha",
                listOf("Sit, hands on knees, fingers spread.", "Breathe in through the nose.", "Open the mouth wide, stick the tongue out and breathe out with a strong \"haaa\"."),
                "May release jaw and face tension and lift a low mood.", SAFE_CARE, "jaw", "tension", "low mood", "feeling low", "lion", "simha")),
        // ---- Energy & advanced
        PranayamaPractice(MORNING, "Morning Wake-Up", "Quick breaths and box breathing in turns", FEATURED, PracticeKind.MULTI_STAGE,
            stages = listOf(
                BreathStage("Warm-up", 8, s(2.0, 0.0, 2.0, 0.0, 2.0), NOSE_CUES),
                BreathStage("Box 7", 2, s(7.0, 7.0, 7.0, 7.0, 2.0), BOX_CUES),
                BreathStage("Quick", 10, s(1.5, 0.0, 1.5, 0.0, 2.0), NOSE_CUES),
                BreathStage("Box 9", 3, s(9.0, 9.0, 9.0, 9.0, 2.0), BOX_CUES),
                BreathStage("Fast", 10, s(1.0, 0.0, 1.0, 0.0, 2.0), NOSE_CUES),
                BreathStage("Box 11", 2, s(11.0, 11.0, 11.0, 11.0, 2.0), BOX_CUES)
            ),
            defaultPasses = 2, defaultBaseInhaleSec = 2.0, tags = listOf("Morning Rest", "Morning Power"),
            avoidAtNight = true, avoidHighStress = true, hasLongHold = true, section = ENERGY, guide = g("Bright Morning (multi-stage)",
                listOf("Sit up after waking, before breakfast.", "Follow each stage: the pace changes between quick breaths and box breathing with holds.",
                    "Breathe through the nose; in the boxes, breathe out through the mouth."),
                "May wake you up and lift energy for the morning.", "Not at night or when stressed. $HOLD_CARE",
                "morning", "wake up", "energy", "tired", "sluggish")),
        PranayamaPractice("lung_builder", "Lung Builder", "Breaths that grow longer and fuller, stage by stage", CLASSICAL, PracticeKind.MULTI_STAGE,
            stages = listOf(
                BreathStage("Easy", 4, r(1.0, 0.5, 1.5, 0.0), NOSE_CUES),
                BreathStage("Deeper", 4, r(1.25, 0.75, 1.75, 0.0), NOSE_CUES),
                BreathStage("Full", 4, r(1.5, 1.0, 2.0, 0.0), NOSE_CUES),
                BreathStage("Fullest", 4, r(1.75, 1.25, 2.25, 0.0), NOSE_CUES)
            ),
            defaultPasses = 1, defaultBaseInhaleSec = 4.0, tags = listOf("Morning Rest", "Exercise"), section = ENERGY,
            guide = g("Deep breathing with gentle holds (Dirgha + Antara Kumbhaka)",
                listOf("Sit tall so the chest and belly can open.", "Breathe in through the nose, filling belly, then ribs, then upper chest.",
                    "Hold gently at the top without strain.", "Breathe out slowly through the nose, emptying fully.",
                    "Each stage is a little longer; add rounds as it gets easy."),
                "May strengthen the breathing muscles and help the chest feel more open; regular deep breathing is linked with better lung function, though it cannot repair damaged lungs.",
                HOLD_CARE, "lung", "lungs", "lung capacity", "chest", "deep breathing", "stamina")),
        PranayamaPractice("three_speed", "Three-Speed Rhythm", "Slow, then medium, then brisk", CLASSICAL, PracticeKind.MULTI_STAGE,
            stages = listOf(
                BreathStage("Slow", 20, s(4.0, 0.0, 4.0, 0.0, 4.0), NOSE_CUES),
                BreathStage("Medium", 20, s(2.0, 0.0, 2.0, 0.0, 4.0), NOSE_CUES),
                BreathStage("Brisk", 40, s(1.0, 0.0, 1.0, 0.0, 4.0), NOSE_CUES)
            ),
            defaultPasses = 1, defaultBaseInhaleSec = 4.0, tags = listOf("Morning Rest"),
            avoidAtNight = true, avoidHighStress = true, section = ENERGY, guide = g("Rhythmic 3-speed",
                listOf("Breathe through the nose, even in and out.", "The pace doubles twice; keep the breaths small when it is fast."),
                "May warm you up on a cold morning.", "Not at night or when stressed. Stop if dizzy.", "cold", "feeling cold", "morning", "warm up")),
        PranayamaPractice("bhastrika", "Bellows Breath", "Strong, even breaths in and out", CLASSICAL, PracticeKind.MULTI_STAGE,
            stages = listOf(
                BreathStage("Bellows", 20, r(1.0, 0.0, 1.0, 0.0), listOf(nose("In"), H, nose("Out"), E)),
                BreathStage("Rest", 5, r(3.0, 0.0, 3.0, 0.0), NOSE_CUES)
            ),
            defaultPasses = 3, defaultBaseInhaleSec = 1.0, tags = listOf("Pre-Workout", "Morning Power"),
            avoidAtNight = true, avoidHighStress = true, section = ENERGY, advanced = true, guide = g("Bhastrika",
                listOf("Sit tall, hands on knees, empty stomach.", "Breathe in and out through the nose forcefully and evenly, about one second each.",
                    "After each round, breathe slowly and normally to rest."),
                "May warm you and lift low energy.", STRONG_CARE, "cold", "feeling cold", "energy", "low energy", "bhastrika", "bellows")),
        PranayamaPractice("kapalabhati", "Skull-Shining", "Short sharp puffs out, passive in", CLASSICAL, PracticeKind.MULTI_STAGE,
            stages = listOf(
                BreathStage("Puffs", 30, r(0.5, 0.0, 0.5, 0.0), listOf(nose("In"), H, nose("Puff"), E)),
                BreathStage("Rest", 5, r(3.0, 0.0, 3.0, 0.0), NOSE_CUES)
            ),
            defaultPasses = 3, defaultBaseInhaleSec = 1.0, tags = listOf("Morning Power"),
            avoidAtNight = true, avoidHighStress = true, section = ENERGY, advanced = true, guide = g("Kapalabhati",
                listOf("Sit tall, empty stomach.", "Pull the belly in sharply to puff air out of the nose.",
                    "Let the in-breath happen by itself.", "Rest with slow breaths between rounds."),
                "May bring alertness in the morning.", STRONG_CARE, "morning", "sluggish", "alert", "kapalabhati")),
        // The owner's own rhythm, confirmed by him on 18 Dec 2026: seconds, no holds, 2 rounds, then 10 slow breaths.
        PranayamaPractice(SUDARSHAN_KRIYA, "Sudarshan Kriya", "Slow, medium and fast, with no holds", CLASSICAL, PracticeKind.MULTI_STAGE,
            stages = listOf(
                BreathStage("Slow", 15, s(5.0, 0.0, 5.0, 0.0, 5.0), NOSE_CUES),
                BreathStage("Medium", 14, s(3.0, 0.0, 3.0, 0.0, 5.0), NOSE_CUES),
                BreathStage("Fast", 14, s(1.0, 0.0, 1.0, 0.0, 5.0), NOSE_CUES)
            ),
            finish = BreathStage("Slow finish", 10, s(5.0, 0.0, 5.0, 0.0, 5.0), NOSE_CUES),
            defaultPasses = 2, defaultBaseInhaleSec = 5.0, tags = listOf("Morning Rest", "Daily Balance"),
            avoidAtNight = true, avoidHighStress = true, section = ENERGY, guide = g("Rhythmic breathing, SKY",
                listOf("Breathe through the nose, without holding.", "Keep the shoulders loose and the breaths even.", "In the fast part, keep the breaths small and easy."),
                "Used for stress, low mood and poor sleep.", KRIYA_CARE, "stress", "low mood", "feeling low", "sleep", "morning", "energy", "sky", "sudarshan", "kriya", "art of living"))
    )

    const val PACE_TEST = "pace_test"

    // Two minutes at each pace, the out-breath a little longer: the paces of resonance-breathing tests (Lehrer & Gevirtz 2014).
    private fun pace(bpm: Double, breaths: Int) = BreathStage("$bpm a minute", breaths, s(24.0 / bpm, 0.0, 36.0 / bpm, 0.0, 1.0), NOSE_CUES)

    /** Ten minutes that find the pace the heart answers most. Started from Best pace; not one of the listed practices. */
    val paceTest: PranayamaPractice = PranayamaPractice(PACE_TEST, "Best pace test", "Five paces, two minutes each", GOAL, PracticeKind.MULTI_STAGE,
        stages = listOf(pace(6.5, 13), pace(6.0, 12), pace(5.5, 11), pace(5.0, 10), pace(4.5, 9)),
        defaultBaseInhaleSec = 1.0, tags = emptyList(), calming = true, section = PracticeSection.CALM,
        guide = g("Resonance pace test", listOf("Sit quietly with the watch snug on your wrist.", "Follow the guide; the pace slows every two minutes."),
            "Shows which slow pace moves your heart rate most.", SAFE_CARE))

    fun byId(id: String): PranayamaPractice? = if (id == PACE_TEST) paceTest else all.firstOrNull { it.id == id }

    fun inSection(section: PracticeSection) = all.filter { it.section == section }

    /** Search by situation, name, old name or benefit. Each word must match somewhere. */
    fun search(query: String): List<PranayamaPractice> {
        val words = query.lowercase().split(' ', ',').map { it.trim() }.filter { it.length >= 2 }
        if (words.isEmpty()) return all
        return all.filter { p ->
            val hay = buildString {
                append(p.name).append(' ').append(p.subtitle).append(' ').append(p.tags.joinToString(" "))
                p.guide?.let { append(' ').append(it.traditionalName).append(' ').append(it.benefits).append(' ').append(it.searchWords.joinToString(" ")) }
            }.lowercase().replace("'", "")
            words.all { w -> w.replace("'", "") in hay }
        }
    }
}
