package com.pulsehrv.app

/** One blood-oxygen value from the phone. Pure Kotlin, so the parsing and age rule can be tested. */
data class Spo2Reading(val percent: Float, val timestamp: Long) {

    /** Samsung Health measures mostly during sleep, so last night's value stays until the next morning. */
    fun isFresh(now: Long) = now - timestamp in -CLOCK_SLACK_MS..MAX_AGE_MS

    companion object {
        const val MAX_AGE_MS = 36 * 3600_000L
        private const val CLOCK_SLACK_MS = 10 * 60_000L

        /** Payload "percent;epochMillis", or "none" when the phone has no value. Anything odd is null. */
        fun parse(payload: String): Spo2Reading? {
            val parts = payload.split(";")
            val pct = parts.getOrNull(0)?.toFloatOrNull()?.takeIf { it in 50f..100f } ?: return null
            val ts = parts.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L } ?: return null
            return Spo2Reading(pct, ts)
        }
    }
}
