package com.pulsehrv.app

import com.google.gson.Gson

data class TelemetryPacket(
    val timestamp: Long = System.currentTimeMillis(),
    val heartRate: Int = 0,
    val rmssd: Float = 0f,
    val sdnn: Float = 0f,
    val pnn50: Float = 0f,
    val meanIbi: Int = 0,
    val lfPower: Float = 0f,
    val hfPower: Float = 0f,
    val lfHfRatio: Float = 0f,
    val totalPower: Float = 0f,
    val stressScore: Int = 0,
    val energyScore: Int = 0,
    val productivityScore: Int = 0,
    val coherenceScore: Int = 0,
    val breathingRate: Float = 0f,
    val isResting: Boolean = true,
    val motionEnergy: Float = 0f,
    val lastIbiMs: Int = 0,
    val ibiCount: Int = 0,
    val sensorSource: String = "BioActive PPG",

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

    // Session Status for Watch UI
    val isMeasuring180s: Boolean = false,
    val remainingSeconds180s: Int = 0,
    val hourlySyncEnabled: Boolean = true,

    // Body Contact & Charging Status
    val isOnBody: Boolean = true,
    val isCharging: Boolean = false,
    val hardwareState: String = "ON_BODY",

    // Mobile Connection & Battery Saver Status
    val isMobileConnected: Boolean = true,

    // Exercise mode, so phone and watch show the same state
    val isExercising: Boolean = false,
    val exerciseElapsedSec: Int = 0,
    val exerciseCoolDown: Boolean = false,
    /** True while measuring when too many beats are being rejected (loose strap / movement). */
    val signalWeak: Boolean = false,
    /** 300 during a 300-beat reading (then [ibiCount] is the clean beats so far), 0 for a timed reading. */
    val beatTarget: Int = 0
) {
    fun toJson(): String = Gson().toJson(this)

    companion object {
        fun fromJson(json: String): TelemetryPacket? {
            return try {
                Gson().fromJson(json, TelemetryPacket::class.java)
            } catch (e: Exception) {
                null
            }
        }
    }
}
