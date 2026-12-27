package com.pulsehrv.app.mobile.strap

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import java.util.UUID

/** Asks the H10 for its ECG over Polar's measurement-data service. One step at a time, as Bluetooth requires. */
@SuppressLint("MissingPermission")
class EcgLink(private val context: Context, private val onSamples: (IntArray) -> Unit, private val onProblem: (String) -> Unit) {
    private var gatt: BluetoothGatt? = null

    fun connect(address: String) {
        val device = runCatching { context.getSystemService(BluetoothManager::class.java)?.adapter?.takeIf { it.isEnabled }?.getRemoteDevice(address) }.getOrNull()
        if (device == null) { onProblem("Switch Bluetooth on."); return }
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
    }

    /** Tells the strap to stop streaming before letting it go. */
    @Suppress("DEPRECATION")
    fun close() {
        val g = gatt ?: return
        gatt = null
        runCatching {
            g.getService(SERVICE)?.getCharacteristic(CONTROL)?.let { c ->
                val stop = byteArrayOf(3, 0)
                if (android.os.Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, stop, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
                else { c.value = stop; g.writeCharacteristic(c) }
            }
        }
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ runCatching { g.disconnect(); g.close() } }, 300)
    }

    /** The strap's answer to a command: 0xF0, command, type, then 0 for accepted (6 means already running). */
    private fun answered(v: ByteArray) {
        if (v.size >= 4 && v[0] == 0xF0.toByte() && v[1].toInt() == 2 && v[3].toInt() != 0 && v[3].toInt() != 6) onProblem("The strap refused to start the ECG. Close this page and try again.")
    }

    @Suppress("DEPRECATION")
    private fun listen(g: BluetoothGatt, id: UUID, value: ByteArray): Boolean {
        val c = g.getService(SERVICE)?.getCharacteristic(id) ?: return false
        g.setCharacteristicNotification(c, true)
        val d = c.getDescriptor(NOTIFY_CONFIG) ?: return false
        if (android.os.Build.VERSION.SDK_INT >= 33) g.writeDescriptor(d, value) else { d.value = value; g.writeDescriptor(d) }
        return true
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) g.requestMtu(232)
            else if (newState == BluetoothProfile.STATE_DISCONNECTED) onProblem("The strap is not connected. Wet its pads and put it on.")
        }
        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) { g.discoverServices() }
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (!listen(g, CONTROL, BluetoothGattDescriptor.ENABLE_INDICATION_VALUE)) onProblem("This strap does not offer an ECG.")
        }
        @Suppress("DEPRECATION")
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) { onProblem("The strap refused the ECG request."); return }
            if (d.characteristic.uuid == CONTROL) listen(g, DATA, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            else {
                val c = g.getService(SERVICE)?.getCharacteristic(CONTROL) ?: return
                // Start ECG: 130 samples a second, 14 bits.
                val start = byteArrayOf(2, 0, 0, 1, 0x82.toByte(), 0, 1, 1, 0x0E, 0)
                if (android.os.Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, start, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
                else { c.value = start; g.writeCharacteristic(c) }
            }
        }
        @Deprecated("Before Android 13")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (android.os.Build.VERSION.SDK_INT >= 33) return
            if (c.uuid == DATA) EcgFrame.parse(c.value)?.let(onSamples) else if (c.uuid == CONTROL) answered(c.value)
        }
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            if (c.uuid == DATA) EcgFrame.parse(value)?.let(onSamples) else if (c.uuid == CONTROL) answered(value)
        }
    }

    private companion object {
        val SERVICE: UUID = UUID.fromString("fb005c80-02e7-f387-1cad-8acd2d8df0c8")
        val CONTROL: UUID = UUID.fromString("fb005c81-02e7-f387-1cad-8acd2d8df0c8")
        val DATA: UUID = UUID.fromString("fb005c82-02e7-f387-1cad-8acd2d8df0c8")
        val NOTIFY_CONFIG: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
