package com.pulsehrv.app.mobile.strap

import androidx.core.content.ContextCompat
import android.content.IntentFilter
import android.content.Intent
import android.content.BroadcastReceiver
import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.ParcelUuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * The chest strap over ordinary Bluetooth (Heart Rate service). The caller holds the Nearby devices permission.
 * One strap at a time; a dropped link is tried again until [close].
 */
@SuppressLint("MissingPermission")
class StrapLink(private val context: Context, private val onPacket: (HeartRatePacket) -> Unit) {
    data class Found(val address: String, val name: String)
    enum class State { IDLE, SEARCHING, CONNECTING, CONNECTED, BLUETOOTH_OFF }

    private val _state = MutableStateFlow(State.IDLE)
    val state = _state.asStateFlow()
    private val _found = MutableStateFlow<List<Found>>(emptyList())
    val found = _found.asStateFlow()

    private val adapter: BluetoothAdapter? get() = context.getSystemService(BluetoothManager::class.java)?.adapter
    private var gatt: BluetoothGatt? = null
    private var scanning = false
    private var wanted: String? = null
    private var heardAt = 0L
    private var triedAt = 0L
    private var fails = 0

    private val scan = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val name = result.scanRecord?.deviceName ?: runCatching { result.device.name }.getOrNull() ?: "Heart rate sensor"
            val f = Found(result.device.address, name)
            if (_found.value.none { it.address == f.address }) _found.value = (_found.value + f).sortedByDescending { it.name.startsWith("Polar") }
        }
    }

    /** Bluetooth switched off or on while the strap screen is open. */
    private val power = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0) != BluetoothAdapter.STATE_TURNING_OFF) return
            drop()
            _state.value = State.BLUETOOTH_OFF
        }
    }
    private var watching = false
    private fun watchPower() {
        if (watching) return
        ContextCompat.registerReceiver(context, power, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        watching = true
    }

    fun search() {
        watchPower()
        val scanner = adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner
        if (scanner == null) { _state.value = State.BLUETOOTH_OFF; return }
        drop()
        _found.value = emptyList()
        scanner.startScan(listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(HEART_RATE)).build()),
            ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scan)
        scanning = true
        _state.value = State.SEARCHING
    }

    private fun stopSearch() {
        if (scanning) runCatching { adapter?.bluetoothLeScanner?.stopScan(scan) }
        scanning = false
    }

    fun connect(address: String) {
        watchPower()
        stopSearch()
        // Remembered first, so revive() can try again when Bluetooth comes on later.
        wanted = address
        val device = runCatching { adapter?.takeIf { it.isEnabled }?.getRemoteDevice(address) }.getOrNull()
        if (device == null) { _state.value = State.BLUETOOTH_OFF; return }
        gatt?.close()
        triedAt = System.currentTimeMillis()
        _state.value = State.CONNECTING
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
    }

    /** Called now and then by a recording: a link that is off, stuck or silent is made again from the start. */
    fun revive(now: Long = System.currentTimeMillis()) {
        val address = wanted ?: return
        if (_state.value == State.BLUETOOTH_OFF || _state.value == State.IDLE || StrapWatch.stale(now, heardAt, triedAt, fails)) { fails++; connect(address) }
    }

    /** Lets the strap go for good, and stops listening for Bluetooth being switched. */
    fun close() {
        drop()
        if (watching) runCatching { context.unregisterReceiver(power) }
        watching = false
    }

    private fun drop() {
        stopSearch()
        runCatching { gatt?.disconnect(); gatt?.close() }
        gatt = null
        _state.value = State.IDLE
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (g !== gatt) return
            if (newState == BluetoothProfile.STATE_CONNECTED) g.discoverServices()
            else if (newState == BluetoothProfile.STATE_DISCONNECTED) { _state.value = State.CONNECTING; g.connect() }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            // A failed start is dropped and tried again.
            val c = g.getService(HEART_RATE)?.getCharacteristic(MEASUREMENT) ?: return g.disconnect()
            g.setCharacteristicNotification(c, true)
            val d = c.getDescriptor(NOTIFY_CONFIG) ?: return
            @Suppress("DEPRECATION")
            if (android.os.Build.VERSION.SDK_INT >= 33) g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            else { d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE; g.writeDescriptor(d) }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) g.disconnect()
        }

        @Deprecated("Before Android 13")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (android.os.Build.VERSION.SDK_INT < 33) received(g, c.value)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) = received(g, value)

        private fun received(g: BluetoothGatt, value: ByteArray) {
            if (g !== gatt) return
            val packet = HeartRatePacket.parse(value) ?: return
            _state.value = State.CONNECTED
            heardAt = System.currentTimeMillis()
            fails = 0
            onPacket(packet)
        }
    }

    private companion object {
        fun uuid(short: String): UUID = UUID.fromString("0000$short-0000-1000-8000-00805f9b34fb")
        val HEART_RATE = uuid("180d")
        val MEASUREMENT = uuid("2a37")
        val NOTIFY_CONFIG = uuid("2902")
    }
}
