package com.pulsehrv.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** HRV of the last minute, for a practice on the phone. Pure, so it is unit-tested. */
object RollingRmssd {
    private const val WINDOW_MS = 60_000
    private const val ENOUGH_MS = 45_000
    private const val ENOUGH_BEATS = 30

    /** RMSSD in ms from the newest minute of [beats]; null while there is too little, or too poor, signal. */
    fun of(beats: List<RawIbi>): Int? {
        var from = beats.size
        var sum = 0
        while (from > 0 && sum < WINDOW_MS) sum += beats[--from].ibiMs
        val window = beats.subList(from, beats.size)
        if (sum < ENOUGH_MS || window.size < ENOUGH_BEATS) return null
        val engine = HrvEngine().apply { loadBeats(window, 0) }
        if (engine.getFilteredResult().artifactRatio > IbiArtifactFilter.MAX_ARTIFACT_RATIO) return null
        return engine.calculateRmssdStandard().toInt().takeIf { it > 0 }
    }
}

/**
 * What the watch knows while it measures HRV beside a practice, and who holds the beat sensor. A reading has the
 * first right to it: [LiveHeartService] lets go before the reading attaches, and then reads the reading's beats.
 */
object LiveHrv {
    data class Values(val bpm: Int, val rmssd: Int?)

    private val _now = MutableStateFlow<Values?>(null)
    val now: StateFlow<Values?> = _now
    fun show(v: Values?) { _now.value = v }
    fun heart(bpm: Int) { _now.value?.let { _now.value = it.copy(bpm = bpm) } }

    class Source(val tracker: SamsungIbiTracker, val engine: HrvEngine)

    /** The reading service's sensor while it is on. */
    @Volatile var reading: Source? = null
        private set

    /** Set by [LiveHeartService] while it holds its own sensor. */
    @Volatile var releaseOwn: (() -> Unit)? = null

    fun readingTakes(source: Source) { releaseOwn?.invoke(); reading = source }
    fun readingLetsGo() { reading = null }
}
