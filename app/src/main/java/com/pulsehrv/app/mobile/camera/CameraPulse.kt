package com.pulsehrv.app.mobile.camera

import com.pulsehrv.app.PpgBeatDetector
import com.pulsehrv.app.RawIbi
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.SessionIbiEntity
import kotlin.math.roundToInt

/**
 * Pure logic for a camera pulse reading (fingertip over the lens, flash on). No Android imports, so
 * it is unit-tested. Same method as Welltory / the published smartphone-PPG papers: the average red
 * level of each frame rises and falls with every heartbeat; [PpgBeatDetector] (shared with the watch)
 * finds the beats in it.
 */
object CameraPulse {

    /** Frames from the first seconds are dropped while the camera's exposure and the finger settle. */
    const val WARM_UP_MS = 10_000L

    enum class Finger { ON_LENS, NO_FINGER, TOO_BRIGHT }

    /**
     * Whether a frame shows a fingertip lit by the flash, from the frame's average brightness (Y) and
     * red-difference (V / Cr, 128 = neutral) of the camera's YUV image. A covered lens is evenly red
     * and mid-bright; an uncovered one is grey/coloured; a lightly touching finger lets the flash
     * swamp the sensor (nearly white).
     */
    fun finger(meanY: Double, meanV: Double): Finger = when {
        meanV < 150.0 || meanY < 25.0 -> Finger.NO_FINGER
        meanY > 235.0 -> Finger.TOO_BRIGHT
        else -> Finger.ON_LENS
    }

    /** Average red level of a frame from its YUV averages (BT.601: R = Y + 1.402 (V - 128)). */
    fun red(meanY: Double, meanV: Double): Float = (meanY + 1.402 * (meanV - 128.0)).toFloat()

    /**
     * True when the pulse is too faint to count: the beat-to-beat swing of the red level over the
     * last few seconds is under 0.1 % of its level. That happens when the finger presses too hard
     * (it squeezes the blood out) or the lens is not covered by the fingertip pad.
     */
    fun pulseTooWeak(values: List<Float>): Boolean {
        if (values.size < 60) return false
        val mean = values.average()
        if (mean <= 0) return true
        // Swing after removing slow drift: compare each value with the average of its neighbours
        val w = 15
        var maxDev = 0.0
        for (i in w until values.size - w) {
            var s = 0.0
            for (k in i - w..i + w) s += values[k]
            maxDev = maxOf(maxDev, kotlin.math.abs(values[i] - s / (2 * w + 1)))
        }
        return maxDev / mean < 0.001
    }

    /** Beats found so far, for the live counter and the final reading. */
    fun beats(times: LongArray, values: FloatArray): List<RawIbi> = PpgBeatDetector.detect(times, values)

    /**
     * The new reading and its beats, ready for [com.pulsehrv.app.mobile.ReadingRecalc.recalc] which
     * fills in RMSSD, Stress, Energy and the rest with the same maths as watch readings.
     */
    fun session(
        id: String,
        startMs: Long,
        durationSeconds: Int,
        ibis: List<RawIbi>,
        tags: String = "",
    ): Pair<MeasurementSession, SessionIbiEntity> {
        val ms = ibis.map { it.ibiMs }.sorted()
        val medianIbi = if (ms.isEmpty()) 0 else ms[ms.size / 2]
        val hr = if (medianIbi > 0) (60_000.0 / medianIbi).roundToInt() else 0
        val total = (ibis.maxOfOrNull { it.seq } ?: -1) + 1
        val raw = PpgBeatDetector.export(ibis)
        val session = MeasurementSession(
            id = id,
            timestamp = startMs,
            triggerType = MeasurementSession.CAMERA_TRIGGER,
            durationSeconds = durationSeconds,
            sampleCount = ibis.size,
            heartRateAvg = hr,
            heartRateMin = if (ms.isEmpty()) 0 else (60_000.0 / ms.last()).roundToInt(),
            heartRateMax = if (ms.isEmpty()) 0 else (60_000.0 / ms.first()).roundToInt(),
            rawIbiCount = ibis.size,
            sensorSource = "Phone camera",
            activityContext = "REST",
            ibiRaw = raw,
            ibiTotalBeats = total,
            ibiSensorHr = hr,
            ppgIbis = raw,
            beatSource = "PULSE",
            tags = tags,
        )
        return session to SessionIbiEntity(id, raw, total, hr)
    }

    /**
     * The watch reading taken together with camera reading [camera]: the watch reading that started
     * closest to it, within 4 minutes (a watch reading may be stamped at its end). Null if the watch reading hasn't arrived (or wasn't taken).
     */
    fun pairedWatchReading(camera: MeasurementSession, all: List<MeasurementSession>): MeasurementSession? =
        all.asSequence()
            .filter { !it.isCamera && kotlin.math.abs(it.timestamp - camera.timestamp) <= 240_000L }
            .minByOrNull { kotlin.math.abs(it.timestamp - camera.timestamp) }
}
