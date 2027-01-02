package com.pulsehrv.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.*
import android.util.Log
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt
import kotlinx.coroutines.*

class PulseSensorService : Service(), SensorEventListener {

    private val tag = "PulseSensorService"
    private val channelId = "pulse_sensor_channel"
    private val notificationId = 1001

    private lateinit var sensorManager: SensorManager
    private lateinit var powerManager: PowerManager
    private lateinit var prefs: SharedPreferences
    private var wakeLock: PowerManager.WakeLock? = null
    private var vibrator: Vibrator? = null

    private val hrvEngine = HrvEngine()
    private val ibiTracker by lazy { SamsungIbiTracker(this, hrvEngine) }
    private val serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var countdownJob: Job? = null
    private var hourlyPrecheckJob: Job? = null

    private var currentHeartRate = 0
    private var motionEnergy = 0f
    private var isResting = true
    private var isOnBody = true
    private var isCharging = false
    private var hardwareOffBodyExplicit = false
    private var offBodySinceMs = 0L
    private var lastValidPulseTimeMs = 0L
    private var serviceStartTimeMs = System.currentTimeMillis()
    private var lastBroadcastHardwareState = ""

    // Session stats tracking for 180s window
    private val sessionHeartRates = mutableListOf<Int>()
    private var currentTriggerType = "MANUAL_180S"
    private var measurementLengthSec = 180
    /** Beat target asked for by the start intent; applied when the reading actually starts. */
    private var pendingBeatTarget = 0
    private var measureStartMs = 0L
    @Volatile private var isExercising = false
    @Volatile private var exerciseStopRequested = false
    private var exerciseJob: Job? = null

    // TCP Server for direct Wi-Fi telemetry streaming
    private var serverSocket: ServerSocket? = null
    private val connectedClients = mutableListOf<Socket>()

    companion object {
        /** Exercise state for the watch UI and the phone (sent in every telemetry packet). */
        @Volatile var exerciseActive = false
        @Volatile var exerciseCoolDown = false
        /** Live hint for the watch screen: too many rejected beats in the current reading. */
        @Volatile var signalWeak = false
        /** Length of the running reading: 180 s, or longer for a 300-beat reading. */
        @Volatile var measurementTotalSec = 180
        /** Kind of the running reading for the watch screen: MANUAL_180S, HOURLY_SCHEDULED or MORNING. */
        @Volatile var activeTrigger = "MANUAL_180S"
        /** Beat target of the running reading (0 = timed reading) and clean beats counted so far. */
        @Volatile var beatTarget = 0
        @Volatile var beatsCounted = 0
        /** Last blocked or aborted reading: "CHARGING" / "OFF_BODY", and when. The watch screen shows it for 3 s. */
        @Volatile var startRejectedReason = ""
        @Volatile var startRejectedAtMs = 0L
        @Volatile var exerciseStartMs = 0L
        const val ACTION_INIT = "com.pulsehrv.app.INIT"
        const val ACTION_START_MANUAL_180S = "com.pulsehrv.app.START_MANUAL_180S"
        /** Manual reading that stops at [BEAT_TARGET] clean beats instead of after 3 minutes. */
        const val ACTION_START_MANUAL_BEATS = "com.pulsehrv.app.START_MANUAL_BEATS"
        const val BEAT_TARGET = 300
        /** Safety cap for a beat reading: 300 beats at 45 bpm is under 7 minutes. */
        const val BEAT_READING_MAX_SEC = 420
        const val ACTION_CANCEL_180S = "com.pulsehrv.app.CANCEL_180S"
        const val ACTION_START_HOURLY_180S = "com.pulsehrv.app.START_HOURLY_180S"
        const val ACTION_START_HOURLY_PRECHECK = "com.pulsehrv.app.START_HOURLY_PRECHECK"
        const val ACTION_TOGGLE_HOURLY_SYNC = "com.pulsehrv.app.TOGGLE_HOURLY_SYNC"
        const val ACTION_TOGGLE_MOBILE_CONNECTION = "com.pulsehrv.app.TOGGLE_MOBILE_CONNECTION"
        const val ACTION_CONNECT = "com.pulsehrv.app.CONNECT"
        /** Fewer beats than this in 3 minutes is no reading. */
        private const val MIN_BEATS = 100
        const val ACTION_BRING_TO_FRONT = "com.pulsehrv.app.BRING_TO_FRONT"
        const val ACTION_START_EXERCISE = "com.pulsehrv.app.START_EXERCISE"
        const val ACTION_STOP_EXERCISE = "com.pulsehrv.app.STOP_EXERCISE"
        /** Exercise mode saves one segment every 30 s, then a 60 s cool-down segment for heart-rate recovery. */
        const val EXERCISE_SEGMENT_SECONDS = 30
        const val EXERCISE_COOLDOWN_SECONDS = 60

        var isRunning = false
        var isMeasuring180s = false
        var remainingSeconds = 0
        var lastPacket: TelemetryPacket = TelemetryPacket()
        var lastSession: MeasurementSession? = null
        var hourlySyncEnabled = true
        var isMobileConnected = true
    }

