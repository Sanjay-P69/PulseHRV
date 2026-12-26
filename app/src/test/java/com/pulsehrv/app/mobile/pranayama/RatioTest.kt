package com.pulsehrv.app.mobile.pranayama

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RatioTest {
    private fun p(id: String) = PranayamaCatalog.byId(id)!!

    @Test fun `the normal ratio is written from the in-breath`() {
        assertEquals("1 : 1.75 : 2 : 0", Ratio.text(Ratio.normal(p("four_seven_eight"))))
        assertEquals("1 : 1 : 1 : 1", Ratio.text(Ratio.normal(p("box"))))
        assertEquals("1 : 0 : 0.75 : grows", Ratio.text(Ratio.normal(p("progressive_empty")), grows = true))
    }

    @Test fun `level, rounding and build-up do not count as a change, own seconds do`() {
        PranayamaCatalog.all.filterNot { it.isMultiStage }.forEach { x ->
            Difficulty.entries.forEach { d ->
                val c = SessionConfig(x, difficulty = d)
                assertTrue("${x.id} $d", Ratio.same(Ratio.normal(x), Ratio.of(c.secondsOf(0)), c.ramp != null))
            }
            val c = SessionConfig(x, build = BuildUp(on = true, steps = 7))
            assertTrue(x.id, Ratio.same(Ratio.normal(x), Ratio.of(c.secondsOf(0)), c.ramp != null))
        }
        assertFalse(Ratio.same(Ratio.normal(p("four_seven_eight")), Ratio.of(listOf(4.0, 4.0, 8.0, 0.0))))
    }

    @Test fun `an exercise offers Slow down and Build up, or says why not`() {
        PranayamaCatalog.all.forEach { x ->
            val c = SessionConfig(x)
            assertEquals(x.id, c.canGrow, c.noSlowDown == null)
            assertEquals(x.id, c.canBuildUp, c.noBuildUp == null)
        }
        assertEquals(setOf("Long Out-breath", "Humming Bee", "Om Breath", "Side-to-Side", "Ocean Breath", "Cool Tongue"), PranayamaCatalog.all.filter { SessionConfig(it).canBuildUp }.map { it.name }.toSet())
        assertNotNull(SessionConfig(p("box")).noBuildUp)
    }

    @Test fun `alternate-nostril exercises always show their hand position`() {
        assertEquals(MudraCatalog.VISHNU, MudraCatalog.shown(null, p("anulom_vilom"))?.id)
        assertEquals("gyan", MudraCatalog.shown("gyan", p("anulom_vilom"))?.id)
        assertNull(MudraCatalog.shown(null, p("box")))
    }
}
