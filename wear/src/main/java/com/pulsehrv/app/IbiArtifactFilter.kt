package com.pulsehrv.app

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class FilteredIbiResult(
    val cleanedIbis: List<Int>,
    val consecutivePairs: List<Pair<Int, Int>>,
    val rawCount: Int,
    val validIbiCount: Int,
    val artifactRatio: Float,
    val meanIbiMs: Int,
    val consistentHrAvg: Int,
    val isLowQuality: Boolean
)

/**
 * Two-stage IBI artifact filter:
 * 1. HR-anchored gate (±30% of 60000 / sensorHrAvg, clamped to 350..1500 ms)
 * 2. 7-beat rolling median filter (±20% threshold)
 * Tracks original indices so RMSSD is computed strictly from originally consecutive valid pairs.
 */
object IbiArtifactFilter {

    fun filter(rawIbis: List<Int>, sensorHrAvg: Int): FilteredIbiResult {
        if (rawIbis.isEmpty()) {
            return FilteredIbiResult(
                cleanedIbis = emptyList(),
                consecutivePairs = emptyList(),
                rawCount = 0,
                validIbiCount = 0,
                artifactRatio = 1f,
                meanIbiMs = 0,
                consistentHrAvg = sensorHrAvg,
                isLowQuality = true
            )
        }

        // Stage 1: HR-anchored gate
        val (minGate, maxGate) = if (sensorHrAvg > 0) {
            val anchor = 60000.0 / sensorHrAvg
            val low = (anchor * 0.70).roundToInt().coerceIn(350, 1500)
            val high = (anchor * 1.30).roundToInt().coerceIn(350, 1500)
            low to high
        } else {
            350 to 1500
        }

        val stage1 = rawIbis.mapIndexedNotNull { idx, ibi ->
            if (ibi in minGate..maxGate) idx to ibi else null
        }

        // Stage 2: 7-beat rolling median filter (±20% threshold)
        val stage2 = mutableListOf<Pair<Int, Int>>()
        for (i in stage1.indices) {
            val start = (i - 3).coerceAtLeast(0)
            val end = (i + 3).coerceAtMost(stage1.lastIndex)
            val window = stage1.subList(start, end + 1).map { it.second }.sorted()
            val median = window[window.size / 2].toDouble()
            val current = stage1[i].second
            if (median > 0.0 && abs(current - median) / median <= 0.20) {
                stage2.add(stage1[i])
            }
        }

        val cleanedIbis = stage2.map { it.second }
        val consecutivePairs = mutableListOf<Pair<Int, Int>>()
        for (i in 1 until stage2.size) {
            if (stage2[i].first == stage2[i - 1].first + 1) {
                consecutivePairs.add(stage2[i - 1].second to stage2[i].second)
            }
        }

        val rawCount = rawIbis.size
        val validCount = cleanedIbis.size
        val artifactRatio = if (rawCount > 0) (rawCount - validCount).toFloat() / rawCount else 1f
        val meanIbi = if (cleanedIbis.isNotEmpty()) cleanedIbis.average().roundToInt() else 0
        val consistentHr = if (meanIbi > 0) (60000f / meanIbi).roundToInt() else sensorHrAvg
        val isLowQuality = validCount < 100 || artifactRatio > 0.25f

        return FilteredIbiResult(
            cleanedIbis = cleanedIbis,
            consecutivePairs = consecutivePairs,
            rawCount = rawCount,
            validIbiCount = validCount,
            artifactRatio = artifactRatio,
            meanIbiMs = meanIbi,
            consistentHrAvg = consistentHr,
            isLowQuality = isLowQuality
        )
    }

    fun calculateRmssdFromPairs(pairs: List<Pair<Int, Int>>): Float {
        if (pairs.isEmpty()) return 0f
        var sumSqDiff = 0.0
        for ((a, b) in pairs) {
            val diff = (b - a).toDouble()
            sumSqDiff += diff * diff
        }
        return sqrt(sumSqDiff / pairs.size).toFloat()
    }
}
