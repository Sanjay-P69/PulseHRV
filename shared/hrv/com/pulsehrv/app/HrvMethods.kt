package com.pulsehrv.app

import kotlin.math.sqrt

/** The ways PulseHRV can turn one reading into HRV numbers, shown side by side for comparison. */
enum class HrvMethod(val title: String, val explain: String) {
    SAMSUNG("Samsung beats", "Beats found by the watch's own sensor software, cleaned by our filter."),
    PULSE_SIGNAL("Our beat finder", "We find the beats ourselves in the raw pulse light signal, the way Welltory does, then clean them. The default.")
}

/** One method's numbers for one reading. [available] is false when the reading has no data for it. */
data class MethodResult(
    val method: HrvMethod,
    val available: Boolean,
    val rmssd: Float = 0f,
    val sdnn: Float = 0f,
    val heartRate: Int = 0,
    /** Share of beats kept after cleaning, 0–100. */
    val qualityPct: Int = 0,
    val beatsUsed: Int = 0,
    val isLowQuality: Boolean = true
)

object HrvMethods {
    /** Reading uses our own beats; otherwise Samsung's (the stored beat source of a reading). */
    const val SOURCE_PULSE = "PULSE"
    const val SOURCE_SAMSUNG = "SAMSUNG"

    /**
     * Our beats are good enough to work a reading out from: at least 100 clean beats and the
     * usual quality gate (not low quality). Otherwise the reading falls back to Samsung's beats.
     */
    fun pulseUsable(beats: List<RawIbi>, sensorHr: Int, tolerance: Double): Boolean {
        if (beats.size < 100) return false
        val r = IbiArtifactFilter.filter(beats, (beats.last().seq + 1), sensorHr, tolerance)
        return !r.isLowQuality && r.validIbiCount >= 100
    }

    /**
     * Our beats look much noisier than Samsung's on the same reading: RMSSD more than 1.5 x
     * Samsung's + 5 ms. In five paired tests with Welltory ours ran 1.15–1.37 x Samsung's when
     * right, and 2.2 x when wrong (jittery beat timing). Only judged when Samsung's beats are good.
     */
    fun pulseNoisy(pulse: List<RawIbi>, samsung: List<RawIbi>, samsungTotal: Int, sensorHr: Int, tolerance: Double): Boolean {
        val s = run(HrvMethod.SAMSUNG, samsung, samsungTotal, sensorHr, tolerance, Double.MAX_VALUE)
        if (!s.available || s.isLowQuality || s.rmssd <= 0f) return false
        val p = run(HrvMethod.PULSE_SIGNAL, pulse, (pulse.lastOrNull()?.seq ?: -1) + 1, sensorHr, tolerance, Double.MAX_VALUE)
        return p.available && p.rmssd > 1.5f * s.rmssd + 5f
    }

    /**
     * Runs every method on the same reading. [samsung] are the watch sensor's beats, [pulseSignal]
     * our own beats from the raw PPG ("" when the reading was taken before they were recorded).
     */
    fun compare(
        samsung: List<RawIbi>, samsungTotalBeats: Int, sensorHr: Int,
        pulseSignal: List<RawIbi>, tolerance: Double, capMs: Double = Double.MAX_VALUE
    ): List<MethodResult> = listOf(
        run(HrvMethod.SAMSUNG, samsung, samsungTotalBeats, sensorHr, tolerance, capMs),
        run(HrvMethod.PULSE_SIGNAL, pulseSignal, (pulseSignal.lastOrNull()?.seq ?: -1) + 1, sensorHr, tolerance, capMs)
    )

    fun run(method: HrvMethod, beats: List<RawIbi>, totalBeats: Int, sensorHr: Int, tolerance: Double, capMs: Double): MethodResult {
        if (beats.size < 10) return MethodResult(method, available = false)
        val r = IbiArtifactFilter.filter(beats, totalBeats, sensorHr, tolerance)
        val rmssd = if (r.consecutivePairs.size >= 2) IbiArtifactFilter.rmssd(r.consecutivePairs, clipMs = capMs) else 0f
        return MethodResult(
            method = method,
            available = true,
            rmssd = round1(rmssd),
            sdnn = sdnn(r.cleanedIbis),
            heartRate = r.consistentHrAvg,
            qualityPct = ((1f - r.artifactRatio) * 100).toInt().coerceIn(0, 100),
            beatsUsed = r.validIbiCount,
            isLowQuality = r.isLowQuality
        )
    }

    private fun sdnn(ibis: List<Int>): Float {
        if (ibis.size < 5) return 0f
        val m = ibis.average()
        return round1(sqrt(ibis.sumOf { (it - m) * (it - m) } / (ibis.size - 1)).toFloat())
    }

    private fun round1(v: Float) = (v * 10).toInt() / 10f
}
