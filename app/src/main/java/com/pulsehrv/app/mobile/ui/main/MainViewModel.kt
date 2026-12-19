package com.pulsehrv.app.mobile.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ReadingTags
import com.pulsehrv.app.mobile.TelemetryPacket
import com.pulsehrv.app.mobile.data.AppReadingsRepository
import com.pulsehrv.app.mobile.data.ReadingsRepository
import com.pulsehrv.app.mobile.data.TelemetryWatchLink
import com.pulsehrv.app.mobile.data.WatchLink
import com.pulsehrv.app.mobile.data.isWatchCharging
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The phone's own view of a manual reading: its countdown, and a start still waiting for the watch. */
data class MeasureState(
    val localMeasuring: Boolean = false,
    val localRemainingSeconds: Int = 180,
    val awaitingStart: Boolean = false,
    /** Asked for on this phone. Only such a reading opens the measuring screen; automatic ones stay in the bar. */
    val askedHere: Boolean = false
) {
    fun isMeasuring(packet: TelemetryPacket) =
        localMeasuring || (packet.isMeasuring180s && packet.remainingSeconds180s > 0)
    /** The watch's own countdown when it sends one, otherwise the phone's. */
    fun remainingSeconds(packet: TelemetryPacket) =
        if (packet.isMeasuring180s && packet.remainingSeconds180s > 0) packet.remainingSeconds180s else localRemainingSeconds
}

/** Things that happened, for the screen to tell the user (the wording stays in the screen). */
sealed interface MainEvent {
    data object StartingReading : MainEvent
    data object StartNotConfirmed : MainEvent
    data class StartRejected(val charging: Boolean) : MainEvent
    data object WatchCharging : MainEvent
    data object WatchOffBody : MainEvent
}

/** What a tap on the heart button did. */
enum class MeasureTap { CANCELLED, IGNORED, WATCH_CHARGING, ASK_ACTIVITY }

/**
 * The main screen's link to the watch and the readings: starting, following and cancelling a manual
 * reading, delete with undo, reconnect. The screen draws this state and calls these functions; it
 * never talks to the watch or the readings store itself.
 */
class MainViewModel(
    private val watch: WatchLink,
    private val readings: ReadingsRepository,
    private val now: () -> Long = System::currentTimeMillis
) : ViewModel() {

    val packet: StateFlow<TelemetryPacket> = watch.packet
    val isConnected: StateFlow<Boolean> = watch.isConnected
    val sessions: StateFlow<List<MeasurementSession>> = readings.sessions

    private val _measure = MutableStateFlow(MeasureState())
    val measure: StateFlow<MeasureState> = _measure.asStateFlow()

    private val _events = Channel<MainEvent>(Channel.BUFFERED)
    val events: Flow<MainEvent> = _events.receiveAsFlow()

    private var startTimeout: Job? = null
    private var countdown: Job? = null

    init {
        // The watch reports a reading running (or finished): follow its countdown.
        viewModelScope.launch {
            watch.packet.map { it.isMeasuring180s to it.remainingSeconds180s }.distinctUntilChanged().collect { (running, remaining) ->
                // The watch's last packet of a reading says "measuring" with 0 s left. Taking that as
                // a running reading opened a fresh 3:00 countdown on app open after a reading.
                if (running && remaining > 0) {
                    val askedHere = _measure.value.run { if (localMeasuring) askedHere else awaitingStart }
                    setAwaitingStart(false)
                    _measure.update { it.copy(localRemainingSeconds = remaining, askedHere = askedHere) }
                    setLocalMeasuring(true)
                } else if (_measure.value.localMeasuring) {
                    stopLocal()
                }
            }
        }
        // The watch refused or stopped a reading (charging / not on wrist). Old refusals are ignored.
        viewModelScope.launch {
            watch.startRejected.collect { r ->
                if (r == null || now() - r.second > 20_000L) return@collect
                setAwaitingStart(false)
                stopLocal()
                _events.trySend(MainEvent.StartRejected(charging = r.first == "CHARGING"))
            }
        }
        // Tell the user once when the watch goes on charge or comes off the wrist.
        viewModelScope.launch {
            var prevOnBody = true
            var prevCharging = false
            combine(watch.packet, watch.isConnected) { p, c -> Triple(p.isOnBody, p.isWatchCharging, c) }
                .distinctUntilChanged()
                .collect { (onBody, charging, connected) ->
                    if (!connected) return@collect
                    if (charging && !prevCharging) _events.trySend(MainEvent.WatchCharging)
                    else if (!charging && !onBody && prevOnBody) _events.trySend(MainEvent.WatchOffBody)
                    prevOnBody = onBody
                    prevCharging = charging
                }
        }
    }

    /** Heart button: cancels a running reading, or asks what the user is doing before starting one. */
    fun onMeasureButtonTapped(): MeasureTap {
        val p = watch.packet.value
        val m = _measure.value
        return when {
            m.isMeasuring(p) -> { cancelReading(); MeasureTap.CANCELLED }
            m.awaitingStart -> MeasureTap.IGNORED // a start is already on its way to the watch
            p.isWatchCharging -> MeasureTap.WATCH_CHARGING
            else -> { watch.setPendingTags(""); MeasureTap.ASK_ACTIVITY }
        }
    }

    /** Asks the watch for a 3-minute reading. The countdown opens only when the watch confirms. */
    fun startReading(activity: String, tags: Set<String>) {
        watch.setPendingTags(ReadingTags.join(tags))
        watch.setPendingActivity(activity)
        setAwaitingStart(true)
        watch.startReading()
    }

    fun cancelReading() {
        stopLocal()
        watch.cancelReading()
    }

    fun reconnect() = watch.reconnect()

    fun deleteReading(session: MeasurementSession) = readings.delete(session.id)
    fun undoDelete(session: MeasurementSession) = readings.save(session)

    private fun setAwaitingStart(on: Boolean) {
        if (on == _measure.value.awaitingStart) return
        startTimeout?.cancel()
        _measure.update { it.copy(awaitingStart = on) }
        if (!on) return
        _events.trySend(MainEvent.StartingReading)
        startTimeout = viewModelScope.launch {
            delay(START_TIMEOUT_MS)
            if (_measure.value.awaitingStart) {
                _measure.update { it.copy(awaitingStart = false) }
                watch.clearUnconfirmedStart()
                _events.trySend(MainEvent.StartNotConfirmed)
            }
        }
    }

    private fun setLocalMeasuring(on: Boolean) {
        if (on == _measure.value.localMeasuring) return
        countdown?.cancel()
        _measure.update { it.copy(localMeasuring = on) }
        if (!on) return
        countdown = viewModelScope.launch {
            while (_measure.value.localRemainingSeconds > 0 && _measure.value.localMeasuring) {
                delay(1000L)
                _measure.update { it.copy(localRemainingSeconds = it.localRemainingSeconds - 1) }
            }
            _measure.update { it.copy(localMeasuring = false) }
        }
    }

    private fun stopLocal() {
        setLocalMeasuring(false)
        _measure.update { it.copy(localRemainingSeconds = 0) }
    }

    companion object {
        const val START_TIMEOUT_MS = 15_000L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]!!
                MainViewModel(TelemetryWatchLink(app), AppReadingsRepository(app))
            }
        }
    }
}
