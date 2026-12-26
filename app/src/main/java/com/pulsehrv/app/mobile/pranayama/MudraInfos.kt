package com.pulsehrv.app.mobile.pranayama

/**
 * The page behind each mudra: benefits (as used in yoga tradition), how to do it, and restrictions.
 * [touch] is where the fingertips meet in its picture (0..1 across and down); null when there is no single point.
 */
data class MudraInfo(
    val use: String, val benefits: List<String>, val howTo: List<String>, val restrictions: List<String>, val touch: Pair<Float, Float>? = null
)

/** Texts of the approved mudra pages (screens 17 and 18). No research is shown here, by the owner's decision. */
object MudraInfos {
    private const val CARE = "Keep the fingers relaxed. Stop if the hand hurts, and take care with arthritis or a hand injury."
    private const val NOT_NIGHT = "Not close to bedtime: it is traditionally seen as energising."
    private const val SIT = "Sit comfortably with the shoulders loose."
    private const val BREATHE = "Breathe slowly for 5 to 15 minutes."
    /** The steps that are the same for every hand position. */
    val GENERAL = setOf(SIT, BREATHE)
    private fun how(vararg steps: String) = listOf(SIT) + steps + BREATHE

    private val all: Map<String, MudraInfo> = mapOf(
        "gyan" to MudraInfo("Focus and calm", listOf("Focus and a clear mind", "Calm before meditation", "Easing worry"),
            how("Touch the tip of your index finger to the tip of your thumb.",
                "Keep the other three fingers straight and relaxed."),
            listOf(CARE), 0.54f to 0.26f),
        "surabhi" to MudraInfo("Clarity and balance", listOf("Mental clarity", "A feeling of balance"),
            how("Touch each little finger to the other hand’s ring finger.",
                "Touch each index finger to the other hand’s middle finger, thumbs apart."),
            listOf(CARE)),
        "hakini" to MudraInfo("Concentration and memory", listOf("Concentration", "Remembering something"),
            how("Bring all ten fingertips together, palms apart.",
                "Rest the hands in front of your chest and look slightly up."),
            listOf(CARE), 0.5f to 0.2f),
        "kubera" to MudraInfo("Intention and focus", listOf("A clear intention", "Confidence before a task"),
            how("Touch the thumb, index and middle fingertips together.",
                "Fold the ring and little fingers into the palm."),
            listOf(CARE), 0.66f to 0.26f),
        "uttara_bodhi" to MudraInfo("Clarity, mental tiredness", listOf("A fresh mind", "Courage before a decision"),
            how("Interlace the fingers, with the index fingers pointing up and touching.",
                "Point the thumbs down with the tips touching."),
            listOf(CARE), 0.5f to 0.18f),
        "udana" to MudraInfo("Clear voice, confidence", listOf("A clear voice", "Steady focus"),
            how("Touch the tips of your index, middle and ring fingers to the tip of your thumb.",
                "Keep the little finger straight."),
            listOf(CARE), 0.54f to 0.44f),
        "vishnu" to MudraInfo("For alternate nostril breathing", listOf("Opening and closing the nostrils gently", "Used in Side-to-Side, Cooling Left and Warming Right"),
            how("Right hand: fold the index and middle fingers into the palm.",
                "Close the right nostril with the thumb, the left with the ring and little fingers."),
            listOf("Press lightly. Never block the nose hard.", CARE)),
        "vayu" to MudraInfo("A racing mind, restlessness", listOf("Settling a racing mind", "Easing restlessness"),
            how("Fold your index finger so its tip rests at the base of the thumb.",
                "Press the thumb gently over the folded finger, others straight."),
            listOf(CARE), 0.57f to 0.41f),
        "shunya" to MudraInfo("Head and ear tension, stillness", listOf("Ease around the head and ears", "Deep stillness"),
            how("Fold your middle finger to the base of the thumb.",
                "Press the thumb gently over it. Keep the other fingers straight."),
            listOf("See a doctor about ear pain, hearing loss or vertigo.", CARE), 0.47f to 0.42f),
        "shankh" to MudraInfo("Throat and calm", listOf("A calm throat and voice", "Goes well with humming and Om"),
            how("Wrap the right fingers around the left thumb.",
                "Touch the right thumb to the left middle fingertip, like a shell."),
            listOf(CARE), 0.53f to 0.15f),
        "shakti" to MudraInfo("Sleep and relaxation", listOf("Relaxing before sleep", "Letting go of tension"),
            how("Tuck each thumb into its palm and fold the index and middle fingers over it.",
                "Press the ring and little fingertips of both hands together."),
            listOf(CARE), 0.5f to 0.13f),
        "dhyana" to MudraInfo("Meditation, bedtime stillness", listOf("Deep meditation", "Stillness before bed"),
            how("Rest the right hand in the left palm, both facing up.",
                "Let the thumb tips touch lightly."),
            listOf(CARE), 0.5f to 0.34f),
        "adi" to MudraInfo("Calm nerves, deeper breath", listOf("Calming the nerves", "A deeper, quieter breath"),
            how("Tuck the thumb into the palm, tip at the base of the little finger.",
                "Close the fingers gently over the thumb."),
            listOf(CARE), 0.47f to 0.42f),
        "yoni" to MudraInfo("Turning inward, quiet", listOf("Turning attention inward", "Deep quiet"),
            how("Interlace the middle, ring and little fingers. The index fingertips touch, pointing away.",
                "The thumbs touch and point up, making a diamond shape."),
            listOf(CARE), 0.5f to 0.2f),
        "anjali" to MudraInfo("Centring, emotional balance", listOf("Feeling centred", "Gratitude and respect"),
            how("Press the palms together in front of the chest.",
                "Rest the thumbs lightly on the breastbone."),
            listOf(CARE), 0.49f to 0.1f),
        "bhairav" to MudraInfo("Balance, meditative calm", listOf("An even, balanced mood", "Calm for meditation"),
            how("Rest the right hand in the left palm, both facing up.",
                "Let the hands sit in the lap, thumbs apart."),
            listOf(CARE)),
        "akash" to MudraInfo("Lightness, releasing stress", listOf("A feeling of lightness", "Letting go of stress"),
            how("Touch the tip of your middle finger to the tip of your thumb.",
                "Keep the other fingers straight."),
            listOf(CARE), 0.65f to 0.36f),
        "kaleshwara" to MudraInfo("Agitation, changing habits", listOf("Calming agitation", "Support when changing a habit"),
            how("Touch the middle fingertips together, and the first two joints of the index fingers.",
                "The thumbs touch and point to the chest. Curl the other fingers in."),
            listOf(CARE), 0.5f to 0.13f),
        "prithvi" to MudraInfo("Grounding, recovery", listOf("Stability and grounding", "Recovering strength"),
            how("Touch the tip of your ring finger to the tip of your thumb.",
                "Keep the other fingers straight."),
            listOf(CARE), 0.5f to 0.35f),
        "varun" to MudraInfo("Cooling, after exercise", listOf("A cool, fresh feeling", "Recovering after exercise"),
            how("Touch the tip of your little finger to the tip of your thumb.",
                "Keep the other fingers straight."),
            listOf(CARE), 0.43f to 0.54f),
        "apana_vayu" to MudraInfo("Calm after a stress spike", listOf("Settling after sudden stress", "A calm feeling in the chest"),
            how("Fold your index finger to the base of the thumb.",
                "Touch the middle and ring fingertips to the thumb tip, little finger straight."),
            listOf("Chest pain is an emergency: call 112 at once. This mudra does not treat a heart attack.", CARE), 0.63f to 0.42f),
        "vyana" to MudraInfo("Steady energy", listOf("Steady energy through the day", "A feeling of good circulation"),
            how("Touch the tips of your index and middle fingers to the tip of your thumb.",
                "Keep the ring and little fingers straight."),
            listOf(CARE), 0.52f to 0.47f),
        "padma" to MudraInfo("Opening the chest, warmth", listOf("An open, warm feeling in the chest", "Kindness and calm"),
            how("Join the heels of the hands at the chest, thumbs and little fingers touching.",
                "Spread the other fingers open like a lotus."),
            listOf(CARE), 0.49f to 0.31f),
        "surya" to MudraInfo("Morning energy", listOf("Warmth on a cold morning", "Feeling less sluggish"),
            how("Fold your ring finger to the base of the thumb.",
                "Press the thumb gently over it, others straight."),
            listOf(NOT_NIGHT, "Not when you feel hot or very stressed.", CARE), 0.5f to 0.45f),
        "prana" to MudraInfo("Vitality and morning energy", listOf("Fresh energy", "Feeling less tired"),
            how("Touch the tips of your ring and little fingers to the thumb tip.",
                "Keep the index and middle fingers straight."),
            listOf(NOT_NIGHT, CARE), 0.61f to 0.39f),
        "linga" to MudraInfo("Warmth and vitality", listOf("Warmth", "Morning vitality"),
            how("Interlock the fingers of both hands.",
                "Keep the left thumb upright, circled by the right thumb and index finger."),
            listOf(NOT_NIGHT, "Not when you feel hot, feverish or very stressed.", CARE)),
        "rudra" to MudraInfo("Tiredness, inner strength", listOf("Inner strength", "Feeling less tired"),
            how("Touch the thumb, index and ring fingertips together.",
                "Keep the middle and little fingers straight."),
            listOf(NOT_NIGHT, "See a doctor if you often feel dizzy.", CARE), 0.48f to 0.33f),
        "apana" to MudraInfo("Grounding, letting go of cravings", listOf("Comfortable digestion", "Letting go of cravings"),
            how("Touch the tips of your middle and ring fingers to the thumb tip.",
                "Keep the index and little fingers straight."),
            listOf(CARE), 0.57f to 0.4f),
        "pushan" to MudraInfo("After a meal", listOf("Comfort after a meal", "Receiving and letting go"),
            how("Right hand: thumb, index and middle tips touch, others straight.",
                "Left hand: thumb, middle and ring tips touch, others straight."),
            listOf(CARE)),
        "jalodar_nashak" to MudraInfo("Bloating", listOf("Easing a bloated feeling", "Lightness"),
            how("Fold your little finger to the base of the thumb.",
                "Press the thumb gently over it. Keep the other fingers straight."),
            listOf("See a doctor about swelling of the legs or belly.", CARE), 0.45f to 0.46f),
        "samana" to MudraInfo("Digestion and balance", listOf("Digestion", "Overall balance"),
            how("Bring all four fingertips to meet the tip of your thumb.",
                "Rest the hands on your knees, fingertips together."),
            listOf(CARE), 0.57f to 0.22f)
    )

    fun of(mudraId: String): MudraInfo? = all[mudraId]

    /** The order of the six groups on the Mudras page. */
    val groups = listOf(MudraCategory.FOCUS_CLARITY, MudraCategory.CALM_SLEEP, MudraCategory.STRESS_RELIEF,
        MudraCategory.HEART_RECOVERY, MudraCategory.ENERGY, MudraCategory.DIGESTION_DETOX)

    /** Mudras of one group, in page order. */
    fun inGroup(c: MudraCategory): List<Mudra> = all.keys.mapNotNull { MudraCatalog.byId(it) }.filter { it.category == c }
}
