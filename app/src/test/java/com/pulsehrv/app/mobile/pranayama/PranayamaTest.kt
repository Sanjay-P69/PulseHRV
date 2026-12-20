package com.pulsehrv.app.mobile.pranayama

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PranayamaTest {
    private fun p(id: String) = PranayamaCatalog.byId(id)!!

    @Test fun catalogueSizes() {
        assertEquals(27, PranayamaCatalog.all.size)
        assertEquals(31, MudraCatalog.all.size)
        assertEquals(27, PranayamaCatalog.all.map { it.id }.toSet().size)
        assertEquals(31, MudraCatalog.all.map { it.id }.toSet().size)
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
        assertEquals(668.0, BreathTimeline.totalSec(c), 1e-6)  // 2 sets × 334 s
        val ph = BreathTimeline.build(c)
        assertEquals(70, ph.last().cycle)
        // The owner's own morning set: 8 × 2/2, 2 boxes of 7, 10 × 1.5, 3 boxes of 9, 10 × 1, 2 boxes of 11; then again.
        val set = ph.filter { it.type == BreathPhaseType.INHALE }.map { it.durationSec }
        assertEquals(List(8) { 2.0 } + List(2) { 7.0 } + List(10) { 1.5 } + List(3) { 9.0 } + List(10) { 1.0 } + List(2) { 11.0 }, set.take(35))
        assertEquals(set.take(35), set.drop(35))
        assertEquals(listOf(7.0, 7.0, 7.0, 7.0), ph.first { it.cycle == 9 }.cycleSec)
        assertEquals(listOf(9.0, 9.0, 9.0, 9.0), ph.first { it.cycle == 21 }.cycleSec)
        assertEquals(CueRoute.MOUTH, ph.first { it.cycle == 9 && it.type == BreathPhaseType.EXHALE }.cue.route)
        // Ratio lock: base 2 → 3 scales every stage by 1.5
        assertEquals(1002.0, BreathTimeline.totalSec(c.copy(baseInhaleSec = 3.0)), 1e-6)
    }

    @Test fun cyclesAndDurationSync() {
        val c = SessionConfig(p("box"))                     // 16 s per cycle
        assertEquals(10, BreathTimeline.cyclesForDuration(c, 160.0))
        assertEquals(1, BreathTimeline.cyclesForDuration(c, 1.0))
        val m = SessionConfig(p("bright_morning"))
        assertEquals(35 * 3, BreathTimeline.cyclesForDuration(m, 1002.0))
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

    /** Sanjay's rhythm, in seconds, confirmed 18 Dec 2026: 2 rounds of 15 slow, 14 medium, 14 fast, then 10 slow. */
    @Test fun sudarshanKriya() {
        val c = SessionConfig(p("sudarshan_kriya"))
        val ph = BreathTimeline.build(c)
        assertEquals(624.0, BreathTimeline.totalSec(c), 1e-6)            // 10 min 24 s
        assertEquals("10 min 24 s", BreathTimeline.durationText(624.0))
        assertEquals(96, BreathTimeline.cycles(ph))
        assertTrue(ph.none { it.type == BreathPhaseType.HOLD_IN || it.type == BreathPhaseType.HOLD_OUT })
        assertEquals(listOf("Slow" to 15, "Medium" to 14, "Fast" to 14, "Slow" to 15, "Medium" to 14, "Fast" to 14, "Slow finish" to 10),
            ph.filter { it.type == BreathPhaseType.INHALE && it.breath == 1 }.map { it.stageName to it.stageBreaths })
        assertEquals(listOf(5.0, 3.0, 1.0), listOf("Slow", "Medium", "Fast").map { n -> ph.first { it.stageName == n }.durationSec })
        assertEquals(2, ph.last { it.stageName == "Fast" }.round)
        // Own counts, three rounds, and the rest with music only
        val own = c.copy(stageCycles = listOf(10, 10, 10, 5), cycles = 3 * 43, restSec = 300)
        assertEquals(3 * (100 + 60 + 20) + 50 + 300.0, BreathTimeline.totalSec(own), 1e-6)
        assertEquals(BreathPhaseType.REST, BreathTimeline.build(own).last().type)
        assertEquals(95, BreathTimeline.cycles(BreathTimeline.build(own)))
    }

    @Test fun suddenlySuggestedPracticesAreGentle() {
        for (h in 0..23) for (stress in listOf(20, 80)) {
            val r = PranayamaRecommender.recommend(PranayamaRecommender.Input(hour = h, stressPct = stress)).practice
            assertFalse("$h", r.advanced || r.id == PranayamaCatalog.SUDARSHAN_KRIYA)
        }
    }

    @Test fun addCycle_keepsWhatIsDone_andAddsOneBreath() {
        PranayamaCatalog.all.forEach { pr ->
            val a = BreathTimeline.build(SessionConfig(pr)); val t = a.last().endSec * 0.3
            val b = BreathTimeline.addCycle(a, t)
            val i = BreathTimeline.indexAt(a, t)
            assertEquals(pr.id, a.take(i + 1).map { it.startSec to it.type }, b.take(i + 1).map { it.startSec to it.type })
            assertEquals(pr.id, BreathTimeline.cycles(a) + 1, BreathTimeline.cycles(b))
            b.zipWithNext { x, y -> assertEquals(pr.id, x.endSec, y.startSec, 1e-6) }
            assertTrue(pr.id, b.last().endSec > a.last().endSec)
        }
        // Kriya: the breath goes to the part being done, not to the end
        val k = BreathTimeline.build(SessionConfig(p("sudarshan_kriya")))
        val more = BreathTimeline.addCycle(k, 160.0) // in Medium, round 1
        assertEquals(15, more.first { it.stageName == "Medium" }.stageBreaths)
        assertEquals(14, more.last { it.stageName == "Medium" }.stageBreaths)
        // Alternate nostrils go on alternating
        val n = BreathTimeline.addCycle(BreathTimeline.build(SessionConfig(p("anulom_vilom"), cycles = 3)), 1.0)
        assertEquals(CueRoute.RIGHT_NOSTRIL, n.first { it.cycle == 4 }.cue.route)
    }

    @Test fun everyExerciseAndMudraHasItsPage() {
        PranayamaCatalog.all.forEach { pr ->
            val e = ExerciseInfos.of(pr.id)!!
            assertTrue(pr.id, e.benefits.isNotEmpty() && e.howTo.size >= 2 && e.restrictions.isNotEmpty())
            assertEquals(pr.id, e.evidence == Evidence.NONE, e.evidence == Evidence.NONE && e.references.none { it.title.contains("trial") })
            e.references.forEach { assertTrue(it.url, it.url.startsWith("https://")) }
        }
        assertEquals(31, MudraInfos.groups.sumOf { MudraInfos.inGroup(it).size })
        // No page promises a cure
        val words = PranayamaCatalog.all.flatMap { ExerciseInfos.of(it.id)!!.let { e -> e.benefits + e.howTo } } + MudraCatalog.all.flatMap { MudraInfos.of(it.id)!!.benefits }
        assertTrue(words.none { w -> listOf("cure", "heals", "treats").any { it in w.lowercase() } })
    }

    @Test fun searchBySituation() {
        assertTrue(PranayamaCatalog.search("can't sleep").any { it.id == "four_seven_eight" })
        assertTrue(PranayamaCatalog.search("feeling cold").any { it.id == "surya_bhedana" })
        assertTrue(PranayamaCatalog.search("Bhramari").any { it.id == "bhramari" })
        assertEquals(27, PranayamaCatalog.search("").size)
    }

    @Test fun everyMudraHasALightAndADarkPicture() {
        val res = java.io.File("src/main/res")
        MudraCatalog.all.forEach { m -> listOf("drawable-nodpi", "drawable-night-nodpi").forEach { assertTrue("$it ${m.id}", java.io.File(res, "$it/mudra_${m.id}.webp").isFile) } }
    }
}
