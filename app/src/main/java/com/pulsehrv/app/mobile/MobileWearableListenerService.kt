package com.pulsehrv.app.mobile

import android.util.Log
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

class MobileWearableListenerService : WearableListenerService() {

    private val tag = "MobileWearableListener"

    override fun onMessageReceived(messageEvent: MessageEvent) {
        when (messageEvent.path) {
            "/pulse_telemetry" -> {
                val json = String(messageEvent.data, Charsets.UTF_8)
                TelemetryPacket.fromJson(json)?.let { packet ->
                    TelemetryRepository.onPacketReceived(packet)
                }
            }
            "/pulse_hardware_state" -> {
                val state = String(messageEvent.data, Charsets.UTF_8)
                Log.i(tag, "Received /pulse_hardware_state: $state")
                TelemetryRepository.onHardwareStateReceived(state)
            }
            "/pulse_session_record" -> {
                val json = String(messageEvent.data, Charsets.UTF_8)
                Log.i(tag, "Received /pulse_session_record from watch!")
                MeasurementSession.fromJson(json)?.let { received ->
                    // Beat intervals go to their own table; the reading row stays small.
                    if (received.ibiRaw.isNotEmpty()) {
                        MeasurementHistoryRepository.saveIbis(received.id, received.ibiRaw, received.ibiTotalBeats, received.ibiSensorHr)
                    }
                    val session = received.copy(ibiRaw = "")
                    val activity = TelemetryRepository.consumePendingActivityContext()
                    val finalSession = if (activity != "REST") session.copy(activityContext = activity) else session
                    MeasurementHistoryRepository.addSession(finalSession)
                }
            }
            "/pulse_disconnect" -> {
                Log.i(tag, "Received /pulse_disconnect from watch (battery saver)")
                TelemetryRepository.onWatchDisconnectedByBatterySaver()
            }
            else -> {
                super.onMessageReceived(messageEvent)
            }
        }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        for (event in dataEvents) {
            if (event.type == DataEvent.TYPE_CHANGED && event.dataItem.uri.path == "/pulse_hardware_state") {
                val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                val state = dataMap.getString("state") ?: continue
                val ts = dataMap.getLong("timestamp", 0L)
                Log.i(tag, "DataClient /pulse_hardware_state changed: $state|$ts")
                TelemetryRepository.onHardwareStateReceived("$state|$ts")
            }
        }
    }
}
