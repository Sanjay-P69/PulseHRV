package com.pulsehrv.app.mobile.strap

import com.pulsehrv.app.mobile.ui.strap.strapReason
import org.junit.Assert.assertEquals
import org.junit.Test

class StrapFallbackTest {
    @Test fun saysWhyTheStrapIsNotUsed() {
        assertEquals("Bluetooth is off", strapReason(StrapLink.State.BLUETOOTH_OFF, contact = true))
        assertEquals("The strap does not feel your skin", strapReason(StrapLink.State.CONNECTED, contact = false))
        assertEquals("Strap not found", strapReason(StrapLink.State.SEARCHING, contact = true))
    }
}