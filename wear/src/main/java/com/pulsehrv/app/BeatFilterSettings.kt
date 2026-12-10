package com.pulsehrv.app

import android.content.Context

/**
 * User-chosen beat filter, set on the phone (Settings > Measurement > Beat filter) and sent as
 * "/set_beat_filter" with payload "<tolerancePercent>|<capMs>" (cap 0 = off), e.g. "25|0".
 */
object BeatFilterSettings {
    private const val PREF_TOLERANCE = "beat_filter_tolerance_pct"
    private const val PREF_CAP = "beat_filter_cap_ms"

    /** Loads the saved values into [IbiArtifactFilter]. */
    fun load(context: Context) {
        val p = context.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE)
        apply(p.getInt(PREF_TOLERANCE, 25), p.getInt(PREF_CAP, 0))
    }

    /** Saves and applies a "/set_beat_filter" payload. */
    fun save(context: Context, payload: String) {
        val parts = payload.split("|")
        val tol = parts.getOrNull(0)?.toIntOrNull()?.takeIf { it in listOf(20, 25, 30) } ?: 25
        val cap = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in listOf(0, 150, 250) } ?: 0
        context.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE).edit()
            .putInt(PREF_TOLERANCE, tol).putInt(PREF_CAP, cap).apply()
        apply(tol, cap)
    }

    private const val PREF_SOURCE = "beat_source"

    /** True (default) = work readings out from our own beat finder; false = Samsung's beats. */
    fun usePulseSignal(context: Context): Boolean =
        context.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE).getString(PREF_SOURCE, "PULSE") != "SAMSUNG"

    /** Saves a "/set_beat_source" payload: "PULSE" or "SAMSUNG". */
    fun saveSource(context: Context, payload: String) {
        context.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE).edit()
            .putString(PREF_SOURCE, if (payload == "SAMSUNG") "SAMSUNG" else "PULSE").apply()
    }

    private fun apply(tolPct: Int, capMs: Int) {
        IbiArtifactFilter.medianTolerance = tolPct / 100.0
        IbiArtifactFilter.rmssdClipMs = if (capMs > 0) capMs.toDouble() else Double.MAX_VALUE
    }
}
