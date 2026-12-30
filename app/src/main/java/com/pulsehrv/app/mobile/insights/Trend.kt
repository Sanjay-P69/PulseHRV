package com.pulsehrv.app.mobile.insights

import kotlin.math.exp

/** A calm line through scattered readings: a running average weighted by closeness. The readings stay as dots. Pure. */
object Trend {
    /** With fewer readings than this the line simply joins them. */
    const val FROM = 5

    /** [points] = (across, value), across ascending. Returns the line to draw, from the first to the last. */
    fun line(points: List<Pair<Float, Float>>, steps: Int = 80): List<Pair<Float, Float>> {
        if (points.size < FROM) return points
        val first = points.first().first
        val span = points.last().first - first
        if (span <= 0f) return points
        val width = maxOf(span / 14f, span / points.size * 1.2f)
        return (0..steps).map { i ->
            val x = first + span * i / steps
            val nearest = points.minOf { (it.first - x) * (it.first - x) }
            var sum = 0f; var weight = 0f
            points.forEach { (at, v) ->
                // Measured from the nearest reading, so a long gap never leaves every weight at zero.
                val w = exp(-((at - x) * (at - x) - nearest) / (2 * width * width))
                sum += w * v; weight += w
            }
            x to sum / weight
        }
    }
}
