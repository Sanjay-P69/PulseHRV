package com.pulsehrv.app.mobile.ui.camera

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pulsehrv.app.mobile.MeasurementHistoryRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ReadingRecalc
import com.pulsehrv.app.mobile.camera.CameraPulse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class CameraPhase { READY, WAITING_FOR_FINGER, WARM_UP, MEASURING, SAVING, DONE, FAILED }

data class CameraUiState(
    val phase: CameraPhase = CameraPhase.READY,
    /** Also taking a watch reading at the same time, for comparing the two. */
    val paired: Boolean = false,
    val finger: CameraPulse.Finger = CameraPulse.Finger.NO_FINGER,
    val pulseWeak: Boolean = false,
    val secondsLeft: Int = 0,
    val totalSeconds: Int = 0,
    val beats: Int = 0,
    /** Recent red levels (about 5 s), for the live pulse wave. */
    val wave: List<Float> = emptyList(),
    val resultId: String? = null,
    val failReason: String = "",
)

/**
 * Runs a camera reading: collects one red level per frame (from the camera analyser thread), drops
 * the warm-up, then turns the frames into beats and saves a reading with the same maths as the watch.
 */
class CameraReadingViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(CameraUiState())
    val state: StateFlow<CameraUiState> = _state.asStateFlow()

    private val lock = Any()
    private val times = ArrayList<Long>(8_000)
    private val values = ArrayList<Float>(8_000)
    private val recent = ArrayDeque<Float>()
    private var lastFinger = CameraPulse.Finger.NO_FINGER
    private var warmUpStart = 0L   // frame time (ms) the finger first covered the lens
    private var measureStartWall = 0L
    private var job: Job? = null

    fun start(paired: Boolean) {
        synchronized(lock) { times.clear(); values.clear(); recent.clear(); warmUpStart = 0L }
        val total = if (paired) PAIRED_SECONDS else CAMERA_SECONDS
        _state.value = CameraUiState(
            phase = CameraPhase.WAITING_FOR_FINGER, paired = paired,
            secondsLeft = total, totalSeconds = total
        )
        job?.cancel()
        job = viewModelScope.launch { tick() }
    }

    fun cancel() {
        job?.cancel()
        _state.value = CameraUiState()
    }

    /** Called from the camera analyser thread for every frame. */
    fun onFrame(timeMs: Long, meanY: Double, meanV: Double) {
        val finger = CameraPulse.finger(meanY, meanV)
        synchronized(lock) {
            lastFinger = finger
            if (finger != CameraPulse.Finger.ON_LENS) return
            val red = CameraPulse.red(meanY, meanV)
            if (warmUpStart == 0L) warmUpStart = timeMs
            recent.addLast(red)
            while (recent.size > WAVE_FRAMES) recent.removeFirst()
            // Frames during warm-up are only shown, not measured; a finger lifted leaves a gap
            // in the times, which the beat finder treats as a break.
            if (timeMs - warmUpStart >= CameraPulse.WARM_UP_MS) { times.add(timeMs); values.add(red) }
        }
    }

    private suspend fun tick() {
        var lastBeatCount = 0L
        while (viewModelScope.isActive) {
            delay(250)
            val s = _state.value
            if (s.phase !in setOf(CameraPhase.WAITING_FOR_FINGER, CameraPhase.WARM_UP, CameraPhase.MEASURING)) return
            val (finger, wave, measuring) = synchronized(lock) {
                Triple(lastFinger, recent.toList(), times.isNotEmpty())
            }
            val now = System.currentTimeMillis()
            var phase = s.phase
            if (phase == CameraPhase.WAITING_FOR_FINGER && finger == CameraPulse.Finger.ON_LENS) phase = CameraPhase.WARM_UP
            if (phase == CameraPhase.WARM_UP && measuring) { phase = CameraPhase.MEASURING; measureStartWall = now }
            val left = if (phase == CameraPhase.MEASURING)
                (s.totalSeconds - ((now - measureStartWall) / 1000).toInt()).coerceAtLeast(0) else s.totalSeconds
            var beats = s.beats
            if (phase == CameraPhase.MEASURING && now - lastBeatCount > 2_000) {
                lastBeatCount = now
                beats = withContext(Dispatchers.Default) { snapshotBeats().size }
            }
            _state.update {
                it.copy(
                    phase = phase, finger = finger, wave = wave, secondsLeft = left, beats = beats,
                    pulseWeak = finger == CameraPulse.Finger.ON_LENS && CameraPulse.pulseTooWeak(wave)
                )
            }
            if (phase == CameraPhase.MEASURING && left == 0) { finish(); return }
        }
    }

    private fun snapshotBeats() = synchronized(lock) {
        times.toLongArray() to values.toFloatArray()
    }.let { (t, v) -> CameraPulse.beats(t, v) }

    private suspend fun finish() {
        _state.update { it.copy(phase = CameraPhase.SAVING) }
        val ctx = getApplication<Application>()
        val total = _state.value.totalSeconds
        val result = withContext(Dispatchers.Default) {
            val ibis = snapshotBeats()
            if (ibis.size < MIN_BEATS) return@withContext null
            val (session, beats) = CameraPulse.session(
                id = UUID.randomUUID().toString(),
                startMs = measureStartWall,
                durationSeconds = total,
                ibis = ibis,
            )
            val (tol, cap) = ReadingRecalc.currentSetting(ctx)
            ReadingRecalc.recalc(session, beats, tol, cap) to beats
        }
        if (result == null) {
            _state.update {
                it.copy(phase = CameraPhase.FAILED, failReason = "Too few clear beats. Rest your fingertip lightly over the camera and flash, and keep still.")
            }
            return
        }
        val (session, beats) = result
        if (ctx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) withContext(Dispatchers.IO) { saveSignal(ctx, session.id) }
        MeasurementHistoryRepository.addSession(session)
        MeasurementHistoryRepository.saveIbis(session.id, beats.raw, beats.totalBeats, beats.sensorHrAvg)
        _state.update { it.copy(phase = CameraPhase.DONE, resultId = session.id) }
    }

    /** Debug builds only: the frame-by-frame red level, for checking the beat finder against it. */
    private fun saveSignal(ctx: Application, id: String) {
        val (t, v) = synchronized(lock) { times.toLongArray() to values.toFloatArray() }
        val dir = java.io.File(ctx.filesDir, "camera_debug").apply { mkdirs() }
        java.io.File(dir, "$id.csv").bufferedWriter().use { w ->
            w.write("t_ms,red\n")
            for (i in t.indices) w.write("${t[i]},${v[i]}\n")
        }
    }

    companion object {
        const val CAMERA_SECONDS = 120
        /** Matches the watch's 3-minute reading, so the paired readings cover the same beats. */
        const val PAIRED_SECONDS = 180
        private const val WAVE_FRAMES = 150
        private const val MIN_BEATS = 40

        fun cameraReadings(all: List<MeasurementSession>) = all.filter { it.isCamera }
    }
}
