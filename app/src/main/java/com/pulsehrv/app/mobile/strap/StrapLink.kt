package com.pulsehrv.app.mobile.strap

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
 * Every StrapLink shares the one connection in [StrapHub], kept while any of them is open.
 */
@SuppressLint("MissingPermission")
class StrapLink(private val context: Context, private val listener: (HeartRatePacket) -> Unit) {
    data class Found(val address: String, val name: String)
    enum class State { IDLE, SEARCHING, CONNECTING, CONNECTED, BLUETOOTH_OFF }

    private val _state = MutableStateFlow(State.IDLE)
    val state = _state.asStateFlow()
    private val _found = MutableStateFlow<List<Found>>(emptyList())
    val found = _found.asStateFlow()

    private val adapter: BluetoothAdapter? get() = context.getSystemService(BluetoothManager::class.java)?.adapter
    private var scanning = false
    private var wanted: String? = null

    private val scan = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val name = result.scanRecord?.deviceName ?: runCatching { result.device.name }.getOrNull() ?: "Heart rate sensor"
            val f = Found(result.device.address, name)
            if (_found.value.none { it.address == f.address }) _found.value = (_found.value + f).sortedByDescending { it.name.startsWith("Polar") }
        }
    }

    fun search() {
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
        stopSearch()
        wanted = address
        StrapHub.join(this, context, address)
    }

    /** Called now and then by a recording: a link that is off, stuck or silent is made again. */
    fun revive(now: Long = System.currentTimeMillis()) {
        if (wanted != null) StrapHub.revive(now)
    }

    /** Stops listening; the strap is let go when nothing else listens. */
    fun close() {
        drop()
    }

    private fun drop() {
        stopSearch()
        wanted = null
        StrapHub.leave(this)
        _state.value = State.IDLE
    }

    internal fun onState(s: State) { if (wanted != null) _state.value = s }
    internal fun onPacket(p: HeartRatePacket) { if (wanted != null) listener(p) }
    private companion object {
        fun uuid(short: String): UUID = UUID.fromString("0000$short-0000-1000-8000-00805f9b34fb")
        val HEART_RATE = uuid("180d")
    }
}
