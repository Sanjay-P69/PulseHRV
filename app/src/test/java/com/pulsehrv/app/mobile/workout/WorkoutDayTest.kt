package com.pulsehrv.app.mobile.workout

import com.pulsehrv.app.mobile.fitify.FitifyExercise
import com.pulsehrv.app.mobile.fitify.FitifySet
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.fitify.Muscles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutDayTest {
    private fun ex(name: String, sets: Int) = FitifyExercise(name, List(sets) { FitifySet(10, false) })
    private val day = listOf(
        FitifyWorkout(1_000L, "Strength", 21, 192, listOf(ex("Bridges", 3), ex("Push-Ups", 3), ex("Stretch", 1)), 3),
        FitifyWorkout(2_000L, "Warm Up", 3, 16, listOf(ex("Bridges", 1)), 1)
    )
    private val muscles = mapOf(
        "Bridges" to Muscles(false, mapOf("Glutes" to 4, "Hamstrings" to 2)),
        "Push-Ups" to Muscles(false, mapOf("Chest" to 2, "Back of arms" to 3)),
        "Stretch" to Muscles(true, mapOf("Hamstrings" to 5))
    )

    @Test fun totalsAndMuscles_stretchesNotCounted() {
        val d = WorkoutDay.of(day, muscles, emptyList(), 58)
        assertEquals(24, d.minutes); assertEquals(208, d.calories)
        assertEquals("Glutes" to 5, d.muscles.first())
        assertEquals(mapOf("Glutes" to 5, "Hamstrings" to 3, "Back of arms" to 3, "Chest" to 2), d.muscles.toMap())
        assertNull(d.heart)
    }

    @Test fun zonesFromAge() {
        val min = 60_000L
        val samples = (0..10).map { it * min to 90 } + (11..20).map { it * min to 150 }
        val h = WorkoutDay.heart(samples, 58)!! // max 167
        assertEquals(listOf(84, 100, 117, 134, 150), h.zones.map { it.fromBpm })
        assertEquals(11, h.zones[0].minutes); assertEquals(9, h.zones[4].minutes)
        assertEquals(150, h.highest)
    }
}
