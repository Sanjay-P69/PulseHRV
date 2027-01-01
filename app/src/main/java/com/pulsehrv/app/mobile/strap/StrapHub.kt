package com.pulsehrv.app.mobile.strap

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.polar.sdk.api.PolarBleApi
import com.polar.sdk.api.PolarBleApiCallback
import com.polar.sdk.api.PolarBleApiDefaultImpl
import com.polar.sdk.api.model.PolarDeviceInfo
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The one connection to the strap, shared by everything that listens ([StrapLink]). A Polar strap is reached through
 * Polar's BLE SDK (© Polar Electro Oy, under the Polar SDK licence), which listens for the strap and comes back to it
 * by itself; any other strap over the ordinary Heart Rate service. Everything here runs on the main thread.
 */
@SuppressLint("MissingPermission")
object StrapHub {
    /** Let a screen hand over to the next one without dropping the strap. */
    private const val LINGER_MS = 3_000L

    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val members = LinkedHashSet<StrapLink>()
    private lateinit var app: Context
    private var address: String? = null
    var api: PolarBleApi? = null
        private set
    private var gatt: GattStrap? = null
    private var polar = true
    private var stream: Job? = null
    private var state = StrapLink.State.IDLE
    private var heardAt = 0L
    private var triedAt = 0L
    private var fails = 0
    private var watching = false

    private val _recording = MutableStateFlow<String?>(null)
    /** The strap's id once it can record in its own memory; null while it is not connected. */
    val recording = _recording.asStateFlow()

    private val startAgain = Runnable { if (members.isNotEmpty()) start() }

    private val leaveLater = Runnable {
        if (members.isEmpty()) {
            stop()
            address = null
            state = StrapLink.State.IDLE
        }
    }

    fun join(link: StrapLink, context: Context, strap: String) {
        app = context.applicationContext
        watchPower()
        main.removeCallbacks(leaveLater)
        members += link
        if (address != strap || state == StrapLink.State.IDLE || state == StrapLink.State.BLUETOOTH_OFF) {
            if (address != null && address != strap) stop()
            address = strap
            start()
        } else link.onState(state)
    }

    fun leave(link: StrapLink) {
        if (!members.remove(link)) return
        if (members.isEmpty()) main.postDelayed(leaveLater, LINGER_MS)
    }

    /** Called now and then by a recording: a link that is off, stuck or silent is made again. */
    fun revive(now: Long = System.currentTimeMillis()) {
        if (address == null || members.isEmpty()) return
        val stale = if (polar) StrapWatch.polarStale(now, heardAt, triedAt) else StrapWatch.stale(now, heardAt, triedAt, fails)
        if (state == StrapLink.State.BLUETOOTH_OFF || state == StrapLink.State.IDLE || stale) {
            fails++
            StrapDiary.note(app, "Nothing heard, trying again ($fails)")
            stop()
            triedAt = now
            // Polar's toolkit needs a moment to let go before it is asked again.
            main.removeCallbacks(startAgain)
            main.postDelayed(startAgain, 1_000L)
        }
    }

    private fun set(s: StrapLink.State) {
        state = s
        members.toList().forEach { it.onState(s) }
    }

    private fun start() {
        val strap = address ?: return
        triedAt = System.currentTimeMillis()
        val adapter = app.getSystemService(BluetoothManager::class.java)?.adapter
        val device = runCatching { adapter?.takeIf { it.isEnabled }?.getRemoteDevice(strap) }.getOrNull()
        if (device == null) {
            StrapDiary.note(app, "Bluetooth is off")
            set(StrapLink.State.BLUETOOTH_OFF)
            return
        }
        set(StrapLink.State.CONNECTING)
        // A strap whose name the phone does not know yet is taken for a Polar.
        polar = runCatching { device.name }.getOrNull()?.startsWith("Polar") != false
        StrapDiary.note(app, if (polar) "Looking for the strap" else "Looking for the strap (ordinary Bluetooth)")
        runCatching {
            if (polar) polarApi().connectToDevice(strap)
            else (gatt ?: GattStrap(app, { p -> main.post { received(p) } }, { main.post { dropped() } }).also { gatt = it }).connect(device)
        }.onFailure { StrapDiary.note(app, "Could not connect to the strap (${it.javaClass.simpleName})") }
    }

