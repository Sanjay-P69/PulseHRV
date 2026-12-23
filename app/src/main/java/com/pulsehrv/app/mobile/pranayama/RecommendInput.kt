package com.pulsehrv.app.mobile.pranayama

import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.PersonalNormal

/** Builds the recommender's input from saved readings, using the app's own "your normal" band. */
object RecommendInput {
    private const val FRESH_MS = 12L * 60 * 60 * 1000

    fun from(sessions: List<MeasurementSession>, now: Long, hour: Int, contextTag: String? = null): PranayamaRecommender.Input {
        val latest = sessions
            .filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f && it.timestamp in (now - FRESH_MS)..now }
            .maxByOrNull { it.timestamp }
        // The same range the reading itself is judged by (morning with morning, daytime with daytime)
        val normal = PersonalNormal.ranges(sessions, now)?.let { r -> latest?.let { PersonalNormal.reference(PersonalNormal.kindOf(it), r).range } ?: r.rmssd }
        return PranayamaRecommender.Input(
            hour = hour,
            rmssd = latest?.rmssdStandard,
            normalLow = normal?.low,
            normalHigh = normal?.high,
            stressPct = latest?.stressBaevsky,
            contextTag = contextTag
        )
    }
}
