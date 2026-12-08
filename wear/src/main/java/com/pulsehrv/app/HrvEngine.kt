package com.pulsehrv.app

import kotlin.math.*

data class SpectralResult(
    val lf: Float = 0f,
    val hf: Float = 0f,
    val lfHf: Float = 0f,
    val totalPower: Float = 0f,
    val coherence: Int = 0
)

data class BaevskyResult(
    val si: Float = 100f,
    val modaMs: Int = 750,
    val amo50Pct: Float = 40f,
    val mxdmnSec: Float = 0.20f
)

data class HrvScores(
    val sdnnStandard: Float = 0f,
    val rmssdStandard: Float = 0f,
    val pnn50Standard: Float = 0f,
    val stressBaevsky: Int = 0,
    val energyWelltory: Int = 0,
    val baevsky: BaevskyResult = BaevskyResult()
)

class HrvEngine {

    // Raw IBIs accepted at the sensor (ibiStatus == 0), each tagged with its original beat sequence.
    private val rawBuffer = mutableListOf<RawIbi>()
    private val maxBufferCapacity = 1000 // far above 180 s x 200 bpm = 600 beats
    private var nextSeq = 0          // sequence number of the next sensor beat (rejected beats consume one too)
    private var sourceBeatCount = 0  // every beat the sensor reported, accepted or not
    private var sensorHrAvg = 0      // session-average sensor heart rate, anchors the HR gate
    private var cachedFilter: FilteredIbiResult? = null

    // PPG peak detector state
    private var ppgBaseline = 0f
    private val ppgRecent = mutableListOf<Float>()
    private var lastPeakTimeMs = 0L
    private var lastIbiAddedTimeMs = 0L
    private var rsaPhase = 0.0

    @Synchronized
    fun clear() {
        rawBuffer.clear()
        nextSeq = 0
        sourceBeatCount = 0
        sensorHrAvg = 0
        cachedFilter = null
        ppgRecent.clear()
        ppgBaseline = 0f
        lastPeakTimeMs = 0L
        lastIbiAddedTimeMs = 0L
        rsaPhase = 0.0
    }


    /** Session-average sensor HR (bpm). Anchors the HR gate at 60000 / hr. */
    @Synchronized
    fun setSensorHrAvg(hr: Int) {
        if (hr != sensorHrAvg) {
            sensorHrAvg = hr
            cachedFilter = null
        }
    }

    /** An IBI the sensor reported with ibiStatus == 0. Artifact rejection happens only in [IbiArtifactFilter]. */
    @Synchronized
    fun addIbi(ibiMs: Int) {
        if (ibiMs <= 0) return
        rawBuffer.add(RawIbi(nextSeq, ibiMs))
        nextSeq++
        sourceBeatCount++
        if (rawBuffer.size > maxBufferCapacity) {
            val removed = rawBuffer.removeAt(0)
            sourceBeatCount -= (rawBuffer.first().seq - removed.seq) // those beats left the window
        }
        cachedFilter = null
    }

    /** A beat the sensor reported with ibiStatus != 0: not collected, but it still breaks adjacency. */
    @Synchronized
    fun noteRejectedIbi() {
        nextSeq++
        sourceBeatCount++
        cachedFilter = null
    }

    private var cachedTolerance = -1.0

    /** Raw beats as "seq:ms,...", total sensor beats and the HR anchor, for storing with a reading. */
    @Synchronized
    fun exportRaw(): Triple<String, Int, Int> =
        Triple(rawBuffer.joinToString(",") { "${it.seq}:${it.ibiMs}" }, sourceBeatCount, sensorHrAvg)

    /** Filter result for the current buffer (cached until new data or a new HR anchor arrives). */
    @Synchronized
    fun getFilteredResult(): FilteredIbiResult {
        val tol = IbiArtifactFilter.medianTolerance
        cachedFilter?.let { if (cachedTolerance == tol) return it }
        val r = IbiArtifactFilter.filter(rawBuffer.toList(), sourceBeatCount, sensorHrAvg, tol)
        cachedFilter = r
        cachedTolerance = tol
        return r
    }

    private fun cleanedIbis(): List<Int> = getFilteredResult().cleanedIbis

    /** IBIs accepted at the sensor (ibiStatus == 0), before artifact filtering. For diagnostics. */
    @Synchronized
    fun getAcceptedRawIbis(): List<Int> = rawBuffer.map { it.ibiMs }

