package com.pulsehrv.app.mobile.pranayama

import com.pulsehrv.app.mobile.pranayama.Finger.*
import com.pulsehrv.app.mobile.pranayama.HandDiagram.OneHand
import com.pulsehrv.app.mobile.pranayama.HandDiagram.TwoHands
import com.pulsehrv.app.mobile.pranayama.MudraCategory.*

/** The 30 hand positions (mudras). Tag weights use the same words as the breathing practices' tags. */
object MudraCatalog {
    private fun w(vararg p: Pair<String, Double>) = mapOf(*p)
    private const val SLEEP = "Before Sleep"
    private const val POOR_SLEEP = "Poor Sleep"
    private const val STRESS = "High Stress"
    private const val ANXIETY = "Anxiety"
    private const val FOCUS = "Work Focus"
    private const val MORNING = "Morning Rest"
    private const val POWER = "Morning Power"
    private const val EXERCISE = "Exercise"
    private const val EVENING = "Evening"
    private const val WIND = "Wind Down"
    private const val IMPULSE = "Impulse Control"
    private const val DIP = "Afternoon Dip"
    private const val BALANCE = "Daily Balance"
    private const val QUICK = "Quick Reset"

    val all: List<Mudra> = listOf(
        Mudra("gyan", "Gyan Mudra", "Focus, calm, anxiety relief", FOCUS_CLARITY,
            listOf("Touch the tip of your index finger to the tip of your thumb.", "Keep the other three fingers straight and relaxed."),
            OneHand(touchThumb = setOf(INDEX)), w(FOCUS to 1.0, ANXIETY to 0.8, STRESS to 0.6, BALANCE to 0.6, QUICK to 0.5)),
        Mudra("vayu", "Vayu Mudra", "Calms a racing mind and restlessness", CALM_SLEEP,
            listOf("Fold your index finger so its tip rests at the base of the thumb.", "Press the thumb gently over the folded finger; others straight."),
            OneHand(foldedUnderThumb = setOf(INDEX)), w(ANXIETY to 1.0, STRESS to 0.9, SLEEP to 0.7, POOR_SLEEP to 0.7, WIND to 0.6)),
        Mudra("shunya", "Shunya Mudra", "Head and ear tension, deep stillness", CALM_SLEEP,
            listOf("Fold your middle finger to the base of the thumb.", "Press the thumb gently over it; keep the other fingers straight."),
            OneHand(foldedUnderThumb = setOf(MIDDLE)), w(WIND to 0.7, EVENING to 0.6, STRESS to 0.5)),
        Mudra("prithvi", "Prithvi Mudra", "Grounding, stability, recovery", HEART_RECOVERY,
            listOf("Touch the tip of your ring finger to the tip of your thumb.", "Keep the other fingers straight."),
            OneHand(touchThumb = setOf(RING)), w(EXERCISE to 0.9, BALANCE to 0.7, ANXIETY to 0.5)),
        Mudra("varun", "Varun Mudra", "Cooling and post-exercise recovery", HEART_RECOVERY,
            listOf("Touch the tip of your little finger to the tip of your thumb.", "Keep the other fingers straight."),
            OneHand(touchThumb = setOf(LITTLE)), w(EXERCISE to 0.8, "Cooling" to 1.0)),
        Mudra("surya", "Surya Mudra", "Morning fire, sluggishness", ENERGY,
            listOf("Fold your ring finger to the base of the thumb.", "Press the thumb gently over it; others straight."),
            OneHand(foldedUnderThumb = setOf(RING)), w(MORNING to 0.9, POWER to 1.0, DIP to 0.6, "Pre-Workout" to 0.6),
            avoidAtNight = true, avoidHighStress = true),
        Mudra("prana", "Prana Mudra", "Vitality and morning energy", ENERGY,
            listOf("Touch the tips of your ring and little fingers to the thumb tip.", "Keep index and middle fingers straight."),
            OneHand(touchThumb = setOf(RING, LITTLE)), w(MORNING to 1.0, POWER to 1.0, DIP to 0.8, "Pre-Workout" to 0.7), avoidAtNight = true),
        Mudra("apana", "Apana Mudra", "Grounding, letting go of cravings", DIGESTION_DETOX,
            listOf("Touch the tips of your middle and ring fingers to the thumb tip.", "Keep index and little fingers straight."),
            OneHand(touchThumb = setOf(MIDDLE, RING)), w(IMPULSE to 1.0, BALANCE to 0.5)),
        Mudra("apana_vayu", "Apana Vayu Mudra", "Heart recovery, stress spikes", HEART_RECOVERY,
            listOf("Fold your index finger to the base of the thumb.", "Touch the middle and ring fingertips to the thumb tip; little finger straight."),
            OneHand(touchThumb = setOf(MIDDLE, RING), foldedUnderThumb = setOf(INDEX)), w(STRESS to 1.0, EXERCISE to 0.8, ANXIETY to 0.7)),
        Mudra("linga", "Linga Mudra", "Warmth and morning vitality", ENERGY,
            listOf("Interlock the fingers of both hands.", "Keep the left thumb upright, circled by the right thumb and index."),
            TwoHands.THUMB_UP_CLASP, w(MORNING to 0.8, POWER to 0.9), avoidAtNight = true, avoidHighStress = true),
        Mudra("shankh", "Shankh Mudra", "Throat and calm; pairs with humming and Om", CALM_SLEEP,
            listOf("Wrap the right fingers around the left thumb.", "Touch the right thumb to the left middle fingertip, like a shell."),
            TwoHands.THUMB_WRAPPED, w(SLEEP to 0.7, EVENING to 0.7, STRESS to 0.5)),
        Mudra("sahaja_shankh", "Sahaja Shankh Mudra", "Gentle calming, afternoon reset", STRESS_RELIEF,
            listOf("Interlace the fingers with the palms pressed together.", "Lay both thumbs side by side on the index fingers."),
            TwoHands.INTERLACED_STEEPLE, w(DIP to 0.9, QUICK to 0.6, STRESS to 0.5)),
        Mudra("surabhi", "Surabhi Mudra", "Mental clarity and balance", FOCUS_CLARITY,
            listOf("Touch each little finger to the other hand's ring finger.", "Touch each index finger to the other hand's middle finger; thumbs apart."),
            TwoHands.FINGERTIPS_TOUCH, w(FOCUS to 0.7, BALANCE to 0.8)),
        Mudra("hakini", "Hakini Mudra", "Concentration and memory", FOCUS_CLARITY,
            listOf("Bring all ten fingertips together, palms apart.", "Rest the hands in front of your chest and look slightly up."),
            TwoHands.FINGERTIPS_TOUCH, w(FOCUS to 1.0, "Midday" to 0.7, QUICK to 0.5)),
        Mudra("shakti", "Shakti Mudra", "Deep sleep and relaxation", CALM_SLEEP,
            listOf("Tuck each thumb into its palm and fold index and middle fingers over it.", "Press the ring and little fingertips of both hands together."),
            TwoHands.PALMS_TOGETHER, w(SLEEP to 1.0, POOR_SLEEP to 1.0, WIND to 0.8, EVENING to 0.6)),
        Mudra("kubera", "Kubera Mudra", "Intention and clear focus", FOCUS_CLARITY,
            listOf("Touch the thumb, index and middle fingertips together.", "Fold the ring and little fingers into the palm."),
            OneHand(touchThumb = setOf(INDEX, MIDDLE), foldedInPalm = setOf(RING, LITTLE)), w(FOCUS to 0.8, "Midday" to 0.5)),
        Mudra("rudra", "Rudra Mudra", "Strength against dizziness and fatigue", ENERGY,
            listOf("Touch the thumb, index and ring fingertips together.", "Keep the middle and little fingers straight."),
            OneHand(touchThumb = setOf(INDEX, RING)), w(DIP to 0.8, MORNING to 0.6)),
        Mudra("garuda", "Garuda Mudra", "Circulation, invigorating", ENERGY,
            listOf("Cross your hands at the wrists, palms facing you.", "Hook the thumbs together and spread the fingers like wings."),
            TwoHands.CROSSED_WRISTS, w(MORNING to 0.7, "Pre-Workout" to 0.6), avoidAtNight = true),
        Mudra("pushan", "Pushan Mudra", "After-meal balance", DIGESTION_DETOX,
            listOf("Right hand: thumb, index and middle tips touch; others straight.", "Left hand: thumb, middle and ring tips touch; others straight."),
            OneHand(touchThumb = setOf(INDEX, MIDDLE)), w(DIP to 0.6, BALANCE to 0.5)),
        Mudra("mukula", "Mukula Mudra", "Restful, focused healing", HEART_RECOVERY,
            listOf("Bring all four fingertips to the thumb tip, like a bud.", "Rest the hand lightly, wrist relaxed."),
            OneHand(touchThumb = setOf(INDEX, MIDDLE, RING, LITTLE)), w(EXERCISE to 0.5, WIND to 0.5)),
        Mudra("dhyana", "Dhyana Mudra", "Deep meditation, bedtime stillness", CALM_SLEEP,
            listOf("Rest the right hand in the left palm, both facing up.", "Let the thumb tips touch lightly."),
            TwoHands.CUPPED, w(SLEEP to 0.9, EVENING to 0.8, WIND to 0.8)),
        Mudra("anjali", "Anjali Mudra", "Centering and emotional balance", STRESS_RELIEF,
            listOf("Press the palms together in front of the chest.", "Thumbs rest lightly on the breastbone."),
            TwoHands.PALMS_TOGETHER, w(BALANCE to 0.8, ANXIETY to 0.6, QUICK to 0.6)),
        Mudra("uttara_bodhi", "Uttara Bodhi Mudra", "Clarity, lifts mental fatigue", FOCUS_CLARITY,
            listOf("Interlace the fingers with the index fingers pointing up and touching.", "Point the thumbs down with the tips touching."),
            TwoHands.INTERLACED_STEEPLE, w(FOCUS to 0.9, DIP to 0.8)),
        Mudra("bhairav", "Bhairav Mudra", "Equilibrium, meditative calm", STRESS_RELIEF,
            listOf("Rest the right hand in the left palm, both facing up.", "Let the hands sit in the lap, thumbs apart."),
            TwoHands.CUPPED, w(EVENING to 0.7, STRESS to 0.6, BALANCE to 0.6)),
        Mudra("akash", "Akash Mudra", "Lightness, space, stress release", STRESS_RELIEF,
            listOf("Touch the tip of your middle finger to the tip of your thumb.", "Keep the other fingers straight."),
            OneHand(touchThumb = setOf(MIDDLE)), w(STRESS to 0.7, ANXIETY to 0.6)),
        Mudra("matangi", "Matangi Mudra", "Inner harmony, eases jaw and belly tension", STRESS_RELIEF,
            listOf("Interlace the fingers in front of the upper belly.", "Point both middle fingers up, tips touching."),
            TwoHands.INTERLACED_STEEPLE, w(STRESS to 0.7, EVENING to 0.5)),
        Mudra("ksepana", "Ksepana Mudra", "Letting go of stress, evening release", STRESS_RELIEF,
            listOf("Interlace the fingers with the index fingers straight and touching.", "Point the index fingers down; thumbs crossed."),
            TwoHands.INTERLACED_POINT_DOWN, w(EVENING to 0.9, WIND to 0.8, STRESS to 0.6)),
        Mudra("mahasirs", "Mahasirs Mudra", "Headache and screen eye-strain", FOCUS_CLARITY,
            listOf("Touch the thumb, index and middle tips; fold the ring finger to the thumb base.", "Keep the little finger straight."),
            OneHand(touchThumb = setOf(INDEX, MIDDLE), foldedUnderThumb = setOf(RING)), w(FOCUS to 0.7, "Office Break" to 1.0, DIP to 0.6)),
        Mudra("tse", "Tse Mudra", "Lifts low mood, emotional calm", STRESS_RELIEF,
            listOf("Place the thumb tip at the base of the little finger.", "Close the fingers gently over the thumb."),
            OneHand(foldedInPalm = setOf(INDEX, MIDDLE, RING, LITTLE), thumbTucked = true), w(ANXIETY to 0.7, IMPULSE to 0.5)),
        Mudra("vishnu", "Vishnu (Nasagra) Mudra", "Hand position for alternate-nostril breathing", FOCUS_CLARITY,
            listOf("Right hand: fold the index and middle fingers into the palm.", "Close the right nostril with the thumb, the left with the ring and little fingers."),
            OneHand(foldedInPalm = setOf(INDEX, MIDDLE)), w(BALANCE to 0.5))
    )

    /** Practices that need a free hand on the nose use Vishnu Mudra; humming and Om pair with Shankh. */
    const val VISHNU = "vishnu"
    const val SHANKH = "shankh"

    fun byId(id: String): Mudra? = all.firstOrNull { it.id == id }
}
