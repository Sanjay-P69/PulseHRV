package com.pulsehrv.app.mobile.ui.insight

import com.pulsehrv.app.mobile.screenshots.SampleSessions
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import org.junit.Assert.assertEquals
import org.junit.Test

class BreathingReadingsInHistoryTest {
    @Test fun aReadingTakenWhileBreathingIsListedButNotCounted() {
        val at = SampleSessions.at(10)
        val plain = SampleSessions.latest.copy(id = "plain", timestamp = at - 2 * 3_600_000L)
        val breathing = SampleSessions.latest.copy(id = "breathing", timestamp = at + 200_000, durationSeconds = 120)
        val practice = PracticeRecord("box", 10, 300, 4.0, null, at, true)
        val s = InsightUiState.of(listOf(plain, breathing), emptyList(), emptyList(), emptyList(), listOf(practice))
        assertEquals(listOf("plain"), s.sessions.map { it.id })
        assertEquals(listOf("breathing"), s.during.map { it.id })
        assertEquals(listOf("plain", "breathing"), s.listed.map { it.id })
    }
}
