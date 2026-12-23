package com.pulsehrv.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveHeartRuleTest {
    @Test fun sendsEveryTwoSecondsAndOnlyRealValues() {
        val r = LiveHeartRule(0L)
        assertTrue(r.send(64, 10_000L)); assertFalse(r.send(65, 11_000L)); assertTrue(r.send(65, 12_000L))
        assertFalse(r.send(0, 20_000L)); assertFalse(r.send(240, 20_000L))
    }

    @Test fun stopsWhenThePhoneNoLongerAsks() {
        val r = LiveHeartRule(0L)
        assertFalse(r.over(60_000L)); assertTrue(r.over(71_000L))
        r.asked(50_000L)
        assertFalse(r.over(110_000L)); assertTrue(r.over(121_000L))
    }
}
