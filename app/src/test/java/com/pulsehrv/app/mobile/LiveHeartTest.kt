package com.pulsehrv.app.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveHeartTest {
    @Test fun onlyARealAndRecentNumberIsShown() {
        LiveHeart.received("64", now = 1_000L)
        assertEquals(64, LiveHeart.fresh(LiveHeart.beat.value, 5_000L))
        assertNull(LiveHeart.fresh(LiveHeart.beat.value, 12_000L))
        LiveHeart.received("0", now = 6_000L); LiveHeart.received("x", now = 6_000L)
        assertEquals(64, LiveHeart.beat.value?.bpm)
    }

    @Test fun thePhoneAsksAgainWellBeforeTheWatchStops() = assertTrue(LiveHeart.ASK_EVERY_MS * 2 < LiveHeart.WATCH_STOPS_AFTER_MS)
}
