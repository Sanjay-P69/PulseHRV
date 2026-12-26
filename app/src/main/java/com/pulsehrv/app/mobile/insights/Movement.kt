package com.pulsehrv.app.mobile.insights

/** Steps, floors and stretches of walking, from Health Connect. Pure. */
object Movement {
    const val SLICE_MIN = 10
    /** Walking is about 100 steps a minute (Tudor-Locke 2018, PMC6029645), so this is walking for half of the slice. */
    const val WALK_STEPS = 500L

    data class Slice(val from: Long, val to: Long, val steps: Long)
    data class Day(val steps: Long?, val floors: Int?, val walks: List<Slice> = emptyList()) {
        /** "6,420 steps, 8 floors"; null when neither was shared. */
        val text: String? get() = listOfNotNull(steps?.takeIf { it > 0 }?.let { "%,d steps".format(it) }, floors?.takeIf { it > 0 }?.let { if (it == 1) "1 floor" else "$it floors" })
            .takeIf { it.isNotEmpty() }?.joinToString(", ")
    }

    /** Neighbouring slices with enough steps, joined. */
    fun walks(slices: List<Slice>): List<Slice> {
        val out = mutableListOf<Slice>()
        slices.filter { it.steps >= WALK_STEPS }.sortedBy { it.from }.forEach { s ->
            val last = out.lastOrNull()
            if (last != null && s.from <= last.to) out[out.lastIndex] = Slice(last.from, s.to, last.steps + s.steps) else out += s
        }
        return out
    }
}
