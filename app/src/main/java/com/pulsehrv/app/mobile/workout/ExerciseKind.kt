package com.pulsehrv.app.mobile.workout

/** A simple kind for each exercise, from its name, to give it a symbol in the report. Pure. */
enum class ExerciseKind(val label: String, /** 24 × 24 line drawing, SVG path. */ val path: String) {
    PUSH("Push", "M3 17h18M6 17l3-5h6l3 5M9 12l2-4h2l2 4M12 8V5"),
    LEGS("Legs", "M12 3a2 2 0 1 0 0.01 0M12 7v5l-4 3v6M12 12l4 3v6M8 9h8"),
    CORE("Core", "M4 15h16M6 15l2-4h8l2 4M12 11V8M10 6a2 2 0 1 0 4 0"),
    GLUTES("Hips", "M3 18h18M5 18l4-6 6 0 4 6M9 12l3-4 3 4"),
    BACK("Back", "M4 14h16M8 14l2-5 4 0 2 5M12 9V6M7 18h10"),
    CARDIO("Cardio", "M13 3l-2 7h5l-6 11 2-8H7z"),
    STRETCH("Stretch", "M12 3a2 2 0 1 0 0.01 0M12 7v6l-4 7M12 13l4 7M5 9l7-2 7 2"),
    STRENGTH("Strength", "M3 10v4M6 8v8M18 8v8M21 10v4M6 12h12");

    companion object {
        private val words = listOf(
            STRETCH to listOf("stretch", "pose", "yoga", "twist", "rotation", "circles", "child", "cobra", "cat", "mobility"),
            CARDIO to listOf("jump", "jack", "run", "skip", "burpee", "climber", "sprint", "high knees", "march", "hop", "shuffle", "skater"),
            PUSH to listOf("push-up", "push up", "pushup", "press", "dip", "chest"),
            GLUTES to listOf("bridge", "glute", "hip thrust", "donkey", "fire hydrant", "clam"),
            LEGS to listOf("squat", "lunge", "step", "calf", "wall sit", "leg"),
            CORE to listOf("crunch", "plank", "sit-up", "sit up", "abs", "leg raise", "hollow", "bicycle", "dead bug", "v-up", "russian"),
            BACK to listOf("superman", "row", "back", "swimmer", "reverse fly", "pull")
        )

        fun of(name: String): ExerciseKind = name.lowercase().let { n -> words.firstOrNull { (_, w) -> w.any { it in n } }?.first ?: STRENGTH }
    }
}
