package com.pulsehrv.app.mobile.pranayama

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PranayamaTest {
    private fun p(id: String) = PranayamaCatalog.byId(id)!!

    @Test fun catalogueSizes() {
        assertEquals(24, PranayamaCatalog.all.size)
        assertEquals(30, MudraCatalog.all.size)
        assertEquals(24, PranayamaCatalog.all.map { it.id }.toSet().size)
        assertEquals(30, MudraCatalog.all.map { it.id }.toSet().size)
        MudraCatalog.all.forEach { assertEquals(2, it.steps.size) }
    }

    @Test fun beforeSleepPhasesAndTotal() {
        val c = SessionConfig(p("before_sleep"))
        val ph = BreathTimeline.build(c)
        assertEquals(16 * 3, ph.size)                       // empty phase is 0 s, skipped
        assertEquals(listOf(6.0, 10.5, 12.0, 0.0), ph[0].cycleSec)
        assertEquals(456.0, BreathTimeline.totalSec(c), 1e-6)  // 16 × 28.5 s
    }

    @Test fun brightMorningKeepsStageSecondsAndScales() {
        val c = SessionConfig(p("bright_morning"))
        assertEquals(70, c.cycles)
        assertEquals(444.0, BreathTimeline.totalSec(c), 1e-6)  // 2 passes × 222 s
        val ph = BreathTimeline.build(c)
        assertEquals(70, ph.last().cycle)
        assertEquals(listOf(4.0, 4.0, 4.0, 4.0), ph.first { it.cycle == 9 }.cycleSec)
        // Ratio lock: base 2 → 3 scales every stage by 1.5
        assertEquals(666.0, BreathTimeline.totalSec(c.copy(baseInhaleSec = 3.0)), 1e-6)
    }

    @Test fun cyclesAndDurationSync() {
        val c = SessionConfig(p("box"))                     // 16 s per cycle
        assertEquals(10, BreathTimeline.cyclesForDuration(c, 160.0))
        assertEquals(1, BreathTimeline.cyclesForDuration(c, 1.0))
        val m = SessionConfig(p("bright_morning"))
        assertEquals(35 * 3, BreathTimeline.cyclesForDuration(m, 666.0))
    }

    @Test fun difficultyAndWarmUp() {
        val c = SessionConfig(p("box"), difficulty = Difficulty.L4)
        assertEquals(6.0, BreathTimeline.build(c)[0].durationSec, 1e-9)
        val w = BreathTimeline.build(SessionConfig(p("box"), cycles = 10, warmUp = true))
        assertEquals(3.0, w[0].durationSec, 1e-9)            // 0.75 × 4
        assertEquals(4.0, w.first { it.cycle == 3 }.durationSec, 1e-9)
    }

    @Test fun progressiveEmptyPauseRamps() {
        val ph = BreathTimeline.build(SessionConfig(p("progressive_empty")))
        val outs = ph.filter { it.type == BreathPhaseType.HOLD_OUT }
        assertEquals(1.0, outs.first().durationSec, 1e-9)
        assertEquals(6.0, outs.last().durationSec, 1e-9)
    }

    @Test fun alternateNostrilSwapsEachCycle() {
        val ph = BreathTimeline.build(SessionConfig(p("anulom_vilom"), cycles = 2))
        assertEquals(CueRoute.LEFT_NOSTRIL, ph[0].cue.route)
        assertEquals(CueRoute.RIGHT_NOSTRIL, ph[1].cue.route)
        assertEquals(CueRoute.RIGHT_NOSTRIL, ph[2].cue.route)
        assertEquals(2, BreathTimeline.indexAt(ph, 8.5))
        assertEquals(0.5, BreathTimeline.levelAt(ph[0], 2.0), 1e-9)
    }

    @Test fun progression() {
        assertEquals(4.0, BreathTimeline.progressedBase(4.0, 2), 1e-9)
        assertEquals(4.5, BreathTimeline.progressedBase(4.0, 3), 1e-9)
        assertEquals(10.0, BreathTimeline.progressedBase(9.0, 30), 1e-9)
    }

    @Test fun nightAndStressSafety() {
        val night = PranayamaRecommender.Input(hour = 21)
        PranayamaRecommender.rankPractices(night).forEach { assertFalse(it.avoidAtNight) }
        PranayamaRecommender.topMudras(p("before_sleep"), night).forEach { assertFalse(it.avoidAtNight) }
        val stressed = PranayamaRecommender.Input(hour = 9, stressPct = 80)
        PranayamaRecommender.rankPractices(stressed).forEach { assertFalse(it.avoidHighStress || it.hasLongHold) }
        assertTrue(PranayamaRecommender.Input(hour = 19).nearBedtime)
        assertFalse(PranayamaRecommender.Input(hour = 15).nearBedtime)
    }

    @Test fun recommendsSleepPracticeAtNightAndVishnuForNostrils() {
        val r = PranayamaRecommender.recommend(PranayamaRecommender.Input(hour = 22, stressPct = 70))
        assertTrue(r.practice.tags.any { it == "Before Sleep" || it == "High Stress" })
        assertEquals(3, r.mudras.size)
        val nostril = PranayamaRecommender.topMudras(p("anulom_vilom"), PranayamaRecommender.Input(hour = 9))
        assertEquals("vishnu", nostril[0].id)
    }

    @Test fun everyPracticeHasGuideAndSection() {
        PranayamaCatalog.all.forEach { p ->
            val g = p.guide!!
            assertTrue(p.id, g.howTo.isNotEmpty() && g.benefits.isNotBlank() && g.takeCare.isNotBlank())
        }
        PracticeSection.entries.forEach { assertTrue(it.name, PranayamaCatalog.inSection(it).isNotEmpty()) }
        assertEquals(2, PranayamaCatalog.all.count { it.advanced })
    }

    @Test fun searchBySituation() {
        assertTrue(PranayamaCatalog.search("can't sleep").any { it.id == "four_seven_eight" })
        assertTrue(PranayamaCatalog.search("feeling cold").any { it.id == "surya_bhedana" })
        assertTrue(PranayamaCatalog.search("Bhramari").any { it.id == "bhramari" })
        assertEquals(24, PranayamaCatalog.search("").size)
    }
}
