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

    // HRV metrics
    val sdnnStandard: Float = 0f,
    val rmssdStandard: Float = 0f,
    val pnn50Standard: Float = 0f,
    val stressBaevsky: Int = 0,
    val energyWelltory: Int = 0,

    // Retired second model: no longer computed; kept only so older saved data still loads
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
    val intervalMode: String = "",
    /** Beat intervals ("seq:ms,..."), sent once by the watch; the phone moves them to their own table. */
    val ibiRaw: String = "",
    val ibiTotalBeats: Int = 0,
    val ibiSensorHr: Int = 0,
    /** Our own beats from the raw pulse signal ("seq:ms,..."), for comparing HRV methods; "" = not recorded. */
    val ppgIbis: String = "",
    /** Samsung's beats ("seq:ms,...") and its total beat count, kept for comparison. */
    val samsungIbis: String = "",
    val samsungTotalBeats: Int = 0,
    /** Beats this reading was worked out from: "PULSE" (our beat finder) or "SAMSUNG"; "" = older reading (Samsung). */
    val beatSource: String = "",
    /** HRV maths version this reading was computed with (HrvMaths.VERSION); 0 = before versions existed. */
    val mathsVersion: Int = 0,
    /** User tags, comma-separated: "coffee,alcohol,stress,meditation,exercise,poor sleep" or custom words. Phone only. */
    val tags: String = ""
) {
    val tagList: List<String> get() = tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    /** Card/report label: "Manual", "Auto · 30 min", "Auto · 1 hr", "Auto · 2 hr", "Auto · Night"; "Auto" for old data. */
    val isExercise: Boolean get() = triggerType == "EXERCISE"

    val isMorning: Boolean get() = triggerType == "MORNING"

    /** Taken with the phone's camera and flash (fingertip on the lens), not the watch. Phone only. */
    val isCamera: Boolean get() = triggerType == CAMERA_TRIGGER

    fun getTriggerLabel(): String {
        if (isMorning) return "Morning"
        if (isCamera) return "Phone camera"
        if (sensorSource == com.pulsehrv.app.mobile.strap.StrapPairs.SOURCE) return "Polar H10"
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



    fun toJson(): String = Gson().toJson(this)

    companion object {
        const val CAMERA_TRIGGER = "CAMERA"

        fun fromJson(json: String): MeasurementSession? {
            return try {
                Gson().fromJson(json, MeasurementSession::class.java)
            } catch (e: Exception) {
                null
            }
        }
    }
}
