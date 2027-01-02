package com.pulsehrv.app.mobile.strap

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import java.util.UUID

/** A strap that is not a Polar, over the ordinary Bluetooth Heart Rate service. Used by [StrapHub] only. */
@SuppressLint("MissingPermission")
class GattStrap(private val context: Context, private val onPacket: (HeartRatePacket) -> Unit, private val onDropped: () -> Unit) {
    private var gatt: BluetoothGatt? = null

    fun connect(device: BluetoothDevice) {
        close()
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
    }

    fun close() {
        runCatching { gatt?.disconnect(); gatt?.close() }
        gatt = null
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (g !== gatt) return
            if (newState == BluetoothProfile.STATE_CONNECTED) g.discoverServices()
            else if (newState == BluetoothProfile.STATE_DISCONNECTED) { onDropped(); g.connect() }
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
            if (g === gatt) HeartRatePacket.parse(value)?.let(onPacket)
        }
    }

    private companion object {
        fun uuid(short: String): UUID = UUID.fromString("0000$short-0000-1000-8000-00805f9b34fb")
        val HEART_RATE = uuid("180d")
        val MEASUREMENT = uuid("2a37")
        val NOTIFY_CONFIG = uuid("2902")
    }
}
