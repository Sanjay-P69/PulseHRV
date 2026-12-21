package com.pulsehrv.app.mobile.pranayama

/** How strong the research behind an exercise is, in plain words. */
enum class Evidence(val text: String) {
    GOOD("Good evidence: more than one trial, or a large review."),
    SOME("Some evidence: one trial, or small or mixed studies."),
    LITTLE("Little evidence so far."),
    NONE("Not studied yet.")
}

data class Reference(val title: String, val url: String)

/** The page behind each breathing exercise: benefits, how to do it, what research shows, and restrictions. */
data class ExerciseInfo(
    val otherName: String, val goodFor: String, val benefits: List<String>, val howTo: List<String>,
    val evidence: Evidence, val research: String, val references: List<Reference>, val restrictions: List<String>
) {
    /** True only when a listed study tested this exercise itself; a study of something like it does not count (owner, 21 Dec). */
    val studiedItself: Boolean get() = evidence != Evidence.NONE && references.isNotEmpty() &&
        NOT_ITSELF.none { research.contains(it, ignoreCase = true) }

    private companion object {
        val NOT_ITSELF = listOf("not listed in a study", "exact exercise was not tested", "slower form is not listed", "almost no direct research")
    }
}

/** Texts and sources of the approved exercise pages (screens 14 to 16). Nothing here claims to cure an illness. */
object ExerciseInfos {
    private const val DIZZY = "Stop and breathe normally if you feel dizzy or short of breath."
    private const val HOLD = "Holding the breath raises blood pressure while it lasts. With high blood pressure, heart disease or pregnancy, skip the hold unless your doctor agrees."
    private const val NIGHT = "Not late in the evening, and not when you are very stressed: it is stimulating."

    private val refs = mapOf(
        "slow" to Reference("Slow breathing: review of 31 studies, Mindfulness 2024", "https://link.springer.com/article/10.1007/s12671-023-02294-2"),
        "sigh" to Reference("One-month trial of breathing exercises, Cell Reports Medicine 2023", "https://pubmed.ncbi.nlm.nih.gov/36630953/"),
        "478" to Reference("4-7-8 breathing in 43 young adults, Physiological Reports 2022", "https://pmc.ncbi.nlm.nih.gov/articles/PMC9277512"),
        "box" to Reference("Box, 4-7-8 and six breaths compared, Appl. Psychophysiology and Biofeedback 2025", "https://pubmed.ncbi.nlm.nih.gov/39864026/"),
        "bee" to Reference("Bhramari: review, J. of Traditional and Complementary Medicine 2018", "https://pubmed.ncbi.nlm.nih.gov/29321984/"),
        "bee2" to Reference("Bhramari: literature review, Indian J. of Physiology and Pharmacology 2024", "https://ijpp.com/?p=4888"),
        "bp" to Reference("Blood pressure during breathing practices, 2021", "https://pmc.ncbi.nlm.nih.gov/articles/PMC8191218"),
        "om" to Reference("Om chanting for 5 minutes, 2022", "https://pubmed.ncbi.nlm.nih.gov/35444369/"),
        "om2" to Reference("Om chanting and Yoga Nidra trial, 80 people", "https://www.degruyterbrill.com/document/doi/10.1515/jbcpp-2022-0122"),
        "anb" to Reference("Alternate nostril breathing: review of 16 studies, Complementary Medicine Research 2024", "https://karger.com/cmr/article/31/5/449/910373/"),
        "uj" to Reference("Yogic slow breathing in beginners, 2013", "https://pubmed.ncbi.nlm.nih.gov/23710236/"),
        "lr" to Reference("Left and right nostril breathing compared, 2014", "https://pubmed.ncbi.nlm.nih.gov/25035609/"),
        "left" to Reference("Left nostril breathing in high blood pressure, Int. J. of Yoga 2012", "https://pubmed.ncbi.nlm.nih.gov/22869993/"),
        "right" to Reference("Right nostril breathing in 110 volunteers, 2024", "https://pmc.ncbi.nlm.nih.gov/articles/PMC11042120/"),
        "cool" to Reference("Sheetali and Sheetkari trial, Integrative Medicine", "https://pmc.ncbi.nlm.nih.gov/articles/PMC6438091"),
        "smoke" to Reference("Yogic breathing and cigarette craving, Psychopharmacology 2013", "https://link.springer.com/content/pdf/10.1007%2Fs00213-012-2876-9.pdf"),
        "lion" to Reference("Lion's breath, Cleveland Clinic 2023", "https://health.clevelandclinic.org/lions-breath"),
        "lung" to Reference("Pranayama: systematic review, Int. J. of Yoga 2020", "https://pubmed.ncbi.nlm.nih.gov/32669763/"),
        "fast" to Reference("Fast and slow pranayama trial, 2014", "https://pubmed.ncbi.nlm.nih.gov/24596711/"),
        "safe" to Reference("Yoga precautions in high blood pressure", "https://pmc.ncbi.nlm.nih.gov/articles/PMC10989416/table/T3"),
        "harm" to Reference("Reported injuries from yoga, PLOS ONE 2013", "https://pmc.ncbi.nlm.nih.gov/articles/PMC3797727"),
        "sk1" to Reference("Trial in 129 doctors, JAMA Network Open 2024", "https://pmc.ncbi.nlm.nih.gov/articles/PMC10831575"),
        "sk2" to Reference("Trial in 69 students, 2020", "https://pubmed.ncbi.nlm.nih.gov/32667254/"),
        "sk3" to Reference("Trial in 85 veterans with PTSD, BMJ Open 2022", "https://pubmed.ncbi.nlm.nih.gov/36008059/"),
        "sk4" to Reference("Pranayama for mental disorders: review, Frontiers in Psychiatry 2025", "https://www.frontiersin.org/journals/psychiatry/articles/10.3389/fpsyt.2025.1616996/pdf"),
        "sk5" to Reference("Medical form for Sudarshan Kriya courses", "https://cdn-secure.retreat.guru/wp-content/uploads/sites/230/2017/01/MIF-English.pdf")
    )
    private fun refs(vararg keys: String) = keys.map { refs.getValue(it) }

