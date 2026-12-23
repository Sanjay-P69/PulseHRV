package com.pulsehrv.app.mobile.insights

/**
 * Which points of a graph get their number written on them (owner, 22 Dec, point 4):
 * every point when the graph has up to [ALL_UP_TO] of them; on a dense line only the highest and the
 * lowest (the touched point is shown by each graph's own readout). Pure, unit-tested.
 */
object GraphNumbers {
    const val ALL_UP_TO = 14

    /** Indexes to label; null values (no reading) are skipped and never labelled. */
    fun which(values: List<Float?>, allUpTo: Int = ALL_UP_TO): Set<Int> {
        val have = values.indices.filter { values[it] != null }
        if (have.size <= allUpTo) return have.toSet()
        val high = have.maxBy { values[it]!! }
        val low = have.minBy { values[it]!! }
        return setOf(high, low)
    }
}