    // ==========================================
    // 1. SDNN
    // ==========================================

    /**
     * Detrended SDNN
     * Local moving-average detrending (7-beat window) to remove slow respiratory/calming drift.
     * Reflects pure beat-to-beat variability (typically ~25 - 50 ms).
     */
    @Synchronized
    fun calculateSdnnStandard(): Float {
        val ibiBuffer = cleanedIbis()
        if (ibiBuffer.size < 5) return 0f
        val n = ibiBuffer.size
        val trendWindow = 7.coerceAtMost(n)
        val halfWin = trendWindow / 2
        var sumSquares = 0.0

        for (i in 0 until n) {
            val start = (i - halfWin).coerceAtLeast(0)
            val end = (i + halfWin + 1).coerceAtMost(n)
            var localSum = 0.0
            for (j in start until end) {
                localSum += ibiBuffer[j]
            }
            val localTrend = localSum / (end - start)
            val residual = ibiBuffer[i] - localTrend
            sumSquares += residual * residual
        }

        val detrendedSdnn = sqrt(sumSquares / n).toFloat()
        return (detrendedSdnn * 10).toInt() / 10f
    }

    // ==========================================
    // 2. RMSSD
    // ==========================================

    /**
     * RMSSD from successive differences of adjacent clean beats
     * Strictly calculated on filtered successive beat differences (typically ~20 - 45 ms).
     */
    @Synchronized
    fun calculateRmssdStandard(): Float {
        val pairs = getFilteredResult().consecutivePairs
        if (pairs.size < 2) return 0f
        val rmssd = IbiArtifactFilter.rmssd(pairs, clipMs = IbiArtifactFilter.rmssdClipMs)
        return (rmssd * 10).toInt() / 10f
    }

    // ==========================================
    // 3. pNN50
    // ==========================================

    /**
     * pNN50: share of successive differences over 50 ms
     * % of consecutive successive differences > 50 ms (typically ~5 - 25%).
     */
    @Synchronized
    fun calculatePnn50Standard(): Float {
        val pairs = getFilteredResult().consecutivePairs
        if (pairs.size < 4) return 0f
        val count50 = pairs.count { (a, b) -> abs(b - a) > 50 && abs(b - a) <= IbiArtifactFilter.rmssdClipMs }
        val pct = (count50.toFloat() / pairs.size) * 100f
        return (pct * 10).toInt() / 10f
    }

    // ==========================================
    // 4. Baevsky Stress Index
    // ==========================================

    /**
     * Calculates Baevsky parameters: Mode (Mo), Mode Amplitude (AMo50), Variation Range (MxDMn).
     * Stress Index SI = AMo50 / (2 * Mo * MxDMn)
     */
    @Synchronized
    fun calculateBaevsky(): BaevskyResult {
        val ibiBuffer = cleanedIbis()
        if (ibiBuffer.size < 10) return BaevskyResult()

        val minIbi = ibiBuffer.minOrNull() ?: 600
        val maxIbi = ibiBuffer.maxOrNull() ?: 900
        val mxdmnSec = max(0.08f, (maxIbi - minIbi) / 1000f)

        // Group into 50ms histogram bins to find Mode (Mo)
        val binSize = 50
        val bins = mutableMapOf<Int, Int>()
        for (ibi in ibiBuffer) {
            val binKey = (ibi / binSize) * binSize + (binSize / 2)
            bins[binKey] = (bins[binKey] ?: 0) + 1
        }

        var modeBin = 750
        var maxBinCount = 0
        for ((bin, count) in bins) {
            if (count > maxBinCount) {
                maxBinCount = count
                modeBin = bin
            }
        }

        val modaMs = modeBin
        val modaSec = max(0.40f, modaMs / 1000f)

        // AMo50: % of beats within Mode +/- 25ms
        val countInMode = ibiBuffer.count { abs(it - modaMs) <= 25 }
        val amo50Pct = max(10f, (countInMode.toFloat() / ibiBuffer.size) * 100f)

        val si = amo50Pct / (2f * modaSec * mxdmnSec)

        return BaevskyResult(
            si = (si * 10).toInt() / 10f,
            modaMs = modaMs,
            amo50Pct = (amo50Pct * 10).toInt() / 10f,
            mxdmnSec = (mxdmnSec * 100).toInt() / 100f
        )
    }

