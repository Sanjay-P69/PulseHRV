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
    val stageTag: String = "AUTO"
) {
    fun getEffectiveStage(): String {
        if (activityContext.equals("EXERCISE", ignoreCase = true) || stageTag.equals("EXERCISE", ignoreCase = true)) {
            return "EXERCISE"
        }
        if (stageTag != "AUTO" && stageTag.isNotBlank()) {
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
