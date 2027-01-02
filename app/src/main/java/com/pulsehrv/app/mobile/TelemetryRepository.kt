package com.pulsehrv.app.mobile

import android.content.Context
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket

object TelemetryRepository {

    private val tag = "TelemetryRepository"

    private val _currentPacket = MutableStateFlow(TelemetryPacket())
    val currentPacket: StateFlow<TelemetryPacket> = _currentPacket.asStateFlow()

    private val _history = MutableStateFlow<List<TelemetryPacket>>(emptyList())
    val history: StateFlow<List<TelemetryPacket>> = _history.asStateFlow()

    private val _connectionStatus = MutableStateFlow("Connecting to Galaxy Watch 7...")
    val connectionStatus: StateFlow<String> = _connectionStatus.asStateFlow()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var tcpJob: Job? = null
    private var lastPacketTimeMs = 0L

    private var appContext: Context? = null
    private var pendingManualActivityContext: String = "REST"

    fun setPendingActivityContext(activity: String) {
        pendingManualActivityContext = activity
        pendingSetAtMs = System.currentTimeMillis()
        Log.i(tag, "Set pending manual activity context: $activity")
    }

    /** Last reading the watch refused or stopped: reason ("CHARGING" / "OFF_BODY") and when. */
    private val _startRejected = MutableStateFlow<Pair<String, Long>?>(null)
    val startRejected: StateFlow<Pair<String, Long>?> = _startRejected.asStateFlow()
    fun onStartRejected(reason: String) { _startRejected.value = reason to System.currentTimeMillis() }

    /** Tags chosen in the activity prompt, applied to the next manual reading that arrives. */
    @Volatile private var pendingTags: String = ""
    @Volatile private var pendingSetAtMs = 0L
    fun setPendingTags(tags: String) { pendingTags = tags; pendingSetAtMs = System.currentTimeMillis() }

    /** Applies the pending activity and tags (if any) to a reading that just arrived from the watch. */
    fun applyPending(session: MeasurementSession): MeasurementSession {
        // The same reading can arrive twice (message and Wi-Fi); keep what the first copy got.
        MeasurementHistoryRepository.allSessions.value.firstOrNull { it.id == session.id }?.let { old ->
            return session.copy(tags = old.tags, activityContext = old.activityContext)
        }
        // Only the manual reading the user asked for gets the prompt's activity and tags; auto,
        // morning and exercise readings leave them waiting (they expire after 10 minutes).
        if (session.triggerType != "MANUAL_180S") return session
        if (System.currentTimeMillis() - pendingSetAtMs > 10 * 60_000L) { pendingTags = ""; pendingManualActivityContext = "REST" }
        val activity = consumePendingActivityContext()
        val tags = pendingTags; pendingTags = ""
        var s = if (activity != "REST") session.copy(activityContext = activity) else session
        if (tags.isNotEmpty()) s = s.copy(tags = tags)
        return s
    }

    fun consumePendingActivityContext(): String {
        val act = pendingManualActivityContext
        pendingManualActivityContext = "REST"
        return act
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        MeasurementHistoryRepository.init(context)
        com.pulsehrv.app.mobile.strap.StrapNights.load(context)
        startDirectWifiClient()
        startConnectionWatchdog(context)
    }

    private var isBatterySaverDisconnected = false
    private var wasSessionNotificationActive = false
    private var lastTelemetryTimestampMs = 0L
    private var lastHardwareStateTimestampMs = 0L

    fun onHardwareStateReceived(rawState: String) {
        val parts = rawState.split("|")
        val state = parts[0]
        val stateTs = parts.getOrNull(1)?.toLongOrNull() ?: 0L

        // Drop legacy untimestamped queued messages, stale >30s messages, and out-of-order messages
        if (stateTs <= 0L) {
            return
        }
        val ageMs = System.currentTimeMillis() - stateTs
        if (ageMs > 30_000L || stateTs < lastHardwareStateTimestampMs ||
            (lastTelemetryTimestampMs > 0L && stateTs + 1500L < lastTelemetryTimestampMs)
        ) {
            return
        }
        lastHardwareStateTimestampMs = stateTs

        val current = _currentPacket.value
        val charging = state == "CHARGING"
        val onBody = state == "ON_BODY"
        _currentPacket.value = current.copy(
            isCharging = charging,
            isOnBody = onBody,
            hardwareState = state,
            heartRate = if (onBody) current.heartRate else 0,
            isMeasuring180s = if (onBody) current.isMeasuring180s else false
        )
        _isConnected.value = true
        lastPacketTimeMs = System.currentTimeMillis()
        if (!onBody && wasSessionNotificationActive) {
            appContext?.let { MobileSessionNotificationService.stop(it) }
            wasSessionNotificationActive = false
        }
    }

