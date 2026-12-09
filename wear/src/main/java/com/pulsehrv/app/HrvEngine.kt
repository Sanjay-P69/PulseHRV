package com.pulsehrv.app

import kotlin.math.*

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
     * Standard SDNN (Task Force 1996): SD of all cleaned NN intervals, matching Welltory/Kubios.
     * (Was a 7-beat detrended SD, which removed slow variation and roughly halved the value.)
     */
    @Synchronized
    fun calculateSdnnStandard(): Float = standardSdnn(cleanedIbis())

    companion object {
        /** Task Force SDNN: plain standard deviation of the cleaned NN intervals (no detrending). */
        fun standardSdnn(ibis: List<Int>): Float {
            val n = ibis.size
            if (n < 5) return 0f
            val mean = ibis.average()
            val ss = ibis.sumOf { (it - mean) * (it - mean) }
            return (sqrt(ss / (n - 1)).toFloat() * 10).toInt() / 10f
        }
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
     * - Energy: [EnergyIndex] from standard RMSSD and LF+HF power (ms²), 20–85.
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
        return HrvScores(
            sdnnStandard = sdnnStd,
            rmssdStandard = rmssdStd,
            pnn50Standard = pnn50Std,
            stressBaevsky = rawStress.toInt().coerceIn(10, 95),
            energyWelltory = EnergyIndex.score(rmssdStd, spectral.totalPower),
            baevsky = baevsky
        )
    }
    @Synchronized
    fun calculateMeanIbi(): Int = getFilteredResult().meanIbiMs

    /** LF / HF power (ms²), LF/HF and coherence, the NeuroKit2/Kubios way. See [HrvSpectrum]. */
    @Synchronized
    fun calculateSpectral(): SpectralResult = HrvSpectrum.analyze(getFilteredResult().cleaned, rawBuffer.toList())

    /** Respiration rate (br/min): peak of the HF band of the cleaned beats. See [HrvSpectrum]. */
    @Synchronized
    fun calculateBreathingRate(@Suppress("UNUSED_PARAMETER") isResting: Boolean): Float =
        HrvSpectrum.breathingRate(getFilteredResult().cleaned, rawBuffer.toList())

    @Synchronized
    fun getIbiCount(): Int = getFilteredResult().validIbiCount

    @Synchronized
    fun getLastIbi(): Int = getFilteredResult().cleanedIbis.lastOrNull() ?: 0

    @Synchronized
    fun getIbiList(): List<Int> = getFilteredResult().cleanedIbis
}
