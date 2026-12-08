package com.pulsehrv.app.mobile

import com.google.gson.Gson
import java.util.UUID

data class MeasurementSession(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val triggerType: String = "MANUAL_180S", // "MANUAL_180S" or "HOURLY_SCHEDULED"
    val durationSeconds: Int = 180,
    val sampleCount: Int = 0,
    val heartRateAvg: Int = 0,
    val heartRateMin: Int = 0,
    val heartRateMax: Int = 0,
    val meanIbiMs: Int = 0,
    val breathingRateAvg: Float = 0f,

    // IBI quality gate (validIbiCount < 100 or artifactRatio > 0.25 => isLowQuality)
    val rawIbiCount: Int = 0,
    val validIbiCount: Int = 0,
    val artifactRatio: Float = 0f,
    val isLowQuality: Boolean = false,

    // Model 1 (Welltory / Baevsky Standards)
    val sdnnStandard: Float = 0f,
    val rmssdStandard: Float = 0f,
    val pnn50Standard: Float = 0f,
    val stressBaevsky: Int = 0,
    val energyWelltory: Int = 0,

    // Model 2 (RSA / Autonomic Standards)
    val sdnnRsa: Float = 0f,
    val rmssdPeak: Float = 0f,
    val pnn50Rsa: Float = 0f,
    val stressVagal: Int = 0,
    val energyAutonomic: Int = 0,

    // Auxiliary / Spectral
    val baevskySi: Float = 0f,
    val modaMs: Int = 0,
    val amo50Pct: Float = 0f,
    val mxdmnSec: Float = 0f,
    val lfHfRatio: Float = 0f,
    val coherenceScore: Int = 0,
    val sensorSource: String = "Galaxy Watch 7 BioActive",
    val activityContext: String = "REST",
    val stageTag: String = "AUTO",
    /** Auto-reading schedule that produced this session: "30M", "1H", "2H", "NIGHT"; "" for manual or old data. */
    val intervalMode: String = ""
) {
    /** Card/report label: "Manual", "Auto · 30 min", "Auto · 1 hr", "Auto · 2 hr", "Auto · Night"; "Auto" for old data. */
    val isExercise: Boolean get() = triggerType == "EXERCISE"

    fun getTriggerLabel(): String {
        if (triggerType == "EXERCISE") return if (stageTag == "EXERCISE_COOLDOWN") "Cool-down" else "Exercise"
        if (!triggerType.contains("HOURLY")) return "Manual"
        return when (intervalMode) {
            "30M" -> "Auto · 30 min"
            "1H" -> "Auto · 1 hr"
            "2H" -> "Auto · 2 hr"
            "NIGHT" -> "Auto · Night"
            else -> "Auto"
        }
    }

    fun getEffectiveStage(): String {
        if (activityContext.equals("EXERCISE", ignoreCase = true) || stageTag.equals("EXERCISE", ignoreCase = true)) {
            return "EXERCISE"
        }
        // "AUTO" (hourly) and "MANUAL" (user-started) only say how the reading was triggered;
        // any other value is an explicit stage override.
        if (stageTag !in setOf("AUTO", "MANUAL") && stageTag.isNotBlank()) {
            return stageTag
        }
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = timestamp }
        val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 0..5 -> "LATE_NIGHT"
            in 6..11 -> "MORNING"
            in 12..16 -> "AFTERNOON"
            in 17..20 -> "EVENING"
            else -> "NIGHT"
        }
    }

    fun getActivityDisplay(): String {
        return when (activityContext) {
            "MORNING_REST" -> "🌅 Morning Rest"
            "WORK_FOCUS" -> "💼 Work & Focus"
            "EXERCISE" -> "🏃 Exercise"
            "AFTERNOON_BREAK" -> "☕ Midday Break"
            "EVENING_UNWIND" -> "🌆 Evening Unwind"
            "NIGHT_REST" -> "🌙 Night Rest"
            else -> when (getEffectiveStage()) {
                "MORNING" -> "🌅 Morning"
                "AFTERNOON" -> "☀️ Afternoon"
                "EXERCISE" -> "🏃 Exercise"
                "EVENING" -> "🌆 Evening"
                "NIGHT" -> "🌙 Night"
                "LATE_NIGHT" -> "🌌 Late Night"
                else -> "⏱ Reading"
            }
        }
    }

    fun toJson(): String = Gson().toJson(this)

    companion object {
        fun fromJson(json: String): MeasurementSession? {
            return try {
                Gson().fromJson(json, MeasurementSession::class.java)
            } catch (e: Exception) {
                null
            }
        }
    }
}
