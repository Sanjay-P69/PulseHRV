package com.pulsehrv.app.mobile.insights

import org.junit.Assert.assertEquals
import org.junit.Test

class GraphNumbersTest {
    @Test
    fun everyPointWhenFourteenOrFewer() {
        val v = List(14) { it.toFloat() }
        assertEquals((0 until 14).toSet(), GraphNumbers.which(v))
    }

    @Test
    fun missingDaysAreNeverLabelled() {
        assertEquals(setOf(0, 2), GraphNumbers.which(listOf(40f, null, 38f)))
    }

    @Test
    fun denseLineGetsOnlyHighAndLow() {
        val v = List(30) { 50f + (it % 7) } .toMutableList<Float?>().also { it[12] = 90f; it[20] = 20f }
        assertEquals(setOf(12, 20), GraphNumbers.which(v))
    }

    @Test
    fun nullsDoNotCountTowardsTheLimit() {
        val v = List<Float?>(20) { if (it % 2 == 0) it.toFloat() else null }
        assertEquals(10, GraphNumbers.which(v).size)
    }

    @Test
    fun emptyGraphHasNoNumbers() {
        assertEquals(emptySet<Int>(), GraphNumbers.which(listOf(null, null)))
    }
}
