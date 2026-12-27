package com.pulsehrv.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** HRV through a practice from the strap (sent by the phone) and from the watch, as (time, ms). Pure. */
object HrvLines {
    data class State(val strap: List<Pair<Long, Int>> = emptyList(), val watch: List<Pair<Long, Int>> = emptyList(), val strapBpm: Int = 0, val strapAt: Long = 0L) {
        /** The strap's heart rate while it is still arriving. */
        fun bpm(now: Long): Int? = strapBpm.takeIf { it > 0 && now - strapAt < 10_000 }
    }

    private const val EVERY_MS = 4_000L
    private const val KEEP = 75

    private val _now = MutableStateFlow(State())
    val now: StateFlow<State> = _now

    private fun List<Pair<Long, Int>>.plus(t: Long, v: Int) =
        if (v <= 0 || (isNotEmpty() && t - last().first < EVERY_MS)) this else (this + (t to v)).takeLast(KEEP)

    /** "bpm|rmssd", rmssd 0 while there is none. */
    fun strapReceived(payload: String, t: Long = System.currentTimeMillis()) {
        val p = payload.split('|')
        val bpm = p.getOrNull(0)?.toIntOrNull() ?: return
        _now.value = _now.value.copy(strap = _now.value.strap.plus(t, p.getOrNull(1)?.toIntOrNull() ?: 0), strapBpm = bpm, strapAt = t)
    }

    fun watch(rmssd: Int?, t: Long = System.currentTimeMillis()) {
        if (rmssd != null) _now.value = _now.value.copy(watch = _now.value.watch.plus(t, rmssd))
    }

    fun clear() { _now.value = State() }
}
