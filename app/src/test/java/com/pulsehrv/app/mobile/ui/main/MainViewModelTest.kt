package com.pulsehrv.app.mobile.ui.main

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ui.FakeReadings
import com.pulsehrv.app.mobile.ui.FakeWatch
import com.pulsehrv.app.mobile.ui.advance
import com.pulsehrv.app.mobile.ui.idle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MainViewModelTest {

    private val readings = FakeReadings(listOf(MeasurementSession(id = "a", timestamp = 1_000L), MeasurementSession(id = "b", timestamp = 2_000L)))
    private val watch = FakeWatch()
    private var clock = 100_000L
    private lateinit var vm: MainViewModel
    private val events = mutableListOf<MainEvent>()
    private val scope = CoroutineScope(Dispatchers.Main.immediate)

    @Before fun setUp() {
        vm = MainViewModel(watch, readings) { clock }
        scope.launch { vm.events.collect { events += it } }
        idle()
    }

    @After fun tearDown() = scope.cancel()

    @Test fun deleteThenUndo_bringsTheReadingBack() {
        val b = readings.sessions.value.first { it.id == "b" }
        vm.deleteReading(b)
        assertEquals(listOf("a"), readings.sessions.value.map { it.id })
        vm.undoDelete(b)
        assertEquals(setOf("a", "b"), readings.sessions.value.map { it.id }.toSet())
    }

    @Test fun startReading_sendsTagsAndActivityBeforeStarting() {
        assertEquals(MeasureTap.ASK_ACTIVITY, vm.onMeasureButtonTapped())
        vm.startReading("WORK_FOCUS", setOf("coffee"))
        idle()
        assertEquals(listOf("tags:", "tags:coffee", "activity:WORK_FOCUS", "start"), watch.commands)
        assertTrue(vm.measure.value.awaitingStart)
        assertEquals(listOf<MainEvent>(MainEvent.StartingReading), events)
        // A second tap while the watch hasn't answered does nothing.
        assertEquals(MeasureTap.IGNORED, vm.onMeasureButtonTapped())
    }

    @Test fun startNotConfirmedIn15s_clearsTheNotificationAndTellsTheUser() {
        vm.startReading("REST", emptySet())
        advance(MainViewModel.START_TIMEOUT_MS + 100)
        assertFalse(vm.measure.value.awaitingStart)
        assertTrue("clearStart" in watch.commands)
        assertEquals(MainEvent.StartNotConfirmed, events.last())
    }

    @Test fun watchConfirms_countdownFollowsTheWatchAndNoTimeout() {
        vm.startReading("REST", emptySet())
        watch.packet.value = watch.packet.value.copy(isMeasuring180s = true, remainingSeconds180s = 170)
        idle()
        assertFalse(vm.measure.value.awaitingStart)
        assertTrue(vm.measure.value.localMeasuring)
        assertEquals(170, vm.measure.value.localRemainingSeconds)
        advance(3_000)
        assertEquals(167, vm.measure.value.localRemainingSeconds)
        advance(MainViewModel.START_TIMEOUT_MS)
        assertFalse("clearStart" in watch.commands)
        // The watch says it's done: the phone's countdown stops.
        watch.packet.value = watch.packet.value.copy(isMeasuring180s = false, remainingSeconds180s = 0)
        idle()
        assertFalse(vm.measure.value.localMeasuring)
    }

    @Test fun onlyAReadingAskedForHere_opensTheMeasuringScreen() {
        fun running(sec: Int) { watch.packet.value = watch.packet.value.copy(isMeasuring180s = sec > 0, remainingSeconds180s = sec); idle() }
        running(180)                                              // the hourly reading
        assertTrue(vm.measure.value.localMeasuring)
        assertFalse(vm.measure.value.askedHere)
        running(170); assertFalse(vm.measure.value.askedHere)
        running(0)
        vm.startReading("REST", emptySet()); idle()               // the owner taps Measure
        running(180); assertTrue(vm.measure.value.askedHere)
        running(170); assertTrue(vm.measure.value.askedHere)
        running(0)
        running(180); assertFalse(vm.measure.value.askedHere)     // the next hourly one
    }

    @Test fun heartButtonWhileMeasuring_cancelsOnTheWatch() {
        watch.packet.value = watch.packet.value.copy(isMeasuring180s = true, remainingSeconds180s = 100)
        idle()
        assertEquals(MeasureTap.CANCELLED, vm.onMeasureButtonTapped())
        assertTrue("cancel" in watch.commands)
        assertFalse(vm.measure.value.localMeasuring)
        assertEquals(0, vm.measure.value.localRemainingSeconds)
    }

    @Test fun heartButtonWhileCharging_doesNotStart() {
        watch.packet.value = watch.packet.value.copy(isCharging = true)
        idle()
        assertEquals(MeasureTap.WATCH_CHARGING, vm.onMeasureButtonTapped())
        assertTrue(watch.commands.isEmpty())
        assertEquals(listOf<MainEvent>(MainEvent.WatchCharging), events) // no "Starting reading"
    }

    @Test fun recentRefusal_stopsTheStart_oldRefusalIsIgnored() {
        watch.startRejected.value = "OFF_BODY" to (clock - 60_000L)
        idle()
        assertTrue(events.isEmpty())
        vm.startReading("REST", emptySet())
        watch.startRejected.value = "CHARGING" to clock
        idle()
        assertFalse(vm.measure.value.awaitingStart)
        assertEquals(MainEvent.StartRejected(charging = true), events.last())
    }

    @Test fun watchComesOffTheWrist_toldOnce() {
        watch.packet.value = watch.packet.value.copy(isOnBody = false)
        idle()
        watch.packet.value = watch.packet.value.copy(isOnBody = false, heartRate = 70)
        idle()
        assertEquals(listOf<MainEvent>(MainEvent.WatchOffBody), events)
    }
}
