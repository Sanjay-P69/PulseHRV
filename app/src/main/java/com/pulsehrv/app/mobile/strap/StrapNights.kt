package com.pulsehrv.app.mobile.strap

import android.content.Context
import com.pulsehrv.app.mobile.insights.NightInsight
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Calendar

/**
 * The strap's night recordings, kept in memory so that the night sums can use them. A night leads only when at least
 * 80% of its minutes were heard; a patchier one is left to the watch.
 */
object StrapNights {
    private val _pieces = MutableStateFlow<List<StrapSession>>(emptyList())
    val pieces: StateFlow<List<StrapSession>> = _pieces

    /** Working one night out reads every beat, so each answer is kept until the recordings change. */
    private val done = HashMap<Triple<Long, Long, Long>, NightInsight.Strap?>()

    fun load(context: Context) {
        val app = context.applicationContext
        Thread { set(StrapBeats.all(app)) }.start()
    }

    @Synchronized
    fun set(all: List<StrapSession>) {
        done.clear()
        _pieces.value = preferMemory(all).filter { it.kind == "Night" }
    }

    @Synchronized
    fun figures(day: Long, window: Pair<Long, Long>): NightInsight.Strap? {
        val key = Triple(day, window.first, window.second)
        if (key in done) return done[key]
        return figures(_pieces.value, day, window).also { done[key] = it }
    }

    private fun at(day: Long, hour: Int, shift: Int = 0) = Calendar.getInstance().apply {
        timeInMillis = day; add(Calendar.DAY_OF_YEAR, shift); set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0)
    }.timeInMillis

    /** The night that ended on [day] (a midnight), cut to [window]. Pure. */
    fun figures(all: List<StrapSession>, day: Long, window: Pair<Long, Long>): NightInsight.Strap? {
        val (from, to) = window
        val parts = preferMemory(all).filter { it.kind == "Night" && it.end > at(day, 0) && it.start < at(day, 10) && it.start >= at(day, 17, -1) }
            .map { it.between(from, to) }.filter { it.beats.isNotEmpty() }.sortedBy { it.start }
        if (parts.isEmpty()) return null
        val night = parts.first().joined(parts.drop(1))
        val (heard, minutes) = night.captured(from, to)
        if (heard * 10 < minutes * 8) return null
        val f = night.figures() ?: return null
        val hrv = night.nightHrv() ?: return null
        return NightInsight.Strap(hrv, f.average, f.lowest)
    }
}
