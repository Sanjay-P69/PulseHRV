package com.pulsehrv.app

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/** What the sensor service publishes, read in one go. */
data class ServiceSnapshot(
    val isMeasuring: Boolean = false,
    val remainingSec: Int = 0,
    val packet: TelemetryPacket = TelemetryPacket(),
    val lastSession: MeasurementSession? = null,
    val autoReadingsOn: Boolean = true,
    val phoneConnected: Boolean = true,
    val exerciseActive: Boolean = false,
    val exerciseCoolDown: Boolean = false,
    val exerciseStartMs: Long = 0L,
    val measurementTotalSec: Int = 180,
    val activeTrigger: String = "MANUAL_180S",
    val startRejectedReason: String = "",
    val startRejectedAtMs: Long = 0L,
    /** Auto-reading interval chosen on the phone. */
    val intervalMode: String = "1H"
)

/** The screen the watch shows, picked in this order. */
enum class WearScreen { REFUSED, MEASURING, EXERCISE, HOME }

data class WearUiState(
    val service: ServiceSnapshot = ServiceSnapshot(),
    val latest: LatestScore.Score? = null,
    /** Last skipped auto reading in the past 24 h: (time, reason). */
    val lastSkip: Pair<Long, String>? = null,
    /** A refused or stopped reading is explained for ~3 s, then the screen moves on by itself. */
    val refused: Boolean = false
) {
    val refusedCharging get() = service.startRejectedReason == "CHARGING"

    val screen get() = when {
        refused -> WearScreen.REFUSED
        service.isMeasuring -> WearScreen.MEASURING
        service.exerciseActive || service.exerciseCoolDown -> WearScreen.EXERCISE
        else -> WearScreen.HOME
    }
}

fun wearUiState(service: ServiceSnapshot, latest: LatestScore.Score?, lastSkip: Pair<Long, String>?, now: Long) =
    WearUiState(service, latest, lastSkip, refused = now - service.startRejectedAtMs < 3000L)

/** The watch app's view of the sensor service, and the commands it sends it. Replaced by a fake in tests. */
interface WatchServiceLink {
    fun snapshot(): ServiceSnapshot
    fun latestScore(): LatestScore.Score?
    fun lastSkip(now: Long): Pair<Long, String>?
    /** Starts the service if it isn't running (after the sensor permission is granted). */
    fun startServiceIfNeeded()
    fun startReading()
    fun cancelReading()
    fun setExercise(start: Boolean)
    fun toggleAutoReadings()
    fun togglePhoneLink()
}

/** The real link: the service's published fields and intents to it, as the screen used before. */
class ServiceLink(context: Context) : WatchServiceLink {
    private val app = context.applicationContext
    private val prefs get() = app.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE)

    override fun snapshot() = ServiceSnapshot(
        isMeasuring = PulseSensorService.isMeasuring180s,
        remainingSec = PulseSensorService.remainingSeconds,
        packet = PulseSensorService.lastPacket,
        lastSession = PulseSensorService.lastSession,
        autoReadingsOn = PulseSensorService.hourlySyncEnabled,
        phoneConnected = PulseSensorService.isMobileConnected,
        exerciseActive = PulseSensorService.exerciseActive,
        exerciseCoolDown = PulseSensorService.exerciseCoolDown,
        exerciseStartMs = PulseSensorService.exerciseStartMs,
        measurementTotalSec = PulseSensorService.measurementTotalSec,
        activeTrigger = PulseSensorService.activeTrigger,
        startRejectedReason = PulseSensorService.startRejectedReason,
        startRejectedAtMs = PulseSensorService.startRejectedAtMs,
        intervalMode = prefs.getString(HourlyMeasurementReceiver.PREF_INTERVAL_MODE, "1H") ?: "1H"
    )

    override fun latestScore() = LatestScore.load(app)
    override fun lastSkip(now: Long) = WatchState.lastSkip(prefs.getString("skip_log", "") ?: "", now)

    override fun startServiceIfNeeded() {
        if (!PulseSensorService.isRunning) app.startForegroundService(intent(PulseSensorService.ACTION_INIT))
    }
    override fun startReading() { app.startForegroundService(intent(PulseSensorService.ACTION_START_MANUAL_180S)) }
    override fun cancelReading() { app.startService(intent(PulseSensorService.ACTION_CANCEL_180S)) }
    override fun setExercise(start: Boolean) {
        if (start) app.startForegroundService(intent(PulseSensorService.ACTION_START_EXERCISE))
        else app.startService(intent(PulseSensorService.ACTION_STOP_EXERCISE))
    }
    override fun toggleAutoReadings() { app.startService(intent(PulseSensorService.ACTION_TOGGLE_HOURLY_SYNC)) }
    override fun togglePhoneLink() { app.startService(intent(PulseSensorService.ACTION_TOGGLE_MOBILE_CONNECTION)) }

    private fun intent(action: String) = Intent(app, PulseSensorService::class.java).setAction(action)
}

/**
 * The watch app's screen state and actions. The screen draws [state] and calls these functions;
 * it never reads the service's fields or sends it intents itself. While the screen is shown it
 * checks the service every 0.5 s and the saved score and skip log every 5 s, as before.
 */
class WearMainViewModel(
    private val link: WatchServiceLink,
    private val now: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val service = flow { while (true) { emit(link.snapshot() to now()); delay(500L) } }
    private val saved = flow { while (true) { emit(link.latestScore() to link.lastSkip(now())); delay(5000L) } }

    // No clock in the state itself: an unchanged state is equal, so the screen only redraws on a real change.
    val state: StateFlow<WearUiState> = combine(service, saved) { (snap, time), (latest, skip) ->
        wearUiState(snap, latest, skip, time)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), wearUiState(link.snapshot(), link.latestScore(), null, now()))

    fun onSensorPermissionGranted() = link.startServiceIfNeeded()
    fun startReading() = link.startReading()
    fun cancelReading() = link.cancelReading()
    fun setExercise(start: Boolean) = link.setExercise(start)
    fun toggleAutoReadings() = link.toggleAutoReadings()
    fun togglePhoneLink() = link.togglePhoneLink()

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { WearMainViewModel(ServiceLink(this[APPLICATION_KEY]!!)) }
        }
    }
}
