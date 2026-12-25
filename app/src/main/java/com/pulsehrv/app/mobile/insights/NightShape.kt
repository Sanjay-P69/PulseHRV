package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.HealthConnectRepository.Sleep
import com.pulsehrv.app.mobile.HealthConnectRepository.Stage

/** Pure sums on one night's stages and heart rate. */
object NightShape {
    /** Whether the night was shared with its stages; without them nothing is known about wake-ups. */
    fun hasStages(night: Sleep) = night.timeline.orEmpty().any { it.name != "Asleep" }

    /** The times awake that have sleep both before and after them. */
    fun wakeUps(night: Sleep): List<Stage> {
        val line = night.timeline.orEmpty()
        val first = line.indexOfFirst { it.name != "Awake" }; val last = line.indexOfLast { it.name != "Awake" }
        if (first < 0) return emptyList()
        return line.subList(first, last + 1).filter { it.name == "Awake" }
    }

    /** Your usual heart rate by minutes since falling asleep: the middle value of earlier nights (start to samples). */
    fun usualCurve(nights: List<Pair<Long, List<Pair<Long, Int>>>>, stepMin: Int = 15): List<Pair<Int, Int>> {
        val bins = sortedMapOf<Int, MutableList<Int>>()
        nights.forEach { (start, heart) ->
            heart.groupBy { ((it.first - start) / 60_000L / stepMin).toInt() }
                .forEach { (bin, s) -> bins.getOrPut(bin) { mutableListOf() }.add(s.map { it.second }.average().toInt()) }
        }
        return bins.filter { it.key >= 0 && it.value.size >= minOf(3, nights.size) }.map { (bin, v) -> bin * stepMin to v.sorted()[v.size / 2] }
    }
}
