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
import kotlinx.coroutines.*
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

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
    @Volatile private var isExercising = false
    @Volatile private var exerciseStopRequested = false
    private var exerciseJob: Job? = null

    // TCP Server for direct Wi-Fi telemetry streaming
    private var serverSocket: ServerSocket? = null
    private val connectedClients = mutableListOf<Socket>()

    companion object {
        const val ACTION_INIT = "com.pulsehrv.app.INIT"
        const val ACTION_START_MANUAL_180S = "com.pulsehrv.app.START_MANUAL_180S"
        const val ACTION_CANCEL_180S = "com.pulsehrv.app.CANCEL_180S"
        const val ACTION_START_HOURLY_180S = "com.pulsehrv.app.START_HOURLY_180S"
        const val ACTION_START_HOURLY_PRECHECK = "com.pulsehrv.app.START_HOURLY_PRECHECK"
        const val ACTION_TOGGLE_HOURLY_SYNC = "com.pulsehrv.app.TOGGLE_HOURLY_SYNC"
        const val ACTION_TOGGLE_MOBILE_CONNECTION = "com.pulsehrv.app.TOGGLE_MOBILE_CONNECTION"
        const val ACTION_CONNECT = "com.pulsehrv.app.CONNECT"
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
        isMobileConnected = prefs.getBoolean("mobile_connected_enabled", true)

        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "PulseHRV:SensorWakeLock"
        ).apply {
            setReferenceCounted(false)
        }

        createNotificationChannel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                notificationId,
                createNotification("PulseHRV Continuous Monitoring Active"),
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            )
        } else {
            startForeground(notificationId, createNotification("PulseHRV Continuous Monitoring Active"))
        }

        isRunning = true

        // Ensure hourly alarm is scheduled if enabled
        if (hourlySyncEnabled) {
            HourlyMeasurementReceiver.scheduleNextHourlyAlarm(this)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_INIT
        Log.i(tag, "onStartCommand with action: $action")

        when (action) {
            ACTION_INIT, ACTION_CONNECT -> {
                isMobileConnected = true
                prefs.edit().putBoolean("mobile_connected_enabled", true).apply()
                broadcastHardwareState(force = true)
                if (!isMeasuring180s && !isExercising) stopServiceCleanly()
            }
            ACTION_START_MANUAL_180S -> {
                currentTriggerType = "MANUAL_180S"
                isOnBody = true
                // Plugged in counts as charging even when the battery reports NOT_CHARGING (battery protection on the dock).
                updateChargingStateFromIntent(registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
                if (isCharging) {
                    Log.w(tag, "Manual 180s blocked: Watch is CHARGING")
                    broadcastHardwareState(force = true)
                    stopServiceCleanly()
                } else {
                    bringAppToFront()
                    startMeasurement180s()
                }
            }
            ACTION_START_HOURLY_180S, ACTION_START_HOURLY_PRECHECK -> {
                currentTriggerType = "HOURLY_SCHEDULED"
                runPointInTimeCheckAndMeasure(bringToFront = false)
            }
            ACTION_START_EXERCISE -> {
                updateChargingStateFromIntent(registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
                if (isCharging || isMeasuring180s || isExercising) {
                    Log.w(tag, "Exercise mode not started: charging=$isCharging measuring=$isMeasuring180s exercising=$isExercising")
                    broadcastHardwareState(force = true)
                } else {
                    startExerciseMode()
                }
            }
            ACTION_STOP_EXERCISE -> {
                if (isExercising) stopExerciseMode()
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

    private fun stopServiceCleanly() {
        unregisterSensors()
        if (wakeLock?.isHeld == true) {
            wakeLock?.release()
        }
        isRunning = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun runPointInTimeCheckAndMeasure(bringToFront: Boolean) {
        if (isMeasuring180s || isExercising) {
            Log.i(tag, "Point-in-time check skipped: 180s measurement already active")
            return
        }
        hourlyPrecheckJob?.cancel()
        hourlyPrecheckJob = serviceScope.launch(Dispatchers.Default) {
            wakeLock?.acquire(5_000L)
            try {
                // 1. Instant Sticky Battery Check (< 1 ms, zero listener registration)
                // Plugged in counts as charging even when the battery reports NOT_CHARGING (battery protection on the dock).
                updateChargingStateFromIntent(registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
                if (isCharging) {
                    Log.i(tag, "Point-in-time check aborted: Watch is CHARGING")
                    broadcastHardwareState(force = true)
                    stopServiceCleanly()
                    return@launch
                }

                // 2. 2-Second One-Shot Off-Body Check, then immediately unregister
                registerOffBodySensorOnly()
                delay(2000L)
                unregisterSensors()

                if (!isOnBody) {
                    Log.i(tag, "Point-in-time check aborted: Watch is OFF_BODY")
                    broadcastHardwareState(force = true)
                    stopServiceCleanly()
                    return@launch
                }

                if (bringToFront) bringAppToFront()
                startMeasurement180s()
            } finally {
                if (!isMeasuring180s && wakeLock?.isHeld == true) {
                    wakeLock?.release()
                }
            }
        }
    }

    private fun runHourlyHardwarePrecheckAndMeasure() {
        if (isMeasuring180s) {
            Log.i(tag, "Hourly pre-check skipped: 180s measurement already active")
            return
        }
        hourlyPrecheckJob?.cancel()
        hourlyPrecheckJob = serviceScope.launch(Dispatchers.Default) {
            wakeLock?.acquire(10_000L)
            try {
                // Refresh battery status & off-body sensor without waking PPG LEDs
                val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                updateChargingStateFromIntent(batteryIntent)
                registerOffBodySensorOnly()

                // 3-second hardware pre-check before waking BioActive PPG LEDs
                delay(3000L)

                if (isCharging || !isOnBody) {
                    Log.i(
                        tag,
                        "Hourly pre-check aborted before waking PPG LEDs: state=${computeHardwareState()}"
                    )
                    broadcastHardwareState(force = true)
                    return@launch
                }

                currentTriggerType = "HOURLY_SCHEDULED"
                startMeasurement180s()
            } finally {
                if (!isMeasuring180s && wakeLock?.isHeld == true) {
                    wakeLock?.release()
                }
            }
        }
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

    private fun startContinuousStreaming() {
        continuousStreamingJob?.cancel()
        continuousStreamingJob = serviceScope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(1000L)
                val now = System.currentTimeMillis()

                // Check BatteryManager.isCharging directly without overwriting from stale sticky intents
                // Plugged in counts as charging even when battery protection reports NOT_CHARGING.
                val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                val sticky = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val pluggedNow = (sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
                val chargingNow = pluggedNow || bm?.isCharging == true
                if (chargingNow != isCharging) {
                    isCharging = chargingNow
                    Log.i(tag, "BatteryManager poll updated isCharging=$isCharging")
                    if (isCharging) {
                        countdownJob?.cancel()
                        isMeasuring180s = false
                        remainingSeconds = 0
                        if (wakeLock?.isHeld == true) {
                            wakeLock?.release()
                        }
                        unregisterPpgSensors()
                        discardBuffersForOffBodyOrCharging()
                        updateNotification("Watch is Charging • PPG Off")
                    } else {
                        if (!isMeasuring180s) {
                            updateNotification("PulseHRV Ready • Hourly Sync ${if (hourlySyncEnabled) "ON" else "OFF"}")
                        }
                    }
                    broadcastHardwareState(force = true)
                }

                // Strict 2-second Off-Body / No-Contact guard
                if (!isCharging && offBodySinceMs > 0L && (now - offBodySinceMs >= 2000L) && isOnBody) {
                    Log.w(tag, "Strict >2s off-body / invalid signal confirmed — stopping PPG & discarding buffers")
                    isOnBody = false
                    hardwareOffBodyExplicit = false
                    unregisterPpgSensors()
                    discardBuffersForOffBodyOrCharging()
                    if (isMeasuring180s) {
                        cancelMeasurement180s()
                    }
                    broadcastHardwareState(force = true)
                }

                if (!computeCurrentOnBody() && currentHeartRate > 0) {
                    currentHeartRate = 0
                }
                if (!isMeasuring180s) {
                    dispatchCurrentTelemetry()
                }
            }
        }
    }

    private fun dispatchCurrentTelemetry() {
        val hardwareState = computeHardwareState()
        val effectiveOnBody = (hardwareState == "ON_BODY")
        if (!effectiveOnBody) {
            currentHeartRate = 0
        }
        syncSensorHrAvg()
        val rmssdStd = hrvEngine.calculateRmssdStandard()
        val rmssdPeak = hrvEngine.calculateRmssdPeak()
        val sdnnStd = hrvEngine.calculateSdnnStandard()
        val sdnnRsa = hrvEngine.calculateSdnnRsa()
        val pnn50Std = hrvEngine.calculatePnn50Standard()
        val pnn50Rsa = hrvEngine.calculatePnn50Rsa()
        val meanIbi = hrvEngine.calculateMeanIbi()
        val spectral = hrvEngine.calculateSpectral()
        val dualScores = hrvEngine.calculateDualModels(
            rmssdStd, rmssdPeak, sdnnStd, sdnnRsa, pnn50Std, pnn50Rsa, spectral
        )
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
            rmssd = rmssdPeak,
            sdnn = sdnnRsa,
            pnn50 = pnn50Rsa,
            meanIbi = meanIbi,
            lfPower = spectral.lf,
            hfPower = spectral.hf,
            lfHfRatio = spectral.lfHf,
            totalPower = spectral.totalPower,
            stressScore = dualScores.stressVagal,
            energyScore = dualScores.energyAutonomic,
            productivityScore = (100 - dualScores.stressBaevsky).coerceIn(20, 99),
            coherenceScore = spectral.coherence,
            breathingRate = breathingRate,
            isResting = isResting,
            motionEnergy = (motionEnergy * 100).toInt() / 100f,
            lastIbiMs = hrvEngine.getLastIbi(),
            ibiCount = hrvEngine.getIbiCount(),
            sensorSource = "Galaxy Watch 7 BioActive",

            sdnnStandard = sdnnStd,
            rmssdStandard = rmssdStd,
            pnn50Standard = pnn50Std,
            stressBaevsky = dualScores.stressBaevsky,
            energyWelltory = dualScores.energyWelltory,

            sdnnRsa = sdnnRsa,
            rmssdPeak = rmssdPeak,
            pnn50Rsa = pnn50Rsa,
            stressVagal = dualScores.stressVagal,
            energyAutonomic = dualScores.energyAutonomic,

            isMeasuring180s = isMeasuring180s,
            remainingSeconds180s = remainingSeconds,
            hourlySyncEnabled = hourlySyncEnabled,
            isOnBody = effectiveOnBody,
            isCharging = isCharging,
            hardwareState = hardwareState,
            isMobileConnected = isMobileConnected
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
            broadcastHardwareState(force = true)
            return
        }
        countdownJob?.cancel()
        wakeLock?.acquire(4 * 60 * 1000L) // 4 minutes safety timeout
        registerSensors()

        hrvEngine.clear()
        sessionHeartRates.clear()
        isMeasuring180s = true
        remainingSeconds = 180

        updateNotification(formatCountdownNotification(remainingSeconds, currentHeartRate), activeSession = true)

        countdownJob = serviceScope.launch(Dispatchers.Default) {
            while (isActive && remainingSeconds > 0) {
                delay(1000L)
                if (isCharging || !computeCurrentOnBody()) {
                    Log.w(tag, "180s measurement aborted mid-session: state=${computeHardwareState()}")
                    cancelMeasurement180s()
                    broadcastHardwareState(force = true)
                    return@launch
                }
                remainingSeconds--

                // Calculate metrics with dual models (on artifact-filtered IBIs)
                syncSensorHrAvg()
                val rmssdStd = hrvEngine.calculateRmssdStandard()
                val rmssdPeak = hrvEngine.calculateRmssdPeak()
                val sdnnStd = hrvEngine.calculateSdnnStandard()
                val sdnnRsa = hrvEngine.calculateSdnnRsa()
                val pnn50Std = hrvEngine.calculatePnn50Standard()
                val pnn50Rsa = hrvEngine.calculatePnn50Rsa()
                val meanIbi = hrvEngine.calculateMeanIbi()
                val spectral = hrvEngine.calculateSpectral()
                val dualScores = hrvEngine.calculateDualModels(
                    rmssdStd, rmssdPeak, sdnnStd, sdnnRsa, pnn50Std, pnn50Rsa, spectral
                )
                val breathingRate = hrvEngine.calculateBreathingRate(isResting)

                if (currentHeartRate > 0) {
                    sessionHeartRates.add(currentHeartRate)
                }

                val hardwareState = computeHardwareState()
                val packet = TelemetryPacket(
                    timestamp = System.currentTimeMillis(),
                    heartRate = currentHeartRate,
                    rmssd = rmssdPeak,
                    sdnn = sdnnRsa,
                    pnn50 = pnn50Rsa,
                    meanIbi = meanIbi,
                    lfPower = spectral.lf,
                    hfPower = spectral.hf,
                    lfHfRatio = spectral.lfHf,
                    totalPower = spectral.totalPower,
                    stressScore = dualScores.stressVagal,
                    energyScore = dualScores.energyAutonomic,
                    productivityScore = (100 - dualScores.stressBaevsky).coerceIn(20, 99),
                    coherenceScore = spectral.coherence,
                    breathingRate = breathingRate,
                    isResting = isResting,
                    motionEnergy = (motionEnergy * 100).toInt() / 100f,
                    lastIbiMs = hrvEngine.getLastIbi(),
                    ibiCount = hrvEngine.getIbiCount(),
                    sensorSource = "Galaxy Watch 7 BioActive",

                    // Dual Models
                    sdnnStandard = sdnnStd,
                    rmssdStandard = rmssdStd,
                    pnn50Standard = pnn50Std,
                    stressBaevsky = dualScores.stressBaevsky,
                    energyWelltory = dualScores.energyWelltory,

                    sdnnRsa = sdnnRsa,
                    rmssdPeak = rmssdPeak,
                    pnn50Rsa = pnn50Rsa,
                    stressVagal = dualScores.stressVagal,
                    energyAutonomic = dualScores.energyAutonomic,

                    isMeasuring180s = true,
                    remainingSeconds180s = remainingSeconds,
                    hourlySyncEnabled = hourlySyncEnabled,
                    isOnBody = (hardwareState == "ON_BODY"),
                    isCharging = isCharging,
                    hardwareState = hardwareState,
                    isMobileConnected = isMobileConnected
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
        val filtered = hrvEngine.getFilteredResult()
        val rmssdStd = hrvEngine.calculateRmssdStandard()
        val rmssdPeak = hrvEngine.calculateRmssdPeak()
        val sdnnStd = hrvEngine.calculateSdnnStandard()
        val sdnnRsa = hrvEngine.calculateSdnnRsa()
        val pnn50Std = hrvEngine.calculatePnn50Standard()
        val pnn50Rsa = hrvEngine.calculatePnn50Rsa()
        val meanIbi = filtered.meanIbiMs // recomputed from the cleaned IBIs
        val spectral = hrvEngine.calculateSpectral()
        val dualScores = hrvEngine.calculateDualModels(
            rmssdStd, rmssdPeak, sdnnStd, sdnnRsa, pnn50Std, pnn50Rsa, spectral
        )
        val breathingRate = hrvEngine.calculateBreathingRate(isResting)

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
            stressBaevsky = dualScores.stressBaevsky,
            energyWelltory = dualScores.energyWelltory,

            // Model 2
            sdnnRsa = sdnnRsa,
            rmssdPeak = rmssdPeak,
            pnn50Rsa = pnn50Rsa,
            stressVagal = dualScores.stressVagal,
            energyAutonomic = dualScores.energyAutonomic,

            // Auxiliary Baevsky / Frequency
            baevskySi = dualScores.baevsky.si,
            modaMs = dualScores.baevsky.modaMs,
            amo50Pct = dualScores.baevsky.amo50Pct,
            mxdmnSec = dualScores.baevsky.mxdmnSec,
            lfHfRatio = spectral.lfHf,
            coherenceScore = spectral.coherence,
            sensorSource = "Galaxy Watch 7 BioActive",
            // Manual readings (phone or watch button) were previously all saved as "AUTO".
            stageTag = stageTag ?: if (triggerType.startsWith("HOURLY")) "AUTO" else "MANUAL",
            activityContext = activityContext,
            // The trigger type stays HOURLY_SCHEDULED for compatibility; the real schedule goes here.
            intervalMode = if (triggerType.startsWith("HOURLY")) {
                prefs.getString(HourlyMeasurementReceiver.PREF_INTERVAL_MODE, "1H") ?: "1H"
            } else ""
        )

        return session
    }

    private fun finishMeasurementSession() {
        Log.i(tag, "180s Measurement Finished! Finalizing and dispatching to phone...")

        val session = buildSessionFromEngine(180, currentTriggerType)
        lastSession = session
        val sessionJson = session.toJson()

        // 1. Send session record to mobile via Google Play Services Wearable
        if (isMobileConnected) {
            sendWearableMessage("/pulse_session_record", sessionJson)
            broadcastToTcpClients("SESSION_RECORD:$sessionJson")
        }

        // 3. Haptic vibration alert (2 pulses)
        try {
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
            stopServiceCleanly()
        }
    }

    private fun stopExerciseMode() {
        exerciseStopRequested = true
    }

    private fun dispatchSession(session: MeasurementSession) {
        lastSession = session
        if (isMobileConnected) {
            val json = session.toJson()
            sendWearableMessage("/pulse_session_record", json)
            broadcastToTcpClients("SESSION_RECORD:$json")
        }
    }

    private fun cancelMeasurement180s() {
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
                    }
                } else {
                    isOnBody = false
                    hardwareOffBodyExplicit = false
                    offBodySinceMs = System.currentTimeMillis()
                    unregisterPpgSensors()
                    discardBuffersForOffBodyOrCharging()
                    if (isMeasuring180s) {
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

    private fun startTcpServer() {
        serviceScope.launch(Dispatchers.IO) {
            try {
                serverSocket = ServerSocket(8888).apply {
                    reuseAddress = true
                }
                while (isActive) {
                    val client = serverSocket?.accept() ?: break
                    synchronized(connectedClients) {
                        connectedClients.add(client)
                    }
                    handleTcpClient(client)
                }
            } catch (e: Exception) {
                Log.e(tag, "TCP Server exception: ${e.message}")
            }
        }
    }

    private fun handleTcpClient(client: Socket) {
        serviceScope.launch(Dispatchers.IO) {
            try {
                val reader = java.io.BufferedReader(java.io.InputStreamReader(client.getInputStream()))
                while (isActive) {
                    val line = reader.readLine() ?: break
                    val trimmed = line.trim()
                    if (trimmed == "START_180S") {
                        withContext(Dispatchers.Main) {
                            currentTriggerType = "MANUAL_180S"
                            startMeasurement180s()
                        }
                    } else if (trimmed == "CANCEL_180S") {
                        withContext(Dispatchers.Main) {
                            cancelMeasurement180s()
                        }
                    }
                }
            } catch (_: Exception) {}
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

        val builder = Notification.Builder(this, channelId)
            .setContentTitle(if (activeSession) "PulseHRV • 180s Capture" else "PulseHRV")
            .setContentText(content)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(tapPendingIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(true)

        if (activeSession) {
            builder.setCategory(Notification.CATEGORY_STOPWATCH)
            val stopIntent = Intent(this, PulseSensorService::class.java).apply {
                action = ACTION_CANCEL_180S
            }
            val stopPendingIntent = PendingIntent.getService(
                this,
                102,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_pause,
                    "Stop",
                    stopPendingIntent
                ).build()
            )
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