    /** When the last finished reading arrived; a "measuring" packet sent before this is out of date. */
    @Volatile private var readingFinishedAtMs = 0L

    /**
     * A finished reading arrived from the watch: its 3-minute countdown is over. Without this the last
     * "measuring" packet the watch sent before it went quiet stayed current, and opening the app
     * showed the reading screen for a reading that had already ended.
     */
    fun onReadingFinished() {
        readingFinishedAtMs = System.currentTimeMillis()
        clearMeasuring()
    }

    private fun clearMeasuring() {
        val cur = _currentPacket.value
        if (cur.isMeasuring180s || cur.remainingSeconds180s != 0) {
            _currentPacket.value = cur.copy(isMeasuring180s = false, remainingSeconds180s = 0)
        }
        if (wasSessionNotificationActive) {
            appContext?.let { MobileSessionNotificationService.stop(it) }
            wasSessionNotificationActive = false
        }
    }

    fun onPacketReceived(incoming: TelemetryPacket) {
        // "Measuring" with no time left, or sent before the reading's result came in, is not a reading.
        val packet = if (incoming.isMeasuring180s &&
            (incoming.remainingSeconds180s <= 0 || incoming.timestamp in 1..readingFinishedAtMs)
        ) incoming.copy(isMeasuring180s = false, remainingSeconds180s = 0) else incoming
        if (!packet.isMobileConnected) {
            onWatchDisconnectedByBatterySaver()
            return
        }
        if (isBatterySaverDisconnected) {
            return
        }
        val ageMs = System.currentTimeMillis() - packet.timestamp
        if (packet.timestamp > 0L && (ageMs > 30_000L || packet.timestamp < lastTelemetryTimestampMs)) {
            return
        }
        if (packet.timestamp > lastTelemetryTimestampMs) {
            lastTelemetryTimestampMs = packet.timestamp
        }
        _currentPacket.value = packet
        _isConnected.value = true
        lastPacketTimeMs = System.currentTimeMillis()
        val statusPrefix = when {
            packet.isCharging || packet.hardwareState == "CHARGING" -> "Watch is Charging"
            !packet.isOnBody || packet.hardwareState == "OFF_BODY" -> "Watch Off-Body"
            packet.isMeasuring180s -> "180s Test Active (${packet.remainingSeconds180s}s left)"
            else -> "Ready"
        }
        _connectionStatus.value = "$statusPrefix • ${packet.sensorSource}"

        // Update or stop persistent phone foreground notification during 180s session
        appContext?.let { ctx ->
            if (packet.isMeasuring180s && packet.remainingSeconds180s > 0 && !packet.isCharging && packet.isOnBody) {
                MobileSessionNotificationService.startOrUpdate(ctx, packet.remainingSeconds180s, packet.heartRate)
                wasSessionNotificationActive = true
            } else if (wasSessionNotificationActive) {
                MobileSessionNotificationService.stop(ctx)
                wasSessionNotificationActive = false
            }
        }

        if (!packet.isCharging && packet.isOnBody && packet.hardwareState != "CHARGING") {
            val list = _history.value.toMutableList()
            list.add(packet)
            if (list.size > 60) {
                list.removeAt(0)
            }
            _history.value = list
        }
    }

    fun onWatchDisconnectedByBatterySaver() {
        isBatterySaverDisconnected = true
        _isConnected.value = false
        _connectionStatus.value = "Watch Disconnected (Battery Saver Active)"
        if (wasSessionNotificationActive) {
            appContext?.let { MobileSessionNotificationService.stop(it) }
            wasSessionNotificationActive = false
        }
        Log.i(tag, "Watch disconnected by battery saver toggle")
    }

    fun reconnect(context: Context) {
        isBatterySaverDisconnected = false
        _connectionStatus.value = "Connecting to Watch PulseHRV app..."
        startDirectWifiClient()
        scope.launch {
            try {
                val nodeClient = com.google.android.gms.wearable.Wearable.getNodeClient(context)
                nodeClient.connectedNodes.addOnSuccessListener { nodes ->
                    if (nodes.isNotEmpty()) {
                        _isConnected.value = true
                        _connectionStatus.value = "Connected • ${nodes.first().displayName}"
                        // Send connect command to start continuous telemetry
                        val messageClient = com.google.android.gms.wearable.Wearable.getMessageClient(context)
                        for (node in nodes) {
                            messageClient.sendMessage(node.id, "/pulse_command_connect", byteArrayOf())
                        }
                    } else {
                        _connectionStatus.value = "No Wearable Nodes Found"
                    }
                }.addOnFailureListener {
                    _connectionStatus.value = "Connection Failed"
                }
            } catch (e: Exception) {
                Log.e(tag, "Reconnect error: ${e.message}")
            }
        }
    }