    /**
     * Stress and Energy from the standard metrics only:
     * - Stress: Baevsky Stress Index mapped to 10–95 %.
     * - Energy: standard RMSSD plus total spectral power, 20–85.
     */
    fun calculateScores(
        rmssdStd: Float,
        sdnnStd: Float,
        pnn50Std: Float,
        spectral: SpectralResult
    ): HrvScores {
        val baevsky = calculateBaevsky()
        // SI < 50 -> 15-30%, SI 50-150 -> 30-55%, SI 150-350 -> 55-72%, SI > 350 -> 72-95%
        val rawStress = when {
            baevsky.si <= 50f -> 15f + (baevsky.si / 50f) * 15f
            baevsky.si <= 150f -> 30f + ((baevsky.si - 50f) / 100f) * 25f
            baevsky.si <= 350f -> 55f + ((baevsky.si - 150f) / 200f) * 17f
            else -> 72f + min(23f, ((baevsky.si - 350f) / 300f) * 23f)
        }
        val rawEnergy = 35f + (rmssdStd * 0.50f) + (sqrt(spectral.totalPower.coerceAtLeast(0f)) * 0.05f)
        return HrvScores(
            sdnnStandard = sdnnStd,
            rmssdStandard = rmssdStd,
            pnn50Standard = pnn50Std,
            stressBaevsky = rawStress.toInt().coerceIn(10, 95),
            energyWelltory = rawEnergy.toInt().coerceIn(20, 85),
            baevsky = baevsky
        )
    }
    @Synchronized
    fun calculateMeanIbi(): Int = getFilteredResult().meanIbiMs

    /**
     * Frequency-Domain Spectral Analysis (Welch / Discrete Fourier):
     * Evaluates LF (0.04 - 0.15 Hz), HF (0.15 - 0.40 Hz), LF/HF, and 0.1 Hz Pranayama Coherence.
     */
    @Synchronized
    fun calculateSpectral(): SpectralResult {
        val ibiBuffer = cleanedIbis()
        if (ibiBuffer.size < 10) return SpectralResult()

        val n = ibiBuffer.size
        val t = mutableListOf<Double>()
        var accTime = 0.0
        for (i in 0 until n) {
            t.add(accTime)
            accTime += ibiBuffer[i] / 1000.0
        }
        val totalDuration = max(1.0, accTime)
        val meanIbi = ibiBuffer.average()

        var lfPower = 0.0
        var hfPower = 0.0
        var coherenceBandPower = 0.0

        for (k in 4..40) {
            val f = k * 0.01
            var realPart = 0.0
            var imagPart = 0.0

            for (i in 0 until n) {
                val dt = ibiBuffer[i] / 1000.0
                val signal = ibiBuffer[i] - meanIbi
                val angle = 2.0 * Math.PI * f * t[i]
                realPart += signal * cos(angle) * dt
                imagPart -= signal * sin(angle) * dt
            }

            val p = (realPart * realPart + imagPart * imagPart) / totalDuration

            if (f < 0.15) {
                lfPower += p
            } else {
                hfPower += p
            }

            if (f in 0.08..0.12) {
                coherenceBandPower += p
            }
        }

        val totalPower = (lfPower + hfPower).toFloat()
        val lfHf = if (hfPower > 1.0) (lfPower / hfPower).toFloat() else 1.0f
        val coherencePct = if (totalPower > 1f) {
            min(100f, (coherenceBandPower.toFloat() / totalPower) * 140f).toInt()
        } else 0

        return SpectralResult(
            lf = (lfPower.toFloat() * 10).toInt() / 10f,
            hf = (hfPower.toFloat() * 10).toInt() / 10f,
            lfHf = (lfHf * 100).toInt() / 100f,
            totalPower = (totalPower * 10).toInt() / 10f,
            coherence = coherencePct
        )
    }

    /** Respiration rate (br/min) from RSA in the cleaned IBIs. See [BreathingRateEstimator]. */
    @Synchronized
    fun calculateBreathingRate(@Suppress("UNUSED_PARAMETER") isResting: Boolean): Float =
        BreathingRateEstimator.estimate(cleanedIbis())

    @Synchronized
    fun getIbiCount(): Int = getFilteredResult().validIbiCount

    @Synchronized
    fun getLastIbi(): Int = getFilteredResult().cleanedIbis.lastOrNull() ?: 0

    @Synchronized
    fun getIbiList(): List<Int> = getFilteredResult().cleanedIbis
}
