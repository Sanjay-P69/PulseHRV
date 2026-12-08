package com.pulsehrv.app.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingTagsTest {
    @Test
    fun joinNormalises() {
        assertEquals("coffee,poor sleep", ReadingTags.join(listOf(" Coffee", "poor sleep", "coffee", "")))
    }

    @Test
    fun effectsNeedThreeEachAndCompareMedians() {
        val untagged = (1..4).map { MeasurementSession(id = "u$it", rmssdStandard = 40f) }
        val alcohol = (1..3).map { MeasurementSession(id = "a$it", rmssdStandard = 30f, tags = "alcohol") }
        val coffee = (1..2).map { MeasurementSession(id = "c$it", rmssdStandard = 10f, tags = "coffee") }
        val e = ReadingTags.effects(untagged + alcohol + coffee)
        assertEquals(1, e.size)
        assertEquals("alcohol", e[0].tag)
        // untagged median: 40,40,40,40,10,10 -> sorted [10,10,40,40,40,40][3] = 40
        assertEquals(-25, e[0].pct)
        assertTrue(MeasurementSession(tags = "a, b").tagList == listOf("a", "b"))
    }
}