    /**
     * After the app starts nothing has come from the watch yet, so the link must be looked up: without this Today said
     * "Watch not connected" until the next reading, with the watch on the wrist. Only looks; it does not wake the watch app.
     */
    internal fun shouldLookForWatch(connected: Boolean, switchedOff: Boolean, now: Long, lastLookMs: Long) =
        !connected && !switchedOff && now - lastLookMs >= 12_000L

    private fun lookForWatch(context: Context) {
        try {
            com.google.android.gms.wearable.Wearable.getNodeClient(context).connectedNodes.addOnSuccessListener { nodes ->
                if (nodes.isNotEmpty() && !isBatterySaverDisconnected && !_isConnected.value) {
                    _isConnected.value = true
                    _connectionStatus.value = "Connected • ${nodes.first().displayName}"
                }
            }
        } catch (e: Exception) {
            Log.w(tag, "Could not look for the watch: ${e.message}")
        }
    }

    /** Waking the watch's reading service is costly: at most once every 10 minutes (it used to be every 16 s, all day). */
    internal fun shouldPingWatch(now: Long, lastPingMs: Long) = now - lastPingMs >= PING_EVERY_MS
    private var lastPingMs = 0L
    private const val PING_EVERY_MS = 10 * 60_000L

    private fun startConnectionWatchdog(context: Context) {
        scope.launch {
            var lastLookMs = 0L
            while (isActive) {
                val t = System.currentTimeMillis()
                if (shouldLookForWatch(_isConnected.value, isBatterySaverDisconnected, t, lastLookMs)) { lastLookMs = t; lookForWatch(context) }
                delay(4000L)
                if (isBatterySaverDisconnected) {
                    continue
                }
                val now = System.currentTimeMillis()
                // The watch went quiet mid-"reading" (it finished or slept): no reading is running.
                if (_currentPacket.value.isMeasuring180s && now - lastPacketTimeMs > 10_000L) clearMeasuring()
                if (lastPacketTimeMs == 0L && _isConnected.value) {
                    com.google.android.gms.wearable.Wearable.getNodeClient(context).connectedNodes.addOnSuccessListener { nodes ->
                        if (nodes.isEmpty() && lastPacketTimeMs == 0L) { _isConnected.value = false; _connectionStatus.value = "Watch Disconnected" }
                    }
                }
                if (lastPacketTimeMs > 0 && (now - lastPacketTimeMs > 15000L)) {
                    // Check if bluetooth wearable nodes are still available before declaring disconnected
                    try {
                        val nodeClient = com.google.android.gms.wearable.Wearable.getNodeClient(context)
                        nodeClient.connectedNodes.addOnSuccessListener { nodes ->
                            if (nodes.isEmpty()) {
                                _isConnected.value = false
                                _connectionStatus.value = "Watch Disconnected"
                            } else if (shouldPingWatch(System.currentTimeMillis(), lastPingMs)) {
                                // The watch is there and simply quiet between readings: ask for one fresh status, rarely.
                                lastPingMs = System.currentTimeMillis()
                                val messageClient = com.google.android.gms.wearable.Wearable.getMessageClient(context)
                                for (node in nodes) {
                                    messageClient.sendMessage(node.id, "/pulse_command_connect", byteArrayOf())
                                }
                            }
                        }
                    } catch (_: Exception) {
                        _isConnected.value = false
                        _connectionStatus.value = "Watch Disconnected"
                    }
                }
            }
        }
    }

