package com.pulsehrv.app.mobile.strap

import com.pulsehrv.app.mobile.LiveHeart

/** Running averages of what the strap and the watch each said during a practice. */
class Compare {
    private class Mean { var sum = 0L; var n = 0; var seen = 0L
        fun add(b: LiveHeart.Beat?) { if (b != null && b.at != seen) { seen = b.at; sum += b.bpm; n++ } }
        val value get() = if (n == 0) 0 else Math.round(sum.toDouble() / n).toInt() }
    private val strapHeart = Mean(); private val strapHrv = Mean(); private val watchHeart = Mean(); private val watchHrv = Mean()

    fun strap(now: StrapNow) { strapHeart.add(now.beat); strapHrv.add(now.hrv) }
    fun watch(heart: LiveHeart.Beat?, hrv: LiveHeart.Beat?) { watchHeart.add(heart); watchHrv.add(hrv) }
    /** Heart and HRV (0 = none), or null when nothing came. */
    fun strapAverages() = if (strapHeart.n == 0) null else listOf(strapHeart.value, strapHrv.value)
    fun watchAverages() = if (watchHeart.n == 0) null else listOf(watchHeart.value, watchHrv.value)
}
