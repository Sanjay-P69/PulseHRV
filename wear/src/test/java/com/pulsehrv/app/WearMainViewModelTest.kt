package com.pulsehrv.app

import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WearMainViewModelTest {

    private class FakeLink : WatchServiceLink {
        var snap = ServiceSnapshot()
        var score: LatestScore.Score? = null
        val commands = mutableListOf<String>()
        override fun snapshot() = snap
        override fun latestScore() = score
        override fun lastSkip(now: Long): Pair<Long, String>? = null
        override fun startServiceIfNeeded() { commands += "init" }
        override fun startReading() { commands += "start" }
        override fun cancelReading() { commands += "cancel" }
        override fun setExercise(start: Boolean) { commands += "exercise:$start" }
        override fun toggleAutoReadings() { commands += "auto" }
        override fun togglePhoneLink() { commands += "phone" }
    }

    private val sessionA = MeasurementSession(id = "A", energyWelltory = 60)
    private val sessionB = MeasurementSession(id = "B", energyWelltory = 72)
    private fun measuring(last: MeasurementSession? = sessionA, trigger: String = "MANUAL_180S") =
        ServiceSnapshot(isMeasuring = true, lastSession = last, activeTrigger = trigger)
    private fun idle(last: MeasurementSession? = sessionA) = ServiceSnapshot(lastSession = last)

    @Test fun screenOrder_refusedMeasuringExerciseResultHome() {
        val all = ServiceSnapshot(isMeasuring = true, exerciseActive = true, startRejectedReason = "CHARGING")
        assertEquals(WearScreen.REFUSED, wearUiState(all, null, null, sessionB, refused = true).screen)
        assertTrue(wearUiState(all, null, null, null, refused = true).refusedCharging)
        assertEquals(WearScreen.MEASURING, wearUiState(all, null, null, sessionB, refused = false).screen)
        assertEquals(WearScreen.EXERCISE, wearUiState(all.copy(isMeasuring = false), null, null, sessionB, false).screen)
        assertEquals(WearScreen.EXERCISE, wearUiState(ServiceSnapshot(exerciseCoolDown = true), null, null, null, false).screen)
        assertEquals(WearScreen.RESULT, wearUiState(ServiceSnapshot(), null, null, sessionB, false).screen)
        assertEquals(WearScreen.HOME, wearUiState(ServiceSnapshot(), null, null, null, false).screen)
    }

    @Test fun unchangedService_givesAnEqualState() {
        // So the watch screen doesn't redraw every half-second when nothing changed.
        val snap = ServiceSnapshot(remainingSec = 42)
        assertEquals(wearUiState(snap, null, null, null, false), wearUiState(snap, null, null, null, false))
    }

    @Test fun refusal_olderThanAppOpen_isNotShown() {
        // The app opened at 100 s (ack starts there); a refusal from earlier is old news.
        assertFalse(refusalShown(rejectedAtMs = 1_000L, ackAtMs = 100_000L))
        assertFalse(refusalShown(rejectedAtMs = 0L, ackAtMs = 0L))
    }

    @Test fun refusal_staysUntilOk() {
        assertTrue(refusalShown(rejectedAtMs = 120_000L, ackAtMs = 100_000L))
        // OK pressed at 121 s.
        assertFalse(refusalShown(rejectedAtMs = 120_000L, ackAtMs = 121_000L))
        // A newer refusal shows again.
        assertTrue(refusalShown(rejectedAtMs = 130_000L, ackAtMs = 121_000L))
    }

    @Test fun finishedManualReading_showsResult() {
        var w = ReadingWatch()
        w = w.next(measuring(), 0L).first
        val (afterEnd, result) = w.next(idle(sessionB), 1_000L)
        assertEquals("B", result?.id)
        assertFalse(afterEnd.active)
    }

    @Test fun sessionSavedJustAfterMeasuringStops_stillShowsResult() {
        var w = ReadingWatch().next(measuring(), 0L).first
        val (waiting, none) = w.next(idle(sessionA), 1_000L)
        assertEquals(null, none)
        w = waiting
        assertEquals("B", w.next(idle(sessionB), 3_000L).second?.id)
    }

    @Test fun cancelledReading_showsNoResult() {
        var w = ReadingWatch().next(measuring(), 0L).first
        w = w.next(idle(sessionA), 1_000L).first
        // Nothing new within 5 s: the watch stops waiting, so a later exercise session isn't taken for it.
        w = w.next(idle(sessionA), 7_000L).first
        assertFalse(w.active)
        assertEquals(null, w.next(idle(sessionB), 8_000L).second)
    }

    @Test fun autoReading_showsNoResult() {
        val w = ReadingWatch().next(measuring(trigger = "HOURLY_SCHEDULED"), 0L).first
        assertEquals(null, w.next(idle(sessionB), 1_000L).second)
    }

    @Test fun resultAndRefusal_flowThroughTheViewModel() {
        var clock = 1_000_000L
        val link = FakeLink()
        val vm = WearMainViewModel(link) { clock }
        val watcher = CoroutineScope(Dispatchers.Main.immediate).apply { launch { vm.state.collect {} } }
        val looper = shadowOf(Looper.getMainLooper())

        link.snap = measuring(); looper.idleFor(Duration.ofMillis(600))
        link.snap = idle(sessionB.copy(isLowQuality = true)); clock += 1_000; looper.idleFor(Duration.ofMillis(600))
        assertEquals(WearScreen.RESULT, vm.state.value.screen)
        assertTrue(vm.state.value.resultLowQuality)

        vm.retryReading(); looper.idleFor(Duration.ofMillis(600))
        assertEquals(null, vm.state.value.result)
        assertEquals("start", link.commands.last())

        link.snap = idle(sessionB).copy(startRejectedAtMs = clock + 10, startRejectedReason = "OFF_BODY")
        clock += 1_000; looper.idleFor(Duration.ofMillis(600))
        assertEquals(WearScreen.REFUSED, vm.state.value.screen)
        clock += 10_000; looper.idleFor(Duration.ofMillis(600))
        assertEquals(WearScreen.REFUSED, vm.state.value.screen) // no 3 s timeout any more
        vm.dismissRefusal(); looper.idleFor(Duration.ofMillis(600))
        assertEquals(WearScreen.HOME, vm.state.value.screen)
        watcher.cancel()
    }

    @Test fun stateFollowsTheService_andButtonsSendCommands() {
        val link = FakeLink()
        val vm = WearMainViewModel(link) { 1_000_000L }
        val watcher = CoroutineScope(Dispatchers.Main.immediate).apply { launch { vm.state.collect {} } }
        link.snap = ServiceSnapshot(isMeasuring = true, remainingSec = 120)
        link.score = LatestScore.Score(energy = 70, rmssd = 45, timestamp = 5L)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(5_100))
        assertEquals(WearScreen.MEASURING, vm.state.value.screen)
        assertEquals(120, vm.state.value.service.remainingSec)
        assertEquals(70, vm.state.value.latest?.energy)
        assertFalse(vm.state.value.refused)

        vm.onSensorPermissionGranted(); vm.startReading(); vm.cancelReading()
        vm.setExercise(true); vm.toggleAutoReadings(); vm.togglePhoneLink()
        assertEquals(listOf("init", "start", "cancel", "exercise:true", "auto", "phone"), link.commands)
        watcher.cancel()
    }
}
