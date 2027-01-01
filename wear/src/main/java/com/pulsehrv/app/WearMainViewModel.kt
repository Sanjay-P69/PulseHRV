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
import kotlinx.coroutines.flow.MutableStateFlow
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
    val intervalMode: String = "1H",
    /** 300 for a beat reading (stops at 300 clean beats), 0 for a timed one; beats counted so far. */
    val beatTarget: Int = 0,
    val beatsCounted: Int = 0
)

/** The screen the watch shows, picked in this order. */
enum class WearScreen { REFUSED, MEASURING, EXERCISE, RESULT, HOME }

data class WearUiState(
    val service: ServiceSnapshot = ServiceSnapshot(),
    val latest: LatestScore.Score? = null,
    /** Last skipped auto reading in the past 24 h: (time, reason). */
    val lastSkip: Pair<Long, String>? = null,
    /** The manual reading that just finished, shown until Done / Try again. */
    val result: MeasurementSession? = null,
    /** "Can't measure" is waiting for OK. */
    val refused: Boolean = false,
    /** Past readings, newest first. */
    val recent: List<LatestScore.Reading> = emptyList(),
    /** A phone is in reach of the watch. */
    val phoneNearby: Boolean = true,
    /** Scheduled readings may be late until Android's permission is given. */
    val needsAlarm: Boolean = false
) {
    val refusedCharging get() = service.startRejectedReason == "CHARGING"
    val resultLowQuality get() = result?.isLowQuality == true

    val screen get() = when {
        refused -> WearScreen.REFUSED
        service.isMeasuring -> WearScreen.MEASURING
        service.exerciseActive || service.exerciseCoolDown -> WearScreen.EXERCISE
        result != null -> WearScreen.RESULT
        else -> WearScreen.HOME
    }
}

fun wearUiState(
    service: ServiceSnapshot,
    latest: LatestScore.Score?,
    lastSkip: Pair<Long, String>?,
    result: MeasurementSession?,
    refused: Boolean,
    recent: List<LatestScore.Reading> = emptyList(),
    phoneNearby: Boolean = true,
    needsAlarm: Boolean = false
) = WearUiState(service, latest, lastSkip, result, refused, recent, phoneNearby, needsAlarm)

/** How long the reading screen is held for a reading the service has not reported yet. */
const val STARTING_MS = 4_000L

/** The reading just asked for, shown as already running until the service says so (or [STARTING_MS] pass). */
fun startingSnapshot(snap: ServiceSnapshot, asked: Pair<Long, Int>?, now: Long): ServiceSnapshot =
    if (asked == null || snap.isMeasuring || now - asked.first >= STARTING_MS) snap
    else snap.copy(isMeasuring = true, remainingSec = 180, measurementTotalSec = 180, activeTrigger = "MANUAL_180S",
        beatTarget = asked.second, beatsCounted = 0, packet = snap.packet.copy(signalWeak = false, rmssd = 0f))

/** A refusal is shown when it happened after the last OK (or after the app opened). */
fun refusalShown(rejectedAtMs: Long, ackAtMs: Long): Boolean = rejectedAtMs > 0L && rejectedAtMs > ackAtMs

/**
 * Follows one manual reading from start to its saved session. The service may save the session a
 * moment before or after it stops measuring, so after the end it waits up to [WAIT_MS] for a new one;
 * a cancelled reading never gets one and the wait just runs out.
 */
data class ReadingWatch(val active: Boolean = false, val beforeId: String? = null, val endedAtMs: Long = 0L) {
    /** The next watch state, and the finished session when one just arrived. */
    fun next(snap: ServiceSnapshot, now: Long): Pair<ReadingWatch, MeasurementSession?> {
        if (snap.isMeasuring) {
            if (snap.activeTrigger != "MANUAL_180S") return ReadingWatch() to null
            return (if (active) copy(endedAtMs = 0L) else ReadingWatch(true, snap.lastSession?.id)) to null
        }
        if (!active) return this to null
        val s = snap.lastSession
        if (s != null && s.id != beforeId) return ReadingWatch() to s
        val ended = if (endedAtMs == 0L) now else endedAtMs
        return (if (now - ended > WAIT_MS) ReadingWatch() else copy(endedAtMs = ended)) to null
    }

    companion object { const val WAIT_MS = 5_000L }
}