    private val all: Map<String, ExerciseInfo> = mapOf(
        "calm_six" to ExerciseInfo(
            "Coherent breathing", "Stress, before a reading",
            listOf("Raises HRV during and right after practice", "Can lower the upper blood pressure a little", "Helps ease tension and negative feelings"),
            listOf("Sit comfortably with your back supported and shoulders loose.", "Breathe in through the nose, letting the belly rise first.", "Breathe out through the nose at the same slow speed.", "Keep it smooth and quiet, with no pause at the top or bottom."),
            Evidence.GOOD, "A review of 31 studies found higher HRV and lower systolic blood pressure right after slow breathing near 6 breaths a minute.",
            refs("slow"),
            listOf("Safe for most people.", DIZZY)
        ),
        "long_out" to ExerciseInfo(
            "Extended exhale, 1 : 2", "A racing heart, nerves, a low reading",
            listOf("Slows the breathing to about 5 breaths a minute", "The heart naturally slows on each out-breath", "Helps you calm down in a few minutes"),
            listOf("Breathe in through the nose, gently.", "Breathe out slowly through soft, slightly parted lips.", "Let the out-breath be twice as long, without forcing the end."),
            Evidence.SOME, "In a one-month trial, a similar exercise with long out-breaths improved mood more than meditation did.",
            refs("sigh", "slow"),
            listOf("Safe for most people.", "Do not force the last part of the out-breath.", DIZZY)
        ),
        "stress_relief" to ExerciseInfo(
            "Long in, short out, growing pause", "Feeling tense or under pressure",
            listOf("A quick release of tension", "The growing pause asks for calm attention"),
            listOf("Breathe in slowly through the nose for the full count.", "Let the air out quickly through the mouth in two seconds.", "Rest with empty lungs. The rest grows from nothing to eight seconds.", "If you need to gasp, breathe normally for a moment, then carry on."),
            Evidence.NONE, "No study of this exact rhythm is listed yet.",
            refs(),
            listOf("Shorten the pause if you feel a strong urge to breathe.", "Ask your doctor first with lung or heart disease, or in pregnancy.", DIZZY)
        ),
        "sigh" to ExerciseInfo(
            "Physiological sigh", "Sudden stress or upset",
            listOf("Improves mood when done daily", "Slows the breathing rate", "Works in a very short time"),
            listOf("Breathe in through the nose, then take a second short sniff on top.", "Let it all go in one long, slow sigh through the mouth.", "Repeat calmly. One or two minutes is enough."),
            Evidence.SOME, "In a one-month trial, 5 minutes a day of this kind of sighing improved mood more than meditation and slowed the breathing rate.",
            refs("sigh"),
            listOf("Safe for most people.", "Keep the sniffs gentle.", DIZZY)
        ),
        "progressive_empty" to ExerciseInfo(
            "Progressive empty pause", "Learning to stay calm",
            listOf("Trains you to stay relaxed when you want to breathe", "Slows the breathing step by step"),
            listOf("Breathe in through the nose.", "Breathe out through the nose, easily.", "Rest with empty lungs. The rest grows a little each cycle.", "If you need to gasp, the pause was too long. Breathe normally for a moment."),
            Evidence.NONE, "No study of this exact rhythm is listed yet.",
            refs(),
            listOf("Shorten the pause if you feel a strong urge to breathe.", "Ask your doctor first with lung or heart disease, or in pregnancy.", DIZZY)
        ),
        "deep_calm" to ExerciseInfo(
            "Deep calm, 1 : 2 : 2", "After work, before the evening",
            listOf("Very slow breathing, about 3 breaths a minute", "Helps you let go of the day"),
            listOf("Breathe in through the nose.", "Breathe out slowly through the nose for twice as long.", "Rest with empty lungs, relaxed."),
            Evidence.LITTLE, "This exact rhythm is not listed in a study yet. Slow breathing in general raised HRV in a review of 31 studies.",
            refs("slow"),
            listOf("Shorten the rest if it feels hard.", "Ask your doctor first with lung or heart disease, or in pregnancy.", DIZZY)
        ),
        "four_seven_eight" to ExerciseInfo(
            "4-7-8, Visama Vritti", "Trouble falling asleep",
            listOf("Gives a racing mind one simple thing to follow", "Can improve HRV and blood pressure right after practice"),
            listOf("Sit or lie down. Rest the tongue behind the top teeth.", "Breathe in quietly through the nose.", "Hold the breath gently, throat soft.", "Breathe out through the mouth with a soft whoosh."),
            Evidence.LITTLE, "A study of 43 young adults found better HRV and blood pressure right after it. It did not test whether people slept better.",
            refs("478", "box"),
            listOf(HOLD, DIZZY)
        ),
        "before_sleep" to ExerciseInfo(
            "4-7-8, slower", "A deeper wind-down in bed",
            listOf("A slower form for people who find 4-7-8 too quick", "Makes a calm habit before sleep"),
            listOf("Lie down with the lights low.", "Breathe in through the nose.", "Hold gently.", "Sigh out through the mouth, long and slow."),
            Evidence.LITTLE, "Only the ordinary 4-7-8 rhythm has been studied, in 43 young adults. This slower form is not listed in a study yet.",
            refs("478"),
            listOf("Learn Sleep Unwind first: the hold here is longer.", HOLD, DIZZY)
        ),
        "bhramari" to ExerciseInfo(
            "Bhramari", "Stress, before sleep",
            listOf("Linked with lower stress and anxiety", "Linked with better sleep and attention", "The long hum slows the breath"),
            listOf("Sit tall, eyes closed. Gently close the ears with the thumbs if you like.", "Breathe in through the nose.", "Breathe out with a steady, low hum, lips closed.", "Feel the hum in the face and head."),
            Evidence.SOME, "Reviews link it with a calmer nervous system, less stress and better sleep, but most studies are small. One study saw heart rate and diastolic pressure rise during it.",
            refs("bee", "bee2", "bp"),
            listOf("Skip it with an ear infection.", "With high blood pressure, keep the hum soft and short.", DIZZY)
        ),
        "udgeeth" to ExerciseInfo(
            "Udgeeth", "Evening, a low mood",
            listOf("Encourages relaxation and calm", "Slows the breathing to about 4 breaths a minute"),
            listOf("Sit tall and relaxed.", "Breathe in deeply through the nose.", "Chant a long “Ooo” that closes into “mmm” as you breathe out."),
            Evidence.SOME, "Five minutes of Om chanting increased calming nerve activity, more so in experienced people. A trial of 80 people with high blood pressure used Om with Yoga Nidra and saw less stress and better sleep.",
            refs("om", "om2"),
            listOf("Do not strain the voice.", DIZZY)
        ),
        "anulom_vilom" to ExerciseInfo(
            "Anulom Vilom", "Balance, after exercise",
            listOf("Can lower blood pressure with regular practice", "Steadies the breath and the attention"),
            listOf("Right hand: fold the index and middle fingers in (Vishnu Mudra).", "Close the right nostril with the thumb and breathe in through the left.", "Close the left with the ring finger, open the right, breathe out.", "Breathe in through the right, swap, and keep alternating."),
            Evidence.SOME, "A review of 16 studies found lower blood pressure with alternate nostril breathing, but the results differed a lot between studies.",
            refs("anb"),
            listOf("Only when both nostrils are clear. Press lightly.", DIZZY)
        ),
        "nadi_shodhana" to ExerciseInfo(
            "Nadi Shodhana", "Morning or evening calm",
            listOf("Can lower blood pressure with regular practice", "Asks for more attention than the simple form"),
            listOf("Right hand in Vishnu Mudra, as in Side-to-Side.", "Breathe in through one nostril.", "Close both and hold gently.", "Breathe out through the other nostril, slowly.", "Breathe in through the side you just breathed out of."),
            Evidence.SOME, "A review of 16 studies found lower blood pressure with alternate nostril breathing, but the results differed a lot between studies.",
            refs("anb", "safe"),
            listOf("Only when both nostrils are clear. Press lightly.", HOLD, DIZZY)
        ),
        "ujjayi" to ExerciseInfo(
            "Ujjayi", "Focus, cooling down after exercise",
            listOf("Helps you keep the breath slow and even", "Slow breathing improves the body’s blood pressure control"),
            listOf("Breathe through the nose, mouth closed.", "Narrow the back of the throat slightly, as if fogging a mirror.", "Let both breaths make a soft ocean sound."),
            Evidence.SOME, "In 17 beginners, slow breathing improved blood pressure control. Adding the ocean sound to both breaths gave no extra benefit.",
            refs("uj"),
            listOf("Never strain the throat. The sound should be soft.", DIZZY)
        ),
        "chandra_bhedana" to ExerciseInfo(
            "Chandra Bhedana", "Hot days, before bed",
            listOf("Lowered heart rate and blood pressure in a small study", "Traditionally cooling and calming"),
            listOf("Right hand in Vishnu Mudra.", "Close the right nostril. Breathe in through the left.", "Hold gently.", "Close the left. Breathe out through the right."),
            Evidence.LITTLE, "In 20 trained people, breathing in on the left was followed by lower heart rate and blood pressure. A second small study in 22 patients agreed.",
            refs("lr", "left"),
            listOf("Only when both nostrils are clear. Press lightly.", HOLD, "Avoid it when you feel cold or low.", DIZZY)
        ),
        "sheetali" to ExerciseInfo(
            "Sheetali, Sitkari", "Hot days, after effort",
            listOf("Gives a cool feeling in the mouth", "Lowered the upper blood pressure in a trial"),
            listOf("Curl the tongue like a tube, or breathe through closed teeth if you can’t.", "Breathe in slowly through it, feeling the cool air.", "Close the mouth and breathe out through the nose."),
            Evidence.SOME, "In a trial of 60 people with high blood pressure, 10 minutes a day of each form lowered systolic pressure.",
            refs("cool"),
            listOf("Avoid it with a cold, a sore throat or asthma, and in cold or polluted air.", DIZZY)
        ),
        "surya_bhedana" to ExerciseInfo(
            "Surya Bhedana", "Feeling cold or sluggish",
            listOf("Makes you more alert", "Quicker reactions in one study", "Traditionally warming"),
            listOf("Right hand in Vishnu Mudra.", "Close the left nostril. Breathe in through the right.", "Hold gently.", "Close the right. Breathe out through the left."),
            Evidence.SOME, "In 110 young volunteers, right nostril breathing raised blood pressure and heart rate and made reactions quicker.",
            refs("right", "lr"),
            listOf("Do not do it with high blood pressure or heart disease: it raises both pressure and heart rate.", NIGHT, HOLD, "Only when both nostrils are clear. Press lightly.")
        ),
        "box" to ExerciseInfo(
            "Sama Vritti, box breathing", "Before a task, exam or meeting",
            listOf("Improves mood when done daily", "Steadies attention", "Easy to remember: four equal sides"),
            listOf("Breathe in through the nose.", "Hold, throat soft.", "Breathe out through the nose.", "Rest empty. All four sides take the same time."),
            Evidence.SOME, "Box breathing was one of the daily exercises that improved mood in a one-month trial. In 84 students, 6 breaths a minute raised HRV more than box breathing.",
            refs("sigh", "box"),
            listOf(HOLD, DIZZY)
        ),
        "harmonic_retention" to ExerciseInfo(
            "Harmonic retention", "Focused work, for experienced people",
            listOf("Asks for full attention", "Builds control of the breath"),
            listOf("Breathe in through the nose.", "Hold calmly. Keep the shoulders and face loose.", "Breathe out slowly.", "Rest briefly empty."),
            Evidence.NONE, "No study of this exact rhythm is listed yet.",
            refs("safe"),
            listOf("Practise Four Corners first: the hold here is long.", HOLD, DIZZY)
        ),
        "craving_reset" to ExerciseInfo(
            "Even, 1 : 1 : 1", "An urge to smoke or snack",
            listOf("Breathing exercises reduced cigarette craving for a short time", "Gives you something to do until the urge passes"),
            listOf("Notice the urge without acting on it.", "Breathe in, hold, breathe out, all the same length.", "Keep going until the urge fades."),
            Evidence.SOME, "Simple yogic breathing reduced craving in smokers in a laboratory. It is not clear how well this works in daily life.",
            refs("smoke"),
            listOf(HOLD, "It supports, and does not replace, treatment to stop smoking.", DIZZY)
        ),
        "habit_breaker" to ExerciseInfo(
            "Habit breaker", "A break between tasks",
            listOf("A short pause that clears the head", "Easy to do at a desk"),
            listOf("Stop what you are doing and sit back.", "Breathe in, then hold for a moment.", "Breathe out longer through the mouth, then rest for a moment."),
            Evidence.NONE, "No study of this exact rhythm is listed yet.",
            refs(),
            listOf("Safe for most people.", DIZZY)
        ),
        "simha" to ExerciseInfo(
            "Simha", "A tight jaw, a low mood",
            listOf("Stretches and relaxes the face and jaw", "A quick and playful reset"),
            listOf("Sit, hands on knees, fingers spread.", "Breathe in through the nose.", "Open the mouth wide, stick the tongue out and breathe out with a strong “haaa”."),
            Evidence.LITTLE, "There is almost no direct research. Its use rests on tradition and on how it moves the face and jaw.",
            refs("lion"),
            listOf("Skip it with a painful jaw or a sore throat.", "Not close to bedtime.", DIZZY)
        ),
        "bright_morning" to ExerciseInfo(
            "Bright Morning, six stages", "After waking, before breakfast",
            listOf("Wakes you up with changes of pace", "Keeps the mind busy at the start of the day"),
            listOf("Take your morning reading first.", "Sit up after waking, before breakfast.", "Follow each stage. Quick breaths and box breathing take turns, and the boxes grow longer.", "Breathe through the nose. In the boxes, breathe out through the mouth.", "Do the set twice. Change the breaths of any stage if you need to."),
            Evidence.NONE, "No study of this exact rhythm is listed yet.",
            refs("safe"),
            listOf(NIGHT, HOLD, DIZZY)
        ),
        "lung_builder" to ExerciseInfo(
            "Dirgha with gentle holds", "Full, deep breaths",
            listOf("Practises using the belly, ribs and upper chest", "Breathing practice improved lung function in people with asthma"),
            listOf("Sit tall so the chest and belly can open.", "Breathe in through the nose, filling belly, then ribs, then upper chest.", "Hold gently at the top without strain.", "Breathe out slowly through the nose, emptying fully.", "Each stage is a little longer. Add rounds as it gets easy."),
            Evidence.LITTLE, "A review of pranayama found better lung function in people with asthma. This exact exercise was not tested, and it cannot repair damaged lungs.",
            refs("lung"),
            listOf("Keep your inhaler and medicines as prescribed.", HOLD, DIZZY)
        ),
        "three_speed" to ExerciseInfo(
            "Slow, medium, brisk", "A cold morning, warming up",
            listOf("Warms you up gradually", "No breath holds"),
            listOf("Breathe through the nose, even in and out.", "The pace doubles twice. Keep the breaths small when it is fast."),
            Evidence.NONE, "No study of this exact rhythm is listed yet.",
            refs("safe"),
            listOf("Fast breathing may be unsafe with high blood pressure or heart disease. Ask your doctor first, also in pregnancy or with epilepsy.", NIGHT, DIZZY)
        ),
        "bhastrika" to ExerciseInfo(
            "Bhastrika", "Low energy, for experienced people",
            listOf("Makes you feel alert", "Fast breathing practice improved reaction time and stress scores"),
            listOf("Sit tall, hands on knees, empty stomach.", "Breathe in and out through the nose, strongly and evenly, about one second each.", "After each round, breathe slowly and normally to rest."),
            Evidence.SOME, "A trial of fast pranayama, including this one, found quicker reactions and less stress. Heart rate and blood pressure rise during it.",
            refs("fast", "bp", "harm"),
            listOf("Do not do it with high blood pressure, heart disease, glaucoma, epilepsy, a hernia, recent surgery, or in pregnancy.", "Empty stomach, seated. Never while driving or in water.", NIGHT, DIZZY)
        ),
        "kapalabhati" to ExerciseInfo(
            "Kapalabhati", "Morning alertness, for experienced people",
            listOf("Makes you feel alert", "Fast breathing practice improved reaction time and stress scores"),
            listOf("Sit tall, empty stomach.", "Pull the belly in sharply to puff air out of the nose.", "Let the in-breath happen by itself.", "Rest with slow breaths between rounds."),
            Evidence.SOME, "A trial of fast pranayama, including this one, found quicker reactions and less stress. Forceful breathing is also among the techniques named in injury reports.",
            refs("fast", "harm", "safe"),
            listOf("Do not do it with high blood pressure, heart disease, glaucoma, epilepsy, a hernia, recent surgery, or in pregnancy.", "Empty stomach, seated. Never while driving or in water.", NIGHT, DIZZY)
        ),
        "sudarshan_kriya" to ExerciseInfo(
            "Rhythmic breathing, SKY", "Stress, low mood, poor sleep",
            listOf("Less stress, anxiety and low mood", "Better sleep in some studies", "Feeling more connected with other people", "Lower resting heart rate in an early study"),
            listOf("Sit straight and breathe through the nose, without holding.", "Slow: 5 seconds in, 5 seconds out, 15 breaths.", "Medium: 3 seconds each way, 14 breaths.", "Fast: 1 second each way, 14 breaths.", "Do 2 rounds, then finish with 10 slow breaths.", "Rest for a few minutes before you stand up."),
            Evidence.GOOD, "In 129 doctors, it lowered stress, anxiety and depression scores more than a stress course did. In 69 students, it improved stress, sleep and social connection. In 85 veterans, it worked about as well as a standard therapy for trauma. A wider review of breathing found no clear effect on diagnosed depression. These studies taught the full course, not only this rhythm.",
            refs("sk1", "sk2", "sk3", "sk4", "sk5"),
            listOf("Learn it from a trained teacher first.", "Not with seizures, bipolar disorder, schizophrenia, recent major surgery, or in pregnancy, unless your doctor agrees.", "Fast breathing may be unsafe with high blood pressure or heart disease. Ask your doctor.", "It does not replace medicines or therapy.", DIZZY)
        )
    )

    fun of(practiceId: String): ExerciseInfo? = all[practiceId]
}