    private fun stop() {
        stream?.cancel()
        stream = null
        _recording.value = null
        gatt?.close()
        val strap = address ?: return
        if (polar) runCatching { api?.disconnectFromDevice(strap) }
    }

    private fun received(p: HeartRatePacket) {
        if (state != StrapLink.State.CONNECTED) {
            StrapDiary.note(app, "Heartbeat received" + if (p.contact) "" else " (strap says it is not touching skin)")
            set(StrapLink.State.CONNECTED)
        }
        heardAt = System.currentTimeMillis()
        fails = 0
        members.toList().forEach { it.onPacket(p) }
    }

    private fun dropped() {
        if (state == StrapLink.State.CONNECTED) StrapDiary.note(app, "Link dropped")
        if (state != StrapLink.State.BLUETOOTH_OFF && members.isNotEmpty()) set(StrapLink.State.CONNECTING)
    }

    private fun polarApi(): PolarBleApi = api ?: PolarBleApiDefaultImpl.defaultImplementation(app, setOf(
        PolarBleApi.PolarBleSdkFeature.FEATURE_HR,
        PolarBleApi.PolarBleSdkFeature.FEATURE_POLAR_H10_EXERCISE_RECORDING,
        PolarBleApi.PolarBleSdkFeature.FEATURE_POLAR_FILE_TRANSFER)).also { made ->
        api = made
        made.setApiCallback(object : PolarBleApiCallback() {
            override fun disInformationReceived(identifier: String, disInfo: com.polar.androidcommunications.api.ble.model.DisInfo) {}
            override fun htsNotificationReceived(identifier: String, data: com.polar.sdk.api.model.PolarHealthThermometerData) {}
            override fun deviceConnected(polarDeviceInfo: PolarDeviceInfo) { main.post { StrapDiary.note(app, "Connected") } }
            override fun deviceDisconnected(polarDeviceInfo: PolarDeviceInfo) {
                main.post { stream?.cancel(); stream = null; _recording.value = null; dropped() }
            }
            override fun bleSdkFeatureReady(identifier: String, feature: PolarBleApi.PolarBleSdkFeature) {
                main.post {
                    if (members.isEmpty()) return@post
                    if (feature == PolarBleApi.PolarBleSdkFeature.FEATURE_HR) listen(made, identifier)
                    if (feature == PolarBleApi.PolarBleSdkFeature.FEATURE_POLAR_H10_EXERCISE_RECORDING) {
                        _recording.value = identifier
                        StrapMemory.collectIfDue(app)
                    }
                }
            }
        })
    }

    private fun listen(from: PolarBleApi, id: String) {
        stream?.cancel()
        stream = scope.launch {
            try {
                from.startHrStreaming(id).collect { data ->
                    data.samples.forEach { s -> received(HeartRatePacket(s.hr, s.rrsMs, !s.contactStatusSupported || s.contactStatus)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                StrapDiary.note(app, "The strap stopped sending heart rate (${e.javaClass.simpleName})")
            }
        }
    }

    /** Bluetooth switched off or on while something is listening. */
    private fun watchPower() {
        if (watching) return
        watching = true
        ContextCompat.registerReceiver(app, object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0)) {
                    BluetoothAdapter.STATE_TURNING_OFF -> if (members.isNotEmpty()) { StrapDiary.note(app, "Bluetooth switched off"); stop(); set(StrapLink.State.BLUETOOTH_OFF) }
                    BluetoothAdapter.STATE_ON -> if (members.isNotEmpty()) { StrapDiary.note(app, "Bluetooth switched on"); start() }
                }
            }
        }, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
    }
}
