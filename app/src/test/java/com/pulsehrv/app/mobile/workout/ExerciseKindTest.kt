package com.pulsehrv.app.mobile.workout

import org.junit.Assert.assertEquals
import org.junit.Test

class ExerciseKindTest {
    @Test fun kindsFromNames() {
        assertEquals(ExerciseKind.PUSH, ExerciseKind.of("Kneeled Narrow Push-Ups"))
        assertEquals(ExerciseKind.GLUTES, ExerciseKind.of("Bridges"))
        assertEquals(ExerciseKind.BACK, ExerciseKind.of("Superman"))
        assertEquals(ExerciseKind.STRETCH, ExerciseKind.of("Hamstring Stretch"))
        assertEquals(ExerciseKind.CARDIO, ExerciseKind.of("Jumping Jacks"))
        assertEquals(ExerciseKind.LEGS, ExerciseKind.of("Squats"))
        assertEquals(ExerciseKind.CORE, ExerciseKind.of("Plank"))
        assertEquals(ExerciseKind.STRENGTH, ExerciseKind.of("Something new"))
    }
}