    private var continuousStreamingJob: Job? = null

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            updateChargingStateFromIntent(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        serviceStartTimeMs = System.currentTimeMillis()
        Log.i(tag, "PulseSensorService onCreate - Continuous monitoring enabled")
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

        prefs = getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE)
        hourlySyncEnabled = prefs.getBoolean("hourly_sync_enabled", true)
        // The watch no longer has a pause button, so a pause saved by an older version must not stick.
        isMobileConnected = true
        BeatFilterSettings.load(this)

        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "PulseHRV:SensorWakeLock"
        ).apply {
            setReferenceCounted(false)
        }

        createNotificationChannel()
        goForeground()

        isRunning = true

        // Ensure hourly alarm is scheduled if enabled
        if (hourlySyncEnabled || MorningReading.isOn(this)) {
            HourlyMeasurementReceiver.scheduleNextHourlyAlarm(this)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android requires startForeground() after every startForegroundService(), not only the first: a start that
        // arrived while the service was closing used to stop the whole app (21 Dec, 1:31 pm).
        goForeground()
        val action = intent?.action ?: ACTION_INIT
        Log.i(tag, "onStartCommand with action: $action")

        when (action) {
            ACTION_INIT, ACTION_CONNECT -> {
                isMobileConnected = true
                prefs.edit().putBoolean("mobile_connected_enabled", true).apply()
                broadcastHardwareState(force = true)
                if (!isMeasuring180s && !isExercising) stopServiceCleanly()
            }
            ACTION_START_MANUAL_BEATS -> {
                if (!isMeasuring180s && !isExercising) pendingBeatTarget = BEAT_TARGET
                runPointInTimeCheckAndMeasure(bringToFront = true, trigger = "MANUAL_180S")
            }
            ACTION_START_MANUAL_180S -> {
                if (!isMeasuring180s && !isExercising) pendingBeatTarget = 0
                // Same checks as auto readings: charger (plugged counts) and a fresh off-body check
                // before anything starts; a blocked start is reported to the watch screen and phone.
                runPointInTimeCheckAndMeasure(bringToFront = true, trigger = "MANUAL_180S")
            }
            ACTION_START_HOURLY_180S, ACTION_START_HOURLY_PRECHECK -> {
                // The first auto reading inside the morning window becomes the morning reading.
                runPointInTimeCheckAndMeasure(bringToFront = false,
                    trigger = if (MorningReading.isDue(this)) MorningReading.TRIGGER else "HOURLY_SCHEDULED")
            }
            ACTION_START_EXERCISE -> {
                updateChargingStateFromIntent(registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
                // A precheck in its 2 s off-body wait also owns the sensors and wake lock.
                if (isCharging || isMeasuring180s || isExercising || hourlyPrecheckJob?.isActive == true) {
                    // The button stays open on the watch, so say why nothing started.
                    if (isCharging) { startRejectedReason = "CHARGING"; startRejectedAtMs = System.currentTimeMillis() }
                    Log.w(tag, "Exercise mode not started: charging=$isCharging measuring=$isMeasuring180s exercising=$isExercising")
                    broadcastHardwareState(force = true)
                } else {
                    startExerciseMode()
                }
            }
            ACTION_STOP_EXERCISE -> {
                if (isExercising) stopExerciseMode()
                else if (!isMeasuring180s && hourlyPrecheckJob?.isActive != true) stopServiceCleanly()
            }
            ACTION_BRING_TO_FRONT -> {
                bringAppToFront()
                if (!isMeasuring180s && !isExercising) stopServiceCleanly()
            }
            ACTION_TOGGLE_MOBILE_CONNECTION -> {
                isMobileConnected = !isMobileConnected
                prefs.edit().putBoolean("mobile_connected_enabled", isMobileConnected).apply()
                if (!isMobileConnected) {
                    val disconnectPacket = lastPacket.copy(isMobileConnected = false)
                    val json = disconnectPacket.toJson()
                    sendWearableMessage("/pulse_telemetry", json)
                    sendWearableMessage("/pulse_disconnect", "DISCONNECT")
                    Log.i(tag, "Disconnected from mobile (battery saver active)")
                } else {
                    broadcastHardwareState(force = true)
                    Log.i(tag, "Reconnected to mobile")
                }
                if (!isMeasuring180s && !isExercising) stopServiceCleanly()
            }
            ACTION_CANCEL_180S -> {
                cancelMeasurement180s()
            }
            ACTION_TOGGLE_HOURLY_SYNC -> {
                hourlySyncEnabled = !hourlySyncEnabled
                prefs.edit().putBoolean("hourly_sync_enabled", hourlySyncEnabled).apply()
                if (hourlySyncEnabled) {
                    HourlyMeasurementReceiver.scheduleNextHourlyAlarm(this)
                } else {
                    HourlyMeasurementReceiver.cancelHourlyAlarm(this)
                }
                if (!isMeasuring180s && !isExercising) stopServiceCleanly()
            }
        }

        return START_NOT_STICKY
    }

    private fun goForeground() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(notificationId, createNotification("PulseHRV Continuous Monitoring Active"), android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH)
            } else {
                startForeground(notificationId, createNotification("PulseHRV Continuous Monitoring Active"))
            }
        } catch (e: Exception) {
            Log.w(tag, "Could not go to the foreground: ${e.message}")
        }
    }

    private fun stopServiceCleanly() {
        unregisterSensors()
        if (wakeLock?.isHeld == true) {
            wakeLock?.release()
        }
        isRunning = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun runPointInTimeCheckAndMeasure(bringToFront: Boolean, trigger: String) {
        if (isMeasuring180s || isExercising) {
            Log.i(tag, "Point-in-time check skipped: 180s measurement already active")
            if (!bringToFront) SkipLog.record(this, "BUSY")
            return
        }
        Log.i(tag, "Point-in-time check starting: trigger=$trigger")
        // Set only once the start is accepted, so a running reading keeps its own trigger.
        currentTriggerType = trigger
        hourlyPrecheckJob?.cancel()
        hourlyPrecheckJob = serviceScope.launch(Dispatchers.Default) {
            wakeLock?.acquire(5_000L)
            try {
                // 1. Instant Sticky Battery Check (< 1 ms, zero listener registration)
                // Plugged in counts as charging even when the battery reports NOT_CHARGING (battery protection on the dock).
                updateChargingStateFromIntent(registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
                if (isCharging || isPluggedNow()) {
                    isCharging = true
                    Log.i(tag, "Point-in-time check aborted: Watch is CHARGING")
                    rejectStart("CHARGING")
                    broadcastHardwareState(force = true)
                    stopServiceCleanly()
                    return@launch
                }

                // 2. 2-Second One-Shot Off-Body Check, then immediately unregister
                registerOffBodySensorOnly()
                delay(2000L)
                unregisterSensors()
                Log.i(tag, "Point-in-time check: isOnBody=$isOnBody charging=$isCharging")

                if (!isOnBody) {
                    Log.i(tag, "Point-in-time check aborted: Watch is OFF_BODY")
                    rejectStart("OFF_BODY")
                    broadcastHardwareState(force = true)
                    stopServiceCleanly()
                    return@launch
                }
                hardwareOffBodyExplicit = true

                if (bringToFront) bringAppToFront()
                startMeasurement180s()
            } finally {
                if (!isMeasuring180s && wakeLock?.isHeld == true) {
                    wakeLock?.release()
                }
            }
        }
    }


    /** Plugged in to any charger right now (battery protection can report NOT_CHARGING while docked). */
    private fun isPluggedNow(): Boolean =
        (registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0

    /**
     * A reading could not start (or stopped): tell the watch screen (shown ~3 s, then home) and the
     * phone, which shows the same text and closes its measuring screen. [reason]: CHARGING or OFF_BODY.
     */
    private fun rejectStart(reason: String) {
        startRejectedReason = reason
        startRejectedAtMs = System.currentTimeMillis()
        if (currentTriggerType != "MANUAL_180S") SkipLog.record(this, reason)
        if (currentTriggerType == "MANUAL_180S") bringAppToFront()
        if (isMobileConnected) sendWearableMessage("/pulse_start_rejected", reason)
    }

    @Synchronized
    private fun updateChargingStateFromIntent(intent: Intent?) {
        intent ?: return
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val chargingNow = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            plugged != 0 ||
            bm?.isCharging == true

        if (chargingNow != isCharging) {
            isCharging = chargingNow
            Log.i(tag, "Charging state changed: isCharging=$isCharging (status=$status, plugged=$plugged)")
            if (isCharging) {
                // Charging Override Rule: immediately abort PPG streaming/sessions and clear buffers
                if (isMeasuring180s) rejectStart("CHARGING")
                countdownJob?.cancel()
                isMeasuring180s = false
                remainingSeconds = 0
                if (wakeLock?.isHeld == true) {
                    wakeLock?.release()
                }
                unregisterPpgSensors()
                discardBuffersForOffBodyOrCharging()
                updateNotification("Watch is Charging • PPG Paused")
            } else {
                registerSensors()
                updateNotification("PulseHRV Continuous Monitoring Active")
            }
            broadcastHardwareState(force = true)
        }
    }

    /** Feed the session-average sensor HR to the engine; it anchors the IBI artifact gate. */
    private fun syncSensorHrAvg() {
        val avg = if (sessionHeartRates.isNotEmpty()) sessionHeartRates.average().toInt() else currentHeartRate
        hrvEngine.setSensorHrAvg(avg)
    }

    private fun discardBuffersForOffBodyOrCharging() {
        currentHeartRate = 0
        hrvEngine.clear()
        sessionHeartRates.clear()
    }

    private fun computeHardwareState(): String {
        return when {
            isCharging -> "CHARGING"
            !computeCurrentOnBody() -> "OFF_BODY"
            else -> "ON_BODY"
        }
    }

    private fun broadcastHardwareState(force: Boolean = false) {
        val state = computeHardwareState()
        val effectiveOnBody = (state == "ON_BODY")
        val nowTs = System.currentTimeMillis()
        if (force || state != lastBroadcastHardwareState) {
            lastBroadcastHardwareState = state
            if (isMobileConnected) {
                sendWearableMessage("/pulse_hardware_state", "$state|$nowTs")
                try {
                    val putDataReq = PutDataMapRequest.create("/pulse_hardware_state").apply {
                        dataMap.putString("state", state)
                        dataMap.putBoolean("isCharging", isCharging)
                        dataMap.putBoolean("isOnBody", effectiveOnBody)
                        dataMap.putLong("timestamp", nowTs)
                    }.asPutDataRequest().setUrgent()
                    Wearable.getDataClient(this).putDataItem(putDataReq)
                } catch (e: Exception) {
                    Log.e(tag, "DataClient hardware state error: ${e.message}")
                }
            }
        }
        dispatchCurrentTelemetry()
    }

    private fun bringAppToFront() {
        try {
            @Suppress("DEPRECATION")
            val screenWake = powerManager.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "PulseHRV:ScreenWakeLock"
            )
            screenWake.acquire(3000L)

            val activityIntent = Intent(this, WearMainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivity(activityIntent)
            Log.i(tag, "Brought WearMainActivity to the front")
        } catch (e: Exception) {
            Log.e(tag, "Error bringing WearMainActivity to front: ${e.message}")
        }
    }

    private fun computeCurrentOnBody(): Boolean {
        if (isCharging) return false
        if (!isOnBody) return false
        val now = System.currentTimeMillis()
        if (hardwareOffBodyExplicit) return true
        val recentPulse = lastValidPulseTimeMs > 0L && (now - lastValidPulseTimeMs < 25_000L)
        val initialGrace = (now - serviceStartTimeMs) < 8_000L
        return recentPulse || initialGrace
    }


    private fun dispatchCurrentTelemetry() {
        val hardwareState = computeHardwareState()
        val effectiveOnBody = (hardwareState == "ON_BODY")
        if (!effectiveOnBody) {
            currentHeartRate = 0
        }
        syncSensorHrAvg()
        val rmssdStd = hrvEngine.calculateRmssdStandard()
        val sdnnStd = hrvEngine.calculateSdnnStandard()
        val pnn50Std = hrvEngine.calculatePnn50Standard()
        val meanIbi = hrvEngine.calculateMeanIbi()
        val spectral = hrvEngine.calculateSpectral()
        val scores = hrvEngine.calculateScores(rmssdStd, sdnnStd, pnn50Std, spectral)
        val breathingRate = hrvEngine.calculateBreathingRate(isResting)

        if (effectiveOnBody && currentHeartRate > 0) {
            sessionHeartRates.add(currentHeartRate)
            if (sessionHeartRates.size > 300) {
                sessionHeartRates.removeAt(0)
            }
        }

        val packet = TelemetryPacket(
            timestamp = System.currentTimeMillis(),
            heartRate = currentHeartRate,
            rmssd = rmssdStd,
            sdnn = sdnnStd,
            pnn50 = pnn50Std,
            meanIbi = meanIbi,
            lfPower = spectral.lf,
            hfPower = spectral.hf,
            lfHfRatio = spectral.lfHf,
            totalPower = spectral.totalPower,
            stressScore = scores.stressBaevsky,
            energyScore = scores.energyWelltory,
            productivityScore = (100 - scores.stressBaevsky).coerceIn(20, 99),
            coherenceScore = spectral.coherence,
            breathingRate = breathingRate,
            isResting = isResting,
            motionEnergy = (motionEnergy * 100).toInt() / 100f,
            lastIbiMs = hrvEngine.getLastIbi(),
            ibiCount = hrvEngine.getIbiCount(),
            sensorSource = "Galaxy Watch",

            sdnnStandard = sdnnStd,
            rmssdStandard = rmssdStd,
            pnn50Standard = pnn50Std,
            stressBaevsky = scores.stressBaevsky,
            energyWelltory = scores.energyWelltory,


            isMeasuring180s = isMeasuring180s,
            remainingSeconds180s = remainingSeconds,
            hourlySyncEnabled = hourlySyncEnabled,
            isOnBody = effectiveOnBody,
            isCharging = isCharging,
            hardwareState = hardwareState,
            isMobileConnected = isMobileConnected,
            isExercising = exerciseActive,
            exerciseElapsedSec = if (exerciseActive) ((System.currentTimeMillis() - exerciseStartMs) / 1000).toInt() else 0,
            exerciseCoolDown = exerciseCoolDown,
            signalWeak = isMeasuring180s && signalWeak
        )

        lastPacket = packet
        if (isMobileConnected) {
            val json = packet.toJson()
            sendWearableMessage("/pulse_telemetry", json)
            broadcastToTcpClients(json)
        }
    }

    private fun startMeasurement180s() {
        if (isExercising) {
            Log.w(tag, "180s measurement blocked: exercise mode active")
            return
        }
        if (isCharging || !computeCurrentOnBody()) {
            Log.w(tag, "180s measurement blocked: hardwareState=${computeHardwareState()}")
            rejectStart(if (isCharging) "CHARGING" else "OFF_BODY")
            broadcastHardwareState(force = true)
            return
        }
        countdownJob?.cancel()
        val target = if (currentTriggerType == "MANUAL_180S") pendingBeatTarget else 0
        pendingBeatTarget = 0
        wakeLock?.acquire(if (target > 0) 8 * 60 * 1000L else 4 * 60 * 1000L) // safety timeout
        registerSensors()

        hrvEngine.clear()
        ibiTracker.acceptFrom(System.currentTimeMillis())
        sessionHeartRates.clear()
        // The screen must not show the last reading's figures or its weak-signal note while this one starts.
        signalWeak = false
        lastPacket = lastPacket.copy(signalWeak = false, rmssd = 0f)
        isMeasuring180s = true
        measurementLengthSec = when {
            target > 0 -> BEAT_READING_MAX_SEC
            currentTriggerType == MorningReading.TRIGGER -> MorningReading.DURATION_SEC
            else -> 180
        }
        beatTarget = target
        beatsCounted = 0
        measureStartMs = System.currentTimeMillis()
        remainingSeconds = measurementLengthSec
        measurementTotalSec = measurementLengthSec
        activeTrigger = currentTriggerType

        updateNotification(formatCountdownNotification(remainingSeconds, currentHeartRate), activeSession = true)

        countdownJob = serviceScope.launch(Dispatchers.Default) {
            while (isActive && remainingSeconds > 0) {
                delay(1000L)
                if (isCharging || !computeCurrentOnBody()) {
                    Log.w(tag, "180s measurement aborted mid-session: state=${computeHardwareState()}")
                    rejectStart(if (isCharging) "CHARGING" else "OFF_BODY")
                    cancelMeasurement180s()
                    broadcastHardwareState(force = true)
                    return@launch
                }
                remainingSeconds--

                // Calculate metrics with dual models (on artifact-filtered IBIs)
                syncSensorHrAvg()
                val rmssdStd = hrvEngine.calculateRmssdStandard()
                val sdnnStd = hrvEngine.calculateSdnnStandard()
                val pnn50Std = hrvEngine.calculatePnn50Standard()
                val meanIbi = hrvEngine.calculateMeanIbi()
                val spectral = hrvEngine.calculateSpectral()
                val scores = hrvEngine.calculateScores(rmssdStd, sdnnStd, pnn50Std, spectral)
                val breathingRate = hrvEngine.calculateBreathingRate(isResting)

                if (currentHeartRate > 0) {
                    sessionHeartRates.add(currentHeartRate)
                }

                // Signal hint: after 20 s, more than 20 % rejected beats means a loose strap or movement.
                val fr = hrvEngine.getFilteredResult()
                beatsCounted = fr.validIbiCount
                // A beat reading ends as soon as it has its clean beats (or at the time cap).
                if (beatTarget > 0 && beatsCounted >= beatTarget) remainingSeconds = 0
                signalWeak = (measurementLengthSec - remainingSeconds) >= 20 &&
                    fr.totalBeatCount >= 15 && fr.artifactRatio > 0.20

                val hardwareState = computeHardwareState()
                val packet = TelemetryPacket(
                    timestamp = System.currentTimeMillis(),
                    heartRate = currentHeartRate,
                    rmssd = rmssdStd,
                    sdnn = sdnnStd,
                    pnn50 = pnn50Std,
                    meanIbi = meanIbi,
                    lfPower = spectral.lf,
                    hfPower = spectral.hf,
                    lfHfRatio = spectral.lfHf,
                    totalPower = spectral.totalPower,
                    stressScore = scores.stressBaevsky,
                    energyScore = scores.energyWelltory,
                    productivityScore = (100 - scores.stressBaevsky).coerceIn(20, 99),
                    coherenceScore = spectral.coherence,
                    breathingRate = breathingRate,
                    isResting = isResting,
                    motionEnergy = (motionEnergy * 100).toInt() / 100f,
                    lastIbiMs = hrvEngine.getLastIbi(),
                    ibiCount = hrvEngine.getIbiCount(),
                    sensorSource = "Galaxy Watch",

                    sdnnStandard = sdnnStd,
                    rmssdStandard = rmssdStd,
                    pnn50Standard = pnn50Std,
                    stressBaevsky = scores.stressBaevsky,
                    energyWelltory = scores.energyWelltory,


                    isMeasuring180s = true,
                    remainingSeconds180s = remainingSeconds,
                    hourlySyncEnabled = hourlySyncEnabled,
                    isOnBody = (hardwareState == "ON_BODY"),
                    isCharging = isCharging,
                    hardwareState = hardwareState,
                    isMobileConnected = isMobileConnected,
                    signalWeak = signalWeak,
                    beatTarget = beatTarget
                )

                lastPacket = packet
                if (isMobileConnected) {
                    val json = packet.toJson()
                    sendWearableMessage("/pulse_telemetry", json)
                    broadcastToTcpClients(json)
                }

                updateNotification(
                    formatCountdownNotification(remainingSeconds, currentHeartRate),
                    activeSession = true
                )
            }

            if (remainingSeconds <= 0) {
                finishMeasurementSession()
            }
        }
    }

    /** Builds a session record from everything the HRV engine has collected since it was last cleared. */
    private fun buildSessionFromEngine(
        durationSeconds: Int,
        triggerType: String,
        activityContext: String = "REST",
        stageTag: String? = null
    ): MeasurementSession {
        // Pull in any beats the SDK batched while the screen was off, before computing anything.
        ibiTracker.flushAndWait()
        syncSensorHrAvg()
        // Which beats the reading is worked out from: our own beat finder (default), unless its
        // signal is poor on this reading or the user chose Samsung's beats in Settings.
        val samsungExport = hrvEngine.exportRaw()
        val ppg = ibiTracker.ppgBeats()
        val tol = IbiArtifactFilter.medianTolerance
        val noisy = HrvMethods.pulseNoisy(ppg, hrvEngine.rawBeats(), samsungExport.second, samsungExport.third, tol)
        // Samsung's own beats can be missing for a whole reading (21 Dec, 6 pm: none, while our finder had 203).
        // Then our beats are used rather than saving an empty 0 ms reading; its quality check still applies.
        val samsungEmpty = hrvEngine.getAcceptedRawIbis().size < MIN_BEATS && ppg.size >= MIN_BEATS
        val usePulse = samsungEmpty || (BeatFilterSettings.usePulseSignal(this) &&
            HrvMethods.pulseUsable(ppg, samsungExport.third, tol) && !noisy)
        val engine = if (usePulse) HrvEngine().also { it.loadBeats(ppg, samsungExport.third) } else hrvEngine
        Log.i(tag, "Beat source: ${if (usePulse) "our beat finder" else "Samsung"} (pulse beats=${ppg.size}, noisy=$noisy, samsungEmpty=$samsungEmpty)")
        ibiTracker.saveRawSignal(filesDir)

        val filtered = engine.getFilteredResult()
        val rmssdStd = engine.calculateRmssdStandard()
        val sdnnStd = engine.calculateSdnnStandard()
        val pnn50Std = engine.calculatePnn50Standard()
        val meanIbi = filtered.meanIbiMs // recomputed from the cleaned IBIs
        val spectral = engine.calculateSpectral()
        val scores = engine.calculateScores(rmssdStd, sdnnStd, pnn50Std, spectral)
        val breathingRate = engine.calculateBreathingRate(isResting)

        val sensorAvgHr = if (sessionHeartRates.isNotEmpty()) sessionHeartRates.average().toInt() else currentHeartRate
        val minHr = if (sessionHeartRates.isNotEmpty()) sessionHeartRates.minOrNull() ?: currentHeartRate else currentHeartRate
        val maxHr = if (sessionHeartRates.isNotEmpty()) sessionHeartRates.maxOrNull() ?: currentHeartRate else currentHeartRate
        // heartRateAvg = 60000 / meanIbiMs, so the two are mathematically consistent.
        // Falls back to the sensor average only when no clean IBIs exist.
        val avgHr = if (filtered.meanIbiMs > 0) filtered.consistentHrAvg else sensorAvgHr

        Log.i(
            tag,
            "IBI quality: beats=${filtered.totalBeatCount} valid=${filtered.validIbiCount} " +
                "artifactRatio=${"%.3f".format(Locale.US, filtered.artifactRatio)} lowQuality=${filtered.isLowQuality} " +
                "acceptedAtSensor=${hrvEngine.getAcceptedRawIbis().size} sensorHrAvg=$sensorAvgHr"
        )

        val ibiExport = engine.exportRaw()
        val session = MeasurementSession(
            timestamp = System.currentTimeMillis(),
            triggerType = triggerType,
            durationSeconds = durationSeconds,
            sampleCount = sessionHeartRates.size,
            heartRateAvg = avgHr,
            heartRateMin = minHr,
            heartRateMax = maxHr,
            meanIbiMs = meanIbi,
            breathingRateAvg = breathingRate,

            // IBI quality gate
            rawIbiCount = filtered.totalBeatCount,
            validIbiCount = filtered.validIbiCount,
            artifactRatio = filtered.artifactRatio,
            isLowQuality = filtered.isLowQuality,

            // Model 1
            sdnnStandard = sdnnStd,
            rmssdStandard = rmssdStd,
            pnn50Standard = pnn50Std,
            stressBaevsky = scores.stressBaevsky,
            energyWelltory = scores.energyWelltory,


            // Auxiliary Baevsky / Frequency
            baevskySi = scores.baevsky.si,
            modaMs = scores.baevsky.modaMs,
            amo50Pct = scores.baevsky.amo50Pct,
            mxdmnSec = scores.baevsky.mxdmnSec,
            lfHfRatio = spectral.lfHf,
            coherenceScore = spectral.coherence,
            sensorSource = "Galaxy Watch",
            // Manual readings (phone or watch button) were previously all saved as "AUTO".
            stageTag = stageTag ?: when {
                triggerType == MorningReading.TRIGGER -> "MORNING"
                triggerType.startsWith("HOURLY") -> "AUTO"
                else -> "MANUAL"
            },
            activityContext = activityContext,
            // The trigger type stays HOURLY_SCHEDULED for compatibility; the real schedule goes here.
            intervalMode = if (triggerType.startsWith("HOURLY")) {
                prefs.getString(HourlyMeasurementReceiver.PREF_INTERVAL_MODE, "1H") ?: "1H"
            } else "",
            ibiRaw = ibiExport.first,
            ibiTotalBeats = ibiExport.second,
            ibiSensorHr = ibiExport.third,
            ppgIbis = PpgBeatDetector.export(ppg),
            samsungIbis = samsungExport.first,
            samsungTotalBeats = samsungExport.second,
            beatSource = if (usePulse) HrvMethods.SOURCE_PULSE else HrvMethods.SOURCE_SAMSUNG,
            mathsVersion = HrvMaths.VERSION
        )

        return session
    }

    private fun finishMeasurementSession() {
        Log.i(tag, "180s Measurement Finished! Finalizing and dispatching to phone...")
        signalWeak = false

        val elapsed = ((System.currentTimeMillis() - measureStartMs) / 1000L).toInt().coerceIn(1, measurementLengthSec)
        val session = buildSessionFromEngine(if (beatTarget > 0) elapsed else measurementLengthSec, currentTriggerType)
        beatTarget = 0
        if (currentTriggerType == MorningReading.TRIGGER) MorningReading.markDone(this)
        if (!session.isLowQuality) LatestScore.save(this, session.energyWelltory, session.rmssdStandard.toInt(), session.timestamp,
            session.heartRateAvg, session.sdnnStandard.toInt(), session.triggerType)
        lastSession = session
        ReadingCard.show(this, session)
        val sessionJson = session.toJson()

        // 1. Send session record to mobile via Google Play Services Wearable. The message is lost if
        // the phone is out of reach at that moment (e.g. at night), so the reading is also stored in
        // the Data Layer, which delivers it when the phone is next connected.
        SkipLog.storeSession(this, session.id, sessionJson)
        if (isMobileConnected) {
            sendWearableMessage("/pulse_session_record", sessionJson)
            broadcastToTcpClients("SESSION_RECORD:$sessionJson")
        }

        // 3. Haptic vibration alert (2 pulses), not for automatic readings in a silent night
        if (!SilentNight.quietNow(this, currentTriggerType)) try {
            vibrator?.let {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val timings = longArrayOf(0, 250, 150, 250)
                    it.vibrate(VibrationEffect.createWaveform(timings, -1))
                } else {
                    @Suppress("DEPRECATION")
                    it.vibrate(500)
                }
            }
        } catch (_: Exception) {}

        // 180s measurement complete - immediately power down PPG LEDs & exit service
        isMeasuring180s = false
        remainingSeconds = 0
        stopServiceCleanly()
        Log.i(tag, "180s session saved. Service stopped for deep Doze.")
    }

    /**
     * Exercise mode: measures continuously and saves a segment every [EXERCISE_SEGMENT_SECONDS]
     * (activityContext = "EXERCISE"). On stop it keeps measuring for [EXERCISE_COOLDOWN_SECONDS]
     * and saves a cool-down segment (stageTag = "EXERCISE_COOLDOWN") so the phone can compute
     * one-minute heart-rate recovery. Charging or taking the watch off ends the session.
     */
    private fun startExerciseMode() {
        if (!computeCurrentOnBody()) {
            broadcastHardwareState(force = true)
            return
        }
        isExercising = true
        exerciseStopRequested = false
        exerciseActive = true
        exerciseCoolDown = false
        exerciseStartMs = System.currentTimeMillis()
        dispatchCurrentTelemetry()
        wakeLock?.acquire(3 * 60 * 60 * 1000L) // up to 3 hours
        registerSensors()
        bringAppToFront()
        exerciseJob?.cancel()
        exerciseJob = serviceScope.launch(Dispatchers.Default) {
            val startMs = System.currentTimeMillis()
            while (isActive && !exerciseStopRequested) {
                hrvEngine.clear()
                sessionHeartRates.clear()
                var t = 0
                while (isActive && t < EXERCISE_SEGMENT_SECONDS && !exerciseStopRequested) {
                    delay(1000L)
                    if (isCharging || !computeCurrentOnBody()) {
                        Log.w(tag, "Exercise ended: state=${computeHardwareState()}")
                        exerciseStopRequested = true
                        break
                    }
                    if (currentHeartRate > 0) sessionHeartRates.add(currentHeartRate)
                    t++
                    val mins = (System.currentTimeMillis() - startMs) / 60000
                    updateNotification("Exercise • ${mins} min • ${currentHeartRate} bpm", activeSession = true)
                }
                if (t >= 10) dispatchSession(buildSessionFromEngine(t, "EXERCISE", "EXERCISE", "EXERCISE"))
            }
            // One-minute cool-down for heart-rate recovery (skipped if charging / off wrist).
            if (!isCharging && computeCurrentOnBody()) {
                exerciseCoolDown = true
                dispatchCurrentTelemetry()
                hrvEngine.clear()
                sessionHeartRates.clear()
                var t = 0
                while (isActive && t < EXERCISE_COOLDOWN_SECONDS && !isCharging && computeCurrentOnBody()) {
                    delay(1000L)
                    if (currentHeartRate > 0) sessionHeartRates.add(currentHeartRate)
                    t++
                    updateNotification("Cool-down • ${EXERCISE_COOLDOWN_SECONDS - t}s • ${currentHeartRate} bpm", activeSession = true)
                }
                if (t >= EXERCISE_COOLDOWN_SECONDS) {
                    dispatchSession(buildSessionFromEngine(t, "EXERCISE", "EXERCISE", "EXERCISE_COOLDOWN"))
                }
            }
            isExercising = false
            exerciseActive = false
            exerciseCoolDown = false
            dispatchCurrentTelemetry()
            stopServiceCleanly()
        }
    }

    private fun stopExerciseMode() {
        exerciseStopRequested = true
    }

    private fun dispatchSession(session: MeasurementSession) {
        lastSession = session
        SkipLog.storeSession(this, session.id, session.toJson())
        if (isMobileConnected) {
            val json = session.toJson()
            sendWearableMessage("/pulse_session_record", json)
            broadcastToTcpClients("SESSION_RECORD:$json")
        }
    }

    private fun cancelMeasurement180s() {
        signalWeak = false
        beatTarget = 0
        countdownJob?.cancel()
        isMeasuring180s = false
        remainingSeconds = 0
        stopServiceCleanly()
    }

    private fun registerSensors() {
        if (isCharging) {
            registerOffBodySensorOnly()
            return
        }
        unregisterSensors()
        val hrSensor = sensorManager.getDefaultSensor(Sensor.TYPE_HEART_RATE)
        hrSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_FASTEST)
        }

        val offBodySensor = sensorManager.getDefaultSensor(Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT)
        offBodySensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }

        // IBIs come only from the Samsung Health Sensor SDK, and only with ibiStatus == 0
        LiveHrv.readingTakes(LiveHrv.Source(ibiTracker, hrvEngine))
        ibiTracker.start()

        val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        accelSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    private fun registerOffBodySensorOnly() {
        unregisterSensors()
        val offBodySensor = sensorManager.getDefaultSensor(Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT)
        offBodySensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    private fun unregisterPpgSensors() {
        registerOffBodySensorOnly()
    }

    private fun unregisterSensors() {
        LiveHrv.readingLetsGo()
        ibiTracker.stop()
        try {
            sensorManager.unregisterListener(this)
        } catch (_: Exception) {}
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        when (event.sensor.type) {
            Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT -> {
                val contactState = event.values[0]
                val onWrist = (contactState != 0f)
                if (onWrist) {
                    offBodySinceMs = 0L
                    val wasOffBody = !isOnBody
                    isOnBody = true
                    hardwareOffBodyExplicit = true
                    if (wasOffBody && !isCharging) {
                        registerSensors()
                        if (!isMeasuring180s && !isExercising && MorningReading.isDue(this)) {
                            // First wrist-on after waking: give the strap 20 s to settle, then measure.
                            serviceScope.launch(Dispatchers.Default) {
                                delay(20_000L)
                                if (!isMeasuring180s && !isExercising && MorningReading.isDue(this@PulseSensorService)) {
                                    currentTriggerType = MorningReading.TRIGGER
                                    startMeasurement180s()
                                }
                            }
                        }
                    }
                } else {
                    isOnBody = false
                    hardwareOffBodyExplicit = false
                    offBodySinceMs = System.currentTimeMillis()
                    unregisterPpgSensors()
                    discardBuffersForOffBodyOrCharging()
                    if (isMeasuring180s) {
                        rejectStart("OFF_BODY")
                        cancelMeasurement180s()
                    }
                }
                Log.i(tag, "Offbody sensor state: isOnBody=$isOnBody isCharging=$isCharging (raw=$contactState)")
                broadcastHardwareState(force = false)
            }
            Sensor.TYPE_HEART_RATE -> {
                if (isCharging) return
                val hr = event.values[0].toInt()
                if (hr > 0) {
                    currentHeartRate = hr
                    lastValidPulseTimeMs = System.currentTimeMillis()
                    offBodySinceMs = 0L
                    isOnBody = true
                } else if (offBodySinceMs == 0L) {
                    offBodySinceMs = System.currentTimeMillis()
                }
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val magnitude = sqrt((x * x + y * y + z * z).toDouble()).toFloat()
                val delta = abs(magnitude - 9.80665f)
                motionEnergy = 0.85f * motionEnergy + 0.15f * delta
                isResting = motionEnergy < 0.45f
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if (sensor?.type == Sensor.TYPE_HEART_RATE) {
            if (accuracy == SensorManager.SENSOR_STATUS_NO_CONTACT) {
                if (offBodySinceMs == 0L) {
                    offBodySinceMs = System.currentTimeMillis()
                }
                currentHeartRate = 0
                Log.w(tag, "Heart rate sensor reported NO_CONTACT (watch removed from body)")
            } else if (accuracy > SensorManager.SENSOR_STATUS_NO_CONTACT && currentHeartRate > 0) {
                offBodySinceMs = 0L
                isOnBody = true
            }
        }
    }

    private fun sendWearableMessage(path: String, json: String) {
        try {
            val nodeClient = Wearable.getNodeClient(this)
            nodeClient.connectedNodes.addOnSuccessListener { nodes ->
                for (node in nodes) {
                    Wearable.getMessageClient(this).sendMessage(
                        node.id,
                        path,
                        json.toByteArray(Charsets.UTF_8)
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(tag, "Wearable message error: ${e.message}")
        }
    }



    private fun broadcastToTcpClients(msg: String) {
        synchronized(connectedClients) {
            val iterator = connectedClients.iterator()
            while (iterator.hasNext()) {
                val client = iterator.next()
                try {
                    val writer = PrintWriter(client.getOutputStream(), true)
                    writer.println(msg)
                } catch (_: Exception) {
                    try { client.close() } catch (_: Exception) {}
                    iterator.remove()
                }
            }
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            channelId,
            "PulseHRV Sensor Service",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "180s spot & hourly scheduled HRV monitoring"
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun formatCountdownNotification(remainingSec: Int, bpm: Int): String {
        val mins = remainingSec / 60
        val secs = remainingSec % 60
        val timer = String.format(Locale.US, "%02d:%02d", mins, secs)
        val bpmText = if (bpm > 0) "$bpm BPM" else "-- BPM"
        return "$timer remaining • $bpmText"
    }

    private fun createNotification(content: String, activeSession: Boolean = false): Notification {
        val tapIntent = Intent(this, WearMainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val tapPendingIntent = PendingIntent.getActivity(
            this,
            101,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (activeSession) (if (isExercising) "PulseHRV • Exercise" else "PulseHRV • Reading") else "PulseHRV"
        val builder = androidx.core.app.NotificationCompat.Builder(this, channelId)
            .setContentTitle(title)
            .setContentText(content)
            .setSmallIcon(R.drawable.ic_ongoing_heart)
            .setContentIntent(tapPendingIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(true)

        if (activeSession) {
            builder.setCategory(androidx.core.app.NotificationCompat.CATEGORY_STOPWATCH)
            val stopIntent = Intent(this, PulseSensorService::class.java).apply {
                // During exercise, Stop ends the workout properly (last segment + cool-down).
                action = if (isExercising) ACTION_STOP_EXERCISE else ACTION_CANCEL_180S
            }
            val stopPendingIntent = PendingIntent.getService(
                this,
                102,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.ic_media_pause, "Stop", stopPendingIntent)

            // Ongoing activity: while a reading or exercise runs, the watch face and app launcher show
            // a PulseHRV indicator with the countdown / elapsed time (like a timer or a call);
            // tapping it returns to the app. It goes away with this notification when the session ends.
            try {
                val now = android.os.SystemClock.elapsedRealtime()
                // A practice running on the phone at the same time shows beside the reading on the watch face.
                val practice = PracticeMirror.current()?.takeIf { !isExercising }
                val status = androidx.wear.ongoing.Status.Builder()
                    .addTemplate(if (isExercising) "Exercise #t#" else if (practice != null) "HRV #t# · Breathe #b#" else "HRV #t#")
                    .addPart("t", if (isExercising)
                        androidx.wear.ongoing.Status.StopwatchPart(now - (System.currentTimeMillis() - exerciseStartMs))
                    else
                        androidx.wear.ongoing.Status.TimerPart(now + remainingSeconds * 1000L))
                    .apply { if (practice != null) addPart("b", androidx.wear.ongoing.Status.TimerPart(now + PracticeMirror.leftSec(practice) * 1000L)) }
                    .build()
                androidx.wear.ongoing.OngoingActivity.Builder(applicationContext, notificationId, builder)
                    .setStaticIcon(R.drawable.ic_ongoing_heart)
                    .setTouchIntent(tapPendingIntent)
                    .setCategory(androidx.core.app.NotificationCompat.CATEGORY_STOPWATCH)
                    .setStatus(status)
                    .build()
                    .apply(applicationContext)
            } catch (e: Exception) {
                Log.e(tag, "Ongoing activity error: ${e.message}")
            }
        }

        return builder.build()
    }

    private fun updateNotification(content: String, activeSession: Boolean = false) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(notificationId, createNotification(content, activeSession))
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(batteryReceiver)
        } catch (_: Exception) {}
        hourlyPrecheckJob?.cancel()
        countdownJob?.cancel()
        serviceScope.cancel()
        unregisterSensors()
        if (wakeLock?.isHeld == true) {
            wakeLock?.release()
        }
        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        isRunning = false
        isMeasuring180s = false
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
