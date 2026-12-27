package com.pulsehrv.app

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.util.Log
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

class WatchWearableListenerService : WearableListenerService() {

    private val tag = "WatchWearableListener"

    override fun onMessageReceived(messageEvent: MessageEvent) {
        val path = messageEvent.path
        Log.i(tag, "Received message from mobile: $path")

        when (path) {
            "/start_hrv_session", "/start_manual_hrv", "/pulse_command_start_180s", "/pulse_command_bring_to_front" -> {
                // 1. Wake screen up and bring WearMainActivity to the front
                bringAppToFront()

                // 2. Start 180s measurement in PulseSensorService
                val intent = Intent(this, PulseSensorService::class.java).apply {
                    action = PulseSensorService.ACTION_START_MANUAL_180S
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent)
                } else {
                    startService(intent)
                }
            }
            "/set_hourly_trigger_source" -> {
                // Stored for reference only. The watch always owns the auto-reading
                // schedule (the phone never schedules readings), so we no longer
                // cancel the alarm when "MOBILE" is selected.
                val src = String(messageEvent.data ?: ByteArray(0)).ifEmpty { "MOBILE" }
                getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE)
                    .edit()
                    .putString("hourly_trigger_source", src)
                    .apply()
            }
            "/set_auto_interval" -> {
                // Auto readings are switched on and off from the phone: "OFF", or a schedule. The phone says it
                // again each time it opens, so only a change is acted on. Off keeps hourly ticks for the morning reading.
                val sent = String(messageEvent.data ?: ByteArray(0))
                val on = sent != "OFF"
                val mode = sent.takeIf { it in HourlyMeasurementReceiver.VALID_MODES } ?: "1H"
                val prefs = getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE)
                if (on != prefs.getBoolean("hourly_sync_enabled", true) || mode != prefs.getString(HourlyMeasurementReceiver.PREF_INTERVAL_MODE, "1H")) {
                    PulseSensorService.hourlySyncEnabled = on
                    prefs.edit().putBoolean("hourly_sync_enabled", on).putString(HourlyMeasurementReceiver.PREF_INTERVAL_MODE, mode).apply()
                    HourlyMeasurementReceiver.applySchedule(this)
                    Log.i(tag, "Auto readings set to $sent")
                }
            }
            "/set_beat_filter" -> {
                val payload = String(messageEvent.data ?: ByteArray(0))
                BeatFilterSettings.save(this, payload)
                Log.i(tag, "Beat filter set to $payload")
            }
            "/set_beat_source" -> {
                val payload = String(messageEvent.data ?: ByteArray(0))
                BeatFilterSettings.saveSource(this, payload)
                Log.i(tag, "Beat source set to $payload")
            }
            "/set_morning" -> {
                MorningReading.save(this, String(messageEvent.data ?: ByteArray(0)))
                HourlyMeasurementReceiver.applySchedule(this)
            }
            "/set_silent_night" -> SilentNight.save(this, String(messageEvent.data ?: ByteArray(0)))
            BatteryReminder.PATH_SET -> BatteryReminder.save(this, String(messageEvent.data ?: ByteArray(0)))
            "/pulse_practice_done" -> { PracticeMirror.ended(); PracticeMarker.cancel(this); WatchTaps.play(this) }
            PracticeMirror.PATH_STATE -> {
                String(messageEvent.data ?: ByteArray(0)).let { if (it.isEmpty()) PracticeMirror.ended() else PracticeMirror.received(it) }
                PracticeMirror.now.value?.let { PracticeMarker.show(this, it) } ?: PracticeMarker.cancel(this)
            }
            "/pulse_strap_live" -> HrvLines.strapReceived(String(messageEvent.data ?: ByteArray(0)))
            PracticeMirror.PATH_PHASE -> PracticeMirror.phaseReceived(String(messageEvent.data ?: ByteArray(0)))
            "/pulse_command_live_hr_start" -> {
                val intent = Intent(this, LiveHeartService::class.java).setAction(LiveHeartService.ACTION_START)
                    .putExtra(LiveHeartService.EXTRA_HRV, String(messageEvent.data ?: ByteArray(0)) == "hrv")
                try { startForegroundService(intent) } catch (e: Exception) { Log.w(tag, "Live heart rate not started: ${e.message}") }
            }
            "/pulse_command_live_hr_stop" -> stopService(Intent(this, LiveHeartService::class.java))
            "/pulse_command_connect" -> {
                // Ensure service is running and sensors are streaming
                val intent = Intent(this, PulseSensorService::class.java).apply {
                    action = PulseSensorService.ACTION_CONNECT
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent)
                } else {
                    startService(intent)
                }
            }
            "/pulse_command_start_exercise", "/pulse_command_stop_exercise" -> {
                val start = path.endsWith("start_exercise")
                if (start) bringAppToFront()
                val intent = Intent(this, PulseSensorService::class.java).apply {
                    action = if (start) PulseSensorService.ACTION_START_EXERCISE else PulseSensorService.ACTION_STOP_EXERCISE
                }
                if (start && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
            }
            "/pulse_command_cancel_180s" -> {
                val intent = Intent(this, PulseSensorService::class.java).apply {
                    action = PulseSensorService.ACTION_CANCEL_180S
                }
                startService(intent)
            }
        }
    }

    private fun bringAppToFront() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            @Suppress("DEPRECATION")
            val wakeLock = pm?.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "PulseHRV:BringToFrontWakeLock"
            )
            wakeLock?.acquire(3000L)

            val activityIntent = Intent(this, WearMainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivity(activityIntent)
            Log.i(tag, "Brought WearMainActivity to the front successfully")
        } catch (e: Exception) {
            Log.e(tag, "Error bringing WearMainActivity to front: ${e.message}")
        }
    }
}

