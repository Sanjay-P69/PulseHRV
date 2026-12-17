package com.pulsehrv.app.mobile.pranayama

/** When to offer a breathing practice after a reading. Pure, so it is unit-tested. */
object LowReadingRule {
    const val GAP_MS = 3L * 60 * 60 * 1000
    /** Only react to a reading that has just arrived, not to old ones restored from backup. */
    const val FRESH_MS = 30L * 60 * 1000

    fun shouldSuggest(input: PranayamaRecommender.Input, readingTs: Long, enabled: Boolean, lastPromptTs: Long, now: Long): Boolean =
        enabled && (input.lowHrv || input.highStress) && now - readingTs in 0..FRESH_MS && now - lastPromptTs >= GAP_MS
}
