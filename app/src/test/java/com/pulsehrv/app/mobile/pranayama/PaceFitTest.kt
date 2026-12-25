package com.pulsehrv.app.mobile.pranayama

import com.pulsehrv.app.mobile.MonthlyNote
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaceFitTest {
    private val phases = BreathTimeline.build(SessionConfig(PranayamaCatalog.paceTest))

    /** A heart sample every 2 s, swinging [amp](stage) either side of 65 in time with each breath. */
    private fun heart(amp: (String) -> Double) = (0 until phases.last().endSec.toInt() step 2).map { s ->
        val p = phases.last { it.startSec <= s + 0.5 }
        val breath = phases.filter { it.cycle == p.cycle }
        val x = (s + 0.5 - breath.first().startSec) / breath.sumOf { it.durationSec }
        listOf(s, (65 + amp(p.stageName) * sin(2 * PI * x)).toInt(), 0)
    }

    @Test fun testLastsTenMinutesOverFivePaces() {
        assertEquals(600.0, phases.last().endSec, 1.0)
        assertEquals(listOf(6.5, 6.0, 5.5, 5.0, 4.5), PaceFit.paces(heart { 6.0 }, phases).map { it.bpm })
    }

    @Test fun widestSwingIsTheBestPace() {
        val paces = PaceFit.paces(heart { if (it.startsWith("5.5")) 10.0 else 4.0 }, phases)
        val best = PaceFit.best(paces)!!
        assertEquals(5.5, best.bpm, 0.0)
        assertTrue(best.fit.followPct > 80)
        assertEquals(20.0, best.fit.swing, 2.5)
    }

    @Test fun aSteadyHeartHasNoBestPace() {
        assertNull(PaceFit.best(PaceFit.paces(heart { 0.0 }, phases)))
        assertNull(PaceFit.fit(heart { 5.0 }.take(5), phases))
    }

    @Test fun monthlyNoteSetsLastMonthBesideTheOneBefore() {
        val now = MonthlyNote.monthStart(1_790_000_000_000L, 0) + 3_600_000L
        val r = PracticeRecord("calm_six", 30, 600, 5.0, null, MonthlyNote.monthStart(now, 1) + 1000, true, followPct = 60)
        val text = MonthlyNote.text(PracticeData(history = listOf(r, r.copy(timestamp = MonthlyNote.monthStart(now, 2) + 1000))), emptyList(), emptyList(), now)!!
        assertEquals("Breathing: 1 session, 10 min (month before: 1).\nHeart in time with the guide: 60%.", text)
        assertNull(MonthlyNote.text(PracticeData(), emptyList(), emptyList(), now))
    }
}
