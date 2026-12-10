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

    @Test fun screenOrder_refusedThenMeasuringThenExerciseThenHome() {
        val now = 100_000L
        val all = ServiceSnapshot(isMeasuring = true, exerciseActive = true, startRejectedAtMs = now - 1000L, startRejectedReason = "CHARGING")
        assertEquals(WearScreen.REFUSED, wearUiState(all, null, null, now).screen)
        assertTrue(wearUiState(all, null, null, now).refusedCharging)
        // The refusal is shown for 3 s only.
        assertEquals(WearScreen.MEASURING, wearUiState(all, null, null, now + 2500L).screen)
        assertEquals(WearScreen.EXERCISE, wearUiState(all.copy(isMeasuring = false), null, null, now + 5000L).screen)
        assertEquals(WearScreen.EXERCISE, wearUiState(ServiceSnapshot(exerciseCoolDown = true), null, null, now).screen)
        assertEquals(WearScreen.HOME, wearUiState(ServiceSnapshot(), null, null, now).screen)
    }

    @Test fun unchangedService_givesAnEqualState() {
        // So the watch screen doesn't redraw every half-second when nothing changed.
        val snap = ServiceSnapshot(remainingSec = 42)
        assertEquals(wearUiState(snap, null, null, 10_000L), wearUiState(snap, null, null, 10_500L))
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
