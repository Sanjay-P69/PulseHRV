package com.pulsehrv.app.mobile

import android.util.Log
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

class MobileWearableListenerService : WearableListenerService() {

    private val tag = "MobileWearableListener"

    override fun onCreate() {
        super.onCreate()
        // When the phone app isn't open (e.g. at night), the watch's reading wakes only this service.
        // Without this the history had no database, so the reading lived in memory and was lost.
        MeasurementHistoryRepository.init(applicationContext)
    }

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
                if (state.contains("CHARGING")) com.pulsehrv.app.mobile.data.AppSetup.batteryFine(this)
            }
            "/pulse_session_record" -> {
                Log.i(tag, "Received /pulse_session_record from watch!")
                receiveSession(String(messageEvent.data, Charsets.UTF_8))
            }
            "/pulse_live_hr" -> LiveHeart.received(String(messageEvent.data, Charsets.UTF_8))
            "/pulse_live_hrv" -> LiveHeart.receivedHrv(String(messageEvent.data, Charsets.UTF_8))
            "/pulse_battery_low" -> String(messageEvent.data, Charsets.UTF_8).toIntOrNull()?.let { com.pulsehrv.app.mobile.data.AppSetup.batteryLow(this, it) }
            "/pulse_practice_pause" -> BreathingSession.togglePause(this)
            "/pulse_practice_stop" -> BreathingSession.stop(this)
            "/pulse_start_rejected" -> {
                TelemetryRepository.onStartRejected(String(messageEvent.data, Charsets.UTF_8))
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

    /** A reading from the watch (live message or the stored copy). The same reading twice is stored once. */
    private fun receiveSession(json: String) {
        MeasurementSession.fromJson(json)?.let { received ->
            TelemetryRepository.onReadingFinished()
            if (MeasurementHistoryRepository.allSessions.value.any { it.id == received.id }) return
            // Beat intervals go to their own table; the reading row stays small.
            if (received.ibiRaw.isNotEmpty()) {
                MeasurementHistoryRepository.saveIbis(received.id, received.ibiRaw, received.ibiTotalBeats, received.ibiSensorHr)
            }
            MeasurementHistoryRepository.addFromWatch(TelemetryRepository.applyPending(received.copy(ibiRaw = "")), hasBeats = received.ibiRaw.isNotEmpty())
            com.pulsehrv.app.mobile.data.Received.note(this, com.pulsehrv.app.mobile.data.Received.WATCH)
            runCatching { WeeklyDigest.maybeNotify(applicationContext) }
            runCatching { MonthlyNote.maybeNotify(applicationContext) }
        }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        for (event in dataEvents) {
            val path = event.dataItem.uri.path ?: continue
            if (event.type == DataEvent.TYPE_CHANGED && path.startsWith("/pulse_session/")) {
                val json = DataMapItem.fromDataItem(event.dataItem).dataMap.getString("json") ?: continue
                Log.i(tag, "Stored reading from watch: $path")
                receiveSession(json)
                // Received: the watch's stored copy is no longer needed.
                com.google.android.gms.wearable.Wearable.getDataClient(this).deleteDataItems(event.dataItem.uri)
                continue
            }
            if (event.type == DataEvent.TYPE_CHANGED && path == "/pulse_skips") {
                val log = DataMapItem.fromDataItem(event.dataItem).dataMap.getString("log") ?: continue
                SkippedReadings.save(this, log)
                continue
            }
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
