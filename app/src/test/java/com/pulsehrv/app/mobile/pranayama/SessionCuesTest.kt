package com.pulsehrv.app.mobile.pranayama

import org.junit.Assert.*
import org.junit.Test

class SessionCuesTest {
    private val calm = PranayamaCatalog.byId("calm_six")!!

    @Test fun voiceSaysPhaseAndSkipsVeryShortPhases() {
        val phases = BreathTimeline.build(SessionConfig(calm))
        assertEquals("Inhale", SessionCues.voiceFor(phases.first { it.type == BreathPhaseType.INHALE }))
        assertEquals("In", SessionCues.voiceFor(phases.first().copy(durationSec = 1.5)))
        assertNull(SessionCues.voiceFor(phases.first().copy(durationSec = 1.0)))              // a bell instead
        org.junit.Assert.assertTrue(SessionCues.isFast(phases.first().copy(durationSec = 1.0)))
        assertNull(SessionCues.voiceFor(phases.first().copy(durationSec = 0.5)))              // a bell instead
        val box = BreathTimeline.build(SessionConfig(PranayamaCatalog.byId("box")!!)).take(4)
        assertEquals(listOf("Inhale", "Hold in", "Exhale", "Hold out"), box.map(SessionCues::voiceFor))
        assertEquals("Inhale, left", SessionCues.voiceFor(BreathTimeline.build(SessionConfig(PranayamaCatalog.byId("anulom_vilom")!!)).first()))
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

    @Test fun liveTipsNeverSayNoseOrMouth() {
        PranayamaCatalog.all.forEach { p ->
            val t = SessionCues.tips(p)
            assertTrue(p.id, t.size >= 2)
            t.forEach { tip -> assertFalse("${p.id}: $tip", listOf("nose", "nostril", "mouth", "lips").any { it in tip.lowercase() }) }
        }
    }

    /** A tip stays up through every phase, so it must not name one ("Rest empty" during "Hold in"). */
    @Test fun liveTipsNeverNameAStepOfTheBreath() {
        val step = Regex("\\b(inhale|exhale|in-breath|out-breath|breath leaves|empty|lungs|hold|rest|hum)\\b|\\bbreath(?:e|es|ed|ing)? (?:in|out)\\b|^in through\\b", RegexOption.IGNORE_CASE)
        PranayamaCatalog.all.forEach { p -> SessionCues.tips(p).forEach { assertFalse("${p.id}: $it", step.containsMatchIn(it)) } }
    }

    @Test fun mudraInAFewWords() {
        fun m(id: String) = MudraCatalog.byId(id)!!.shortHow
        assertEquals("Thumb tip touches index tip", m("gyan"))
        assertEquals("Thumb over the folded index finger", m("vayu"))
        assertEquals("All fingertips touch the thumb", m("samana"))
        MudraCatalog.all.forEach { assertTrue(it.id + it.shortHow, it.shortHow.length in 8..52) }
    }
}