/** The watch app's view of the sensor service, and the commands it sends it. Replaced by a fake in tests. */
interface WatchServiceLink {
    fun snapshot(): ServiceSnapshot
    fun latestScore(): LatestScore.Score?
    fun recentReadings(): List<LatestScore.Reading> = emptyList()
    fun phoneNearby(): Boolean = true
    fun needsAlarm(): Boolean = false
    fun lastSkip(now: Long): Pair<Long, String>?
    /** Starts the service if it isn't running (after the sensor permission is granted). */
    fun startServiceIfNeeded()
    fun startReading()
    /** Starts a reading that stops at 300 clean beats. */
    fun startBeatReading() {}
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
        intervalMode = prefs.getString(HourlyMeasurementReceiver.PREF_INTERVAL_MODE, "1H") ?: "1H",
        beatTarget = PulseSensorService.beatTarget,
        beatsCounted = PulseSensorService.beatsCounted
    )

    override fun latestScore() = LatestScore.load(app)
    override fun recentReadings() = LatestScore.recent(app)

    @Volatile private var nearby = true
    /** The last answer, while the next one is asked for. */
    override fun phoneNearby(): Boolean {
        com.google.android.gms.wearable.Wearable.getNodeClient(app).connectedNodes.addOnSuccessListener { nearby = it.isNotEmpty() }
        return nearby
    }

    override fun needsAlarm() = HourlyMeasurementReceiver.needsPermission(app)

    override fun lastSkip(now: Long) = WatchState.lastSkip(prefs.getString("skip_log", "") ?: "", now)

    override fun startServiceIfNeeded() {
        if (!PulseSensorService.isRunning) app.startForegroundService(intent(PulseSensorService.ACTION_INIT))
    }
    override fun startReading() { app.startForegroundService(intent(PulseSensorService.ACTION_START_MANUAL_180S)) }
    override fun startBeatReading() { app.startForegroundService(intent(PulseSensorService.ACTION_START_MANUAL_BEATS)) }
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

    private var watch = ReadingWatch()
    private val result = MutableStateFlow<MeasurementSession?>(null)
    /** Refusals at or before this time are not shown: the app's start, then each OK. */
    private val refusalAckAt = MutableStateFlow(now())

    /** A reading asked for on the watch that the service has not begun yet: when, and its beat target. */
    private val starting = MutableStateFlow<Pair<Long, Int>?>(null)

    /** The request the service has taken up. Kept beside each snapshot, so the two never disagree for a moment. */
    private var taken: Pair<Long, Int>? = null

    private val service = flow {
        while (true) {
            val snap = link.snapshot()
            val (w, finished) = watch.next(snap, now())
            watch = w
            if (finished != null) result.value = finished
            if (snap.isMeasuring) taken = starting.value
            emit(snap to taken)
            delay(500L)
        }
    }
    private data class Saved(val latest: LatestScore.Score?, val skip: Pair<Long, String>?, val recent: List<LatestScore.Reading>, val nearby: Boolean, val needsAlarm: Boolean)
    private val saved = flow {
        while (true) {
            emit(Saved(link.latestScore(), link.lastSkip(now()), link.recentReadings(), link.phoneNearby(), link.needsAlarm()))
            delay(5000L)
        }
    }

    // No clock in the state itself: an unchanged state is equal, so the screen only redraws on a real change.
    // Built on first use, so a reading asked for as the app opens is already in the first picture.
    val state: StateFlow<WearUiState> by lazy { combine(service, saved, result, refusalAckAt, starting) { (snap, done), s, res, ack, asked ->
        wearUiState(startingSnapshot(snap, asked.takeIf { it !== done }, now()), s.latest, s.skip, res, refusalShown(snap.startRejectedAtMs, ack), s.recent, s.nearby, s.needsAlarm)
    }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000L),
        wearUiState(startingSnapshot(link.snapshot(), starting.value, now()), link.latestScore(), null, null, refused = false)
    ) }

    fun onSensorPermissionGranted() = link.startServiceIfNeeded()
    fun startReading() = begin(0) { link.startReading() }
    fun startBeatReading() = begin(BEAT_TARGET) { link.startBeatReading() }
    /** The reading screen comes up at once: no old result or Home while the service gets going. */
    private fun begin(beats: Int, start: () -> Unit) { starting.value = now() to beats; result.value = null; start() }
    fun cancelReading() { watch = ReadingWatch(); starting.value = null; link.cancelReading() }
    fun dismissResult() { result.value = null }
    fun retryReading() { dismissResult(); startReading() }
    fun dismissRefusal() { starting.value = null; refusalAckAt.value = now() }
    fun setExercise(start: Boolean) = link.setExercise(start)
    fun toggleAutoReadings() = link.toggleAutoReadings()
    fun togglePhoneLink() = link.togglePhoneLink()

    companion object {
        private const val BEAT_TARGET = 300
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { WearMainViewModel(ServiceLink(this[APPLICATION_KEY]!!)) }
        }
    }
}
