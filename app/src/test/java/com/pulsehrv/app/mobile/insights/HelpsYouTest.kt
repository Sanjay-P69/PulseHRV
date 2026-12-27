package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.insights.HelpsYou.Factor
import org.junit.Assert.*
import org.junit.Test

class HelpsYouTest {
    private fun mornings(n: Int, hrv: (Int) -> Float) = (1..n).associate { it.toLong() to hrv(it) }
    private fun factor(n: Int, has: (Int) -> Boolean) = Factor("Breathing", (1..n).associate { it.toLong() to has(it) })

    @Test fun findsAClearDifference() {
        val r = HelpsYou.of(mornings(30) { (if (it % 2 == 0) 41f else 36f) + it % 3 - 1 }, listOf(factor(30) { it % 2 == 0 }))
        val c = r.clear.single()
        assertEquals(5, c.diff); assertEquals(15, c.withDays); assertEquals(15, c.withoutDays)
    }

    @Test fun scatterIsNotADifference() {
        val r = HelpsYou.of(mornings(30) { if (it % 7 < 3) 60f else 25f }, listOf(factor(30) { it % 2 == 0 }))
        assertTrue(r.clear.isEmpty()); assertEquals(listOf("Breathing"), r.noDifference)
    }

    @Test fun waitsForThirtyMorningsAndSevenOfEach() {
        assertEquals(12, HelpsYou.of(mornings(12) { 40f }, listOf(factor(12) { it <= 5 })).run { assertFalse(ready); waiting.single().let { assertEquals(5 to 7, it.with to it.without) }; mornings })
        assertEquals(6, HelpsYou.of(mornings(40) { if (it <= 6) 90f else 30f }, listOf(factor(40) { it <= 6 })).run { assertTrue(clear.isEmpty()); waiting.single().with })
    }

    @Test fun daysNobodyKnowsAboutAreInNeitherGroup() {
        val some = Factor("Tea", (1..16).associate { it.toLong() to (it <= 8) })
        val c = HelpsYou.of(mornings(40) { if (it <= 8) 50f + it % 2 else if (it <= 16) 40f + it % 2 else 90f }, listOf(some)).clear.single()
        assertEquals(8 to 8, c.withDays to c.withoutDays); assertEquals(10, c.diff)
    }
}
