package com.pulsehrv.app

import kotlin.math.*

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
        cachedSpectral = null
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

    @Synchronized
    fun rawBeats(): List<RawIbi> = rawBuffer.toList()

    /** Replaces the buffer with [beats] (e.g. our own beats); gaps in their sequence numbers stay gaps. */
    @Synchronized
    fun loadBeats(beats: List<RawIbi>, sensorHr: Int) {
        clear()
        sensorHrAvg = sensorHr
        var expect = beats.firstOrNull()?.seq ?: 0
        for (b in beats) {
            while (expect < b.seq) { noteRejectedIbi(); expect++ }
            addIbi(b.ibiMs); expect++
        }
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
        val pct = IbiArtifactFilter.pnn50(getFilteredResult().consecutivePairs, clipMs = IbiArtifactFilter.rmssdClipMs)
        return (pct * 10).toInt() / 10f
    }

    // ==========================================
    // 4. Baevsky Stress Index
    // ==========================================

    /** Baevsky parameters and SI on the cleaned beats. See [StressIndex]. */
    @Synchronized
    fun calculateBaevsky(): BaevskyResult = StressIndex.baevsky(cleanedIbis())

    /**
     * Stress and Energy from the standard metrics only:
     * - Stress: [StressIndex.percent] of the Baevsky Stress Index, 10–95 %.
     * - Energy: [EnergyIndex] from standard RMSSD and LF+HF power (ms²), 20–85.
     */
    fun calculateScores(
        rmssdStd: Float,
        sdnnStd: Float,
        pnn50Std: Float,
        spectral: SpectralResult
    ): HrvScores {
        val baevsky = calculateBaevsky()
        return HrvScores(
            sdnnStandard = sdnnStd,
            rmssdStandard = rmssdStd,
            pnn50Standard = pnn50Std,
            stressBaevsky = StressIndex.percent(baevsky.si),
            energyWelltory = EnergyIndex.score(rmssdStd, spectral.totalPower),
            baevsky = baevsky
        )
    }
    @Synchronized
    fun calculateMeanIbi(): Int = getFilteredResult().meanIbiMs

    // Spectrum of the current filter result; computed once per new beat data, not per caller.
    private var cachedSpectral: Pair<FilteredIbiResult, SpectralResult>? = null

    /** LF / HF power (ms²), LF/HF, coherence and breathing, the NeuroKit2/Kubios way. See [HrvSpectrum]. */
    @Synchronized
    fun calculateSpectral(): SpectralResult {
        val filtered = getFilteredResult()
        cachedSpectral?.let { (f, r) -> if (f === filtered) return r }
        val r = HrvSpectrum.analyze(filtered.cleaned, rawBuffer.toList())
        cachedSpectral = filtered to r
        return r
    }

    /** Respiration rate (br/min): peak of the HF band of the cleaned beats; 0 = not available. */
    @Synchronized
    fun calculateBreathingRate(@Suppress("UNUSED_PARAMETER") isResting: Boolean): Float =
        calculateSpectral().breathingRate

    @Synchronized
    fun getIbiCount(): Int = getFilteredResult().validIbiCount

    @Synchronized
    fun getLastIbi(): Int = getFilteredResult().cleanedIbis.lastOrNull() ?: 0

    @Synchronized
    fun getIbiList(): List<Int> = getFilteredResult().cleanedIbis
}
