package com.pulsehrv.app.mobile.pranayama

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pulsehrv.app.mobile.ui.FakeReadings
import com.pulsehrv.app.mobile.ui.pranayama.PranayamaSetupViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SetupIsKeptTest {
    private val store = PracticeStore(ApplicationProvider.getApplicationContext<Context>())
    private fun page(id: String) = PranayamaSetupViewModel(FakeReadings(emptyList()), store).apply { load(id) }

    @Test fun lengthAndPaceComeBack_evenWithoutStarting() {
        page("long_out").apply { setDurationSec(720.0); stepBase(0.5) }
        val again = page("long_out").state.value!!
        assertEquals(true, again.isRemembered)
        assertEquals(page("long_out").state.value!!.config.baseInhaleSec, again.config.baseInhaleSec, 0.0)
        assertEquals(BreathTimeline.cyclesForDuration(SessionConfig(again.practice), 720.0), again.config.cycles)
    }

    @Test fun kriyaBreathsRoundsAndRestComeBack() {
        page("sudarshan_kriya").apply { stepStage(0, -3); setRounds(3); setRest(true) }
        val c = page("sudarshan_kriya").state.value!!.config
        assertEquals(12, c.stages[0].cycles); assertEquals(3, c.passes); assertEquals(300, c.restSec)
    }

    @Test fun morningSetsCanChange_andResetBringsTheOwnersSetBack() {
        page("bright_morning").apply { stepStage(0, -3); setRounds(1) }
        val c = page("bright_morning").state.value!!.config
        assertEquals(5, c.stages[0].cycles); assertEquals(1, c.passes); assertEquals(32, BreathTimeline.cycles(BreathTimeline.build(c)))
        page("bright_morning").resetToDefault()
        assertEquals(listOf(8, 2, 10, 3, 10, 2), page("bright_morning").state.value!!.config.stages.map { it.cycles })
        assertEquals(2, page("bright_morning").state.value!!.config.passes)
    }

    @Test fun onlyLookingOrResettingKeepsNothing() {
        page("calm_six")
        assertNull(store.settings("calm_six"))
        page("calm_six").apply { setDurationSec(600.0); resetToDefault() }
        assertNull(store.settings("calm_six"))
    }

    @Test fun ownSecondsAreStoredAtOnce_andEveryScreenSeesTheSameLength() {
        val page = page("box").apply { stepPart(0, 0, 0.5); stepPart(0, 2, 0.5) }
        val stored = PracticeStats.configFor(PranayamaCatalog.byId("box")!!, store.settings("box"))
        assertEquals(listOf(4.5, 4.0, 4.5, 4.0), stored.secondsOf(0))
        assertEquals(page.state.value!!.totalSec, BreathTimeline.totalSec(stored), 0.0)
    }

    @Test fun gettingSlowerNeverOverridesTheOwnSeconds() {
        page("calm_six").apply { stepPart(0, 0, -0.5); setGrow(true) }
        val c = page("calm_six").state.value!!.config
        assertEquals(4.5, c.secondsOf(0)[0], 0.0)
        assertEquals(true, c.grow)
    }

    @Test fun aStartedPracticeIsRecentStraightAway() {
        store.started("long_out", 5_000L)
        assertEquals("long_out", PracticeStats.recent(store.data.value, java.time.LocalDate.now()).first().practice.id)
    }
}
