package com.pulsehrv.app.mobile.strap

import com.pulsehrv.app.RawIbi

/** Beat intervals as they arrive, with a number skipped wherever beats were lost. Not thread safe. */
class BeatCollector {
    private val kept = ArrayList<Pair<Long, RawIbi>>()
    private var seq = 0
    private var gap = false
    private var last = 0L

    fun add(p: HeartRatePacket, now: Long, keep: Boolean = true) {
        if (!p.contact || (last != 0L && now - last > GAP_MS)) gap = true
        last = now
        if (!keep || !p.contact) return
        p.rrMs.forEach { ms ->
            if (gap && kept.isNotEmpty()) seq++
            gap = false
            kept.add(now to RawIbi(seq++, ms))
        }
    }

    fun clear() { kept.clear(); seq = 0; gap = false; last = 0L }
    val size get() = kept.size
    fun all(): List<RawIbi> = kept.map { it.second }
    /** Seconds after [start] that each beat of [all] arrived. */
    fun seconds(start: Long): List<Int> = kept.map { ((it.first - start) / 1000).toInt().coerceAtLeast(0) }
    /** The beats of the last [ms], numbered from 0. */
    fun recent(now: Long, ms: Long): List<RawIbi> {
        val part = kept.takeLastWhile { now - it.first <= ms }.map { it.second }
        val first = part.firstOrNull()?.seq ?: return emptyList()
        return part.map { it.copy(seq = it.seq - first) }
    }

    private companion object { const val GAP_MS = 3_000L }
}