    private fun startDirectWifiClient() {
        tcpJob?.cancel()
        tcpJob = scope.launch {
            while (isActive) {
                if (isBatterySaverDisconnected) {
                    delay(3000L)
                    continue
                }
                try {
                    val socket = Socket()
                    socket.connect(InetSocketAddress("192.168.137.122", 8888), 3000)
                    Log.i(tag, "Connected to watch TCP socket at 192.168.137.122:8888")
                    if (!isBatterySaverDisconnected) {
                        _isConnected.value = true
                        _connectionStatus.value = "Direct Wi-Fi Connected • Galaxy Watch 7"
                    }

                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                    while (isActive) {
                        val line = reader.readLine() ?: break
                        val trimmed = line.trim()
                        if (trimmed == "MOBILE_DISCONNECTED") {
                            onWatchDisconnectedByBatterySaver()
                            break
                        } else if (trimmed.startsWith("SESSION_RECORD:")) {
                            val json = trimmed.removePrefix("SESSION_RECORD:")
                            MeasurementSession.fromJson(json)?.let { received ->
                                if (received.ibiRaw.isNotEmpty()) {
                                    MeasurementHistoryRepository.saveIbis(received.id, received.ibiRaw, received.ibiTotalBeats, received.ibiSensorHr)
                                }
                                MeasurementHistoryRepository.addFromWatch(applyPending(received.copy(ibiRaw = "")), hasBeats = received.ibiRaw.isNotEmpty())
                                onReadingFinished()
                            }
                        } else {
                            TelemetryPacket.fromJson(trimmed)?.let { packet ->
                                onPacketReceived(packet)
                            }
                        }
                    }
                    socket.close()
                } catch (_: Exception) {
                    if (System.currentTimeMillis() - lastPacketTimeMs > 12000L) {
                        // Check nodes before showing disconnected
                        val ctx = appContext
                        if (ctx != null) {
                            com.google.android.gms.wearable.Wearable.getNodeClient(ctx).connectedNodes.addOnSuccessListener { nodes ->
                                if (nodes.isEmpty()) {
                                    _isConnected.value = false
                                    _connectionStatus.value = "Watch Not Connected"
                                }
                            }
                        }
                    }
                    delay(3000L)
                }
            }
        }
    }

    fun triggerWatch180sTest(context: Context) {
        appContext = context.applicationContext
        MobileSessionNotificationService.startOrUpdate(context, 180, _currentPacket.value.heartRate)
        wasSessionNotificationActive = true
        scope.launch {
            // 1. Wearable Message: Launch Watch UI and begin 180s PPG capture
            try {
                val nodeClient = com.google.android.gms.wearable.Wearable.getNodeClient(context)
                nodeClient.connectedNodes.addOnSuccessListener { nodes ->
                    val messageClient = com.google.android.gms.wearable.Wearable.getMessageClient(context)
                    for (node in nodes) {
                        messageClient.sendMessage(node.id, "/start_manual_hrv", byteArrayOf())
                    }
                }
            } catch (e: Exception) {
                Log.e(tag, "Wearable trigger error: ${e.message}")
            }

            // 2. Direct TCP Socket trigger
            try {
                val socket = Socket()
                socket.connect(InetSocketAddress("192.168.137.122", 8888), 1500)
                val writer = java.io.PrintWriter(socket.getOutputStream(), true)
                writer.println("START_180S")
                socket.close()
            } catch (_: Exception) {}
        }
    }

    fun cancelRemote180s() {
        appContext?.let { cancelWatch180sTest(it) }
    }

    /** The watch never confirmed the start: remove the "3:00" notification put up for it. */
    fun clearUnconfirmedStart(context: Context) {
        if (wasSessionNotificationActive && !_currentPacket.value.isMeasuring180s) {
            MobileSessionNotificationService.stop(context)
            wasSessionNotificationActive = false
        }
    }

    fun cancelWatch180sTest(context: Context) {
        if (wasSessionNotificationActive) {
            MobileSessionNotificationService.stop(context)
            wasSessionNotificationActive = false
        }
        scope.launch {
            try {
                val nodeClient = com.google.android.gms.wearable.Wearable.getNodeClient(context)
                nodeClient.connectedNodes.addOnSuccessListener { nodes ->
                    val messageClient = com.google.android.gms.wearable.Wearable.getMessageClient(context)
                    for (node in nodes) {
                        messageClient.sendMessage(node.id, "/pulse_command_cancel_180s", byteArrayOf())
                    }
                }
            } catch (_: Exception) {}

            try {
                val socket = Socket()
                socket.connect(InetSocketAddress("192.168.137.122", 8888), 1500)
                val writer = java.io.PrintWriter(socket.getOutputStream(), true)
                writer.println("CANCEL_180S")
                socket.close()
            } catch (_: Exception) {}
        }
    }

    /** Starts or stops Exercise mode on the watch (continuous readings, then a 1-minute cool-down). */
    fun triggerWatchExercise(context: Context, start: Boolean) {
        scope.launch {
            try {
                val nodeClient = com.google.android.gms.wearable.Wearable.getNodeClient(context)
                nodeClient.connectedNodes.addOnSuccessListener { nodes ->
                    val messageClient = com.google.android.gms.wearable.Wearable.getMessageClient(context)
                    val path = if (start) "/pulse_command_start_exercise" else "/pulse_command_stop_exercise"
                    for (node in nodes) messageClient.sendMessage(node.id, path, byteArrayOf())
                }
            } catch (e: Exception) {
                Log.e(tag, "Exercise trigger error: ${e.message}")
            }
        }
    }
}
