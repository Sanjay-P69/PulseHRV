package com.pulsehrv.app.mobile.ui.strap

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pulsehrv.app.RawIbi
import com.pulsehrv.app.mobile.MeasurementHistoryRepository
import com.pulsehrv.app.mobile.ReadingRecalc
import com.pulsehrv.app.mobile.strap.StrapLink
import com.pulsehrv.app.mobile.strap.StrapReading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class StrapUiState(
    val link: StrapLink.State = StrapLink.State.IDLE,
    val found: List<StrapLink.Found> = emptyList(),
    val bpm: Int? = null,
    val contact: Boolean = true,
    /** Seconds left of a reading; null when none is running. */
    val secondsLeft: Int? = null,
    val beats: Int = 0,
    val resultId: String? = null,
    val failReason: String? = null,
    /** This reading is the day's morning reading. */
    val morning: Boolean = false,
)

/** Finds the strap, shows the live heart rate and takes a 3-minute reading, the watch's started at the same moment. */
class StrapViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("pulse_prefs", 0)
    private val _state = MutableStateFlow(StrapUiState())
    val state = _state.asStateFlow()

    private val rr = ArrayList<RawIbi>()
    private var seq = 0
    /** Beats were missed since the last one kept. */
    private var gap = false
    private var job: Job? = null
    private var lastPacket = 0L

    private val link = StrapLink(app) { p ->
        val now = System.currentTimeMillis()
        synchronized(rr) {
            if (!p.contact || now - lastPacket > GAP_MS) gap = true
            if (_state.value.secondsLeft != null && p.contact) p.rrMs.forEach { ms ->
                if (gap && rr.isNotEmpty()) seq++
                gap = false
                rr.add(RawIbi(seq++, ms))
            }
        }
        lastPacket = now
        _state.update { it.copy(bpm = p.bpm.takeIf { b -> b > 0 && p.contact }, contact = p.contact, beats = synchronized(rr) { rr.size }) }
    }

    init {
        viewModelScope.launch { link.state.collect { s -> _state.update { it.copy(link = s) } } }
        viewModelScope.launch { link.found.collect { f -> _state.update { it.copy(found = f) } } }
    }

    /** Connects to the strap used last, or looks for one. Call once the permission is held. */
    fun open() {
        if (link.state.value != StrapLink.State.IDLE && link.state.value != StrapLink.State.BLUETOOTH_OFF) return
        val known = prefs.getString(KEY, null)
        if (known != null) link.connect(known) else link.search()
    }

    fun search() = link.search()

    fun choose(address: String) {
        prefs.edit().putString(KEY, address).apply()
        link.connect(address)
    }

    fun setMorning(on: Boolean) = _state.update { it.copy(morning = on) }

    fun start() {
        synchronized(rr) { rr.clear(); seq = 0; gap = false }
        MeasurementHistoryRepository.strapRunning = true
        lastPacket = System.currentTimeMillis()
        val startMs = System.currentTimeMillis()
        _state.update { it.copy(secondsLeft = SECONDS, beats = 0, resultId = null, failReason = null) }
        job?.cancel()
        job = viewModelScope.launch {
            var left = SECONDS
            while (left > 0) {
                delay(250)
                val now = System.currentTimeMillis()
                if (now - lastPacket > SILENT_MS) {
                    MeasurementHistoryRepository.strapRunning = false
                    _state.update { it.copy(secondsLeft = null, failReason = "The strap stopped sending. Wet its pads, wear it snugly and try again.") }
                    return@launch
                }
                left = (SECONDS - (now - startMs) / 1000).toInt().coerceAtLeast(0)
                _state.update { it.copy(secondsLeft = left) }
            }
            finish(startMs)
        }
    }

    private suspend fun finish(startMs: Long) {
        val beats = synchronized(rr) { rr.toList() }
        val morning = _state.value.morning
        MeasurementHistoryRepository.strapRunning = false
        if (beats.size < MIN_BEATS || beats.sumOf { it.ibiMs } < SECONDS * 750) {
            _state.update { it.copy(secondsLeft = null, failReason = "Too much of the three minutes was lost. Wet the pads, tighten the strap and keep still.") }
            return
        }
        val ctx = getApplication<Application>()
        val (session, ibis) = withContext(Dispatchers.Default) {
            val (s, b) = StrapReading.session(UUID.randomUUID().toString(), startMs, SECONDS, beats, morning)
            val (tolerance, cap) = ReadingRecalc.currentSetting(ctx)
            ReadingRecalc.recalc(s, b, tolerance, cap) to b
        }
        MeasurementHistoryRepository.addSession(session)
        MeasurementHistoryRepository.saveIbis(session.id, ibis.raw, ibis.totalBeats, ibis.sensorHrAvg)
        if (!session.isLowQuality) MeasurementHistoryRepository.writeToHealthConnect(session)
        // A second reading is not another morning reading.
        _state.update { it.copy(secondsLeft = null, resultId = session.id, morning = it.morning && session.isLowQuality) }
    }

    /** Back to the ready view after a result. */
    fun again() = _state.update { it.copy(resultId = null, failReason = null) }

    /** Stops a reading and lets the strap go. */
    fun close() {
        job?.cancel()
        MeasurementHistoryRepository.strapRunning = false
        link.close()
        _state.value = StrapUiState()
    }

    override fun onCleared() = close()

    private companion object {
        const val KEY = "strap_address"
        const val SECONDS = 180
        const val MIN_BEATS = 100
        const val SILENT_MS = 15_000L
        const val GAP_MS = 3_000L
    }
}
