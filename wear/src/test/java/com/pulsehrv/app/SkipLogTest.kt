package com.pulsehrv.app

import org.junit.Assert.assertEquals
import org.junit.Test

class SkipLogTest {
    @Test fun appendsToEmpty() = assertEquals("5|CHARGING", SkipLog.append("", 5, "CHARGING"))

    @Test fun keepsNewestHundred() {
        var log = ""
        for (i in 1..120) log = SkipLog.append(log, i.toLong(), "OFF_BODY")
        val parts = log.split(';')
        assertEquals(100, parts.size)
        assertEquals("21|OFF_BODY", parts.first())
        assertEquals("120|OFF_BODY", parts.last())
    }
}
