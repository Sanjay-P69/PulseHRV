package com.pulsehrv.app.mobile.pranayama

import org.junit.Assert.*
import org.junit.Test

class SessionCuesTest {
    private val calm = PranayamaCatalog.byId("calm_six")!!

    @Test fun voiceSaysPhaseAndSkipsVeryShortPhases() {
        val phases = BreathTimeline.build(SessionConfig(calm))
        assertEquals("Breathe in", SessionCues.voiceFor(phases.first { it.type == BreathPhaseType.INHALE }))
        val short = phases.first().copy(durationSec = 1.0)
        assertNull(SessionCues.voiceFor(short))
    }

    @Test fun everyPracticeHasTipsAndTheyChangeEveryTwoCycles() {
        PranayamaCatalog.all.forEach { assertTrue(it.id, SessionCues.tips(it).isNotEmpty()) }
        val tips = listOf("a", "b", "c")
        assertEquals("a", SessionCues.tipAt(tips, 1)); assertEquals("a", SessionCues.tipAt(tips, 2))
        assertEquals("b", SessionCues.tipAt(tips, 3)); assertEquals("a", SessionCues.tipAt(tips, 7))
    }

    @Test fun lowReadingSuggestionRules() {
        val now = 10_000_000_000L
        val low = PranayamaRecommender.Input(hour = 10, rmssd = 20f, normalLow = 30f, normalHigh = 50f)
        val fine = low.copy(rmssd = 40f)
        assertTrue(LowReadingRule.shouldSuggest(low, now - 60_000, true, 0L, now))
        assertFalse(LowReadingRule.shouldSuggest(fine, now - 60_000, true, 0L, now))
        assertFalse(LowReadingRule.shouldSuggest(low, now - 60_000, false, 0L, now))
        assertFalse(LowReadingRule.shouldSuggest(low, now - 60_000, true, now - 60 * 60_000, now)) // asked 1 h ago
        assertFalse(LowReadingRule.shouldSuggest(low, now - 2 * 60 * 60_000, true, 0L, now))     // old reading
    }
}
