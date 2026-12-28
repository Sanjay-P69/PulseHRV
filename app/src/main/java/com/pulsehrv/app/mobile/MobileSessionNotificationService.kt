package com.pulsehrv.app.mobile

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import java.util.Locale

class MobileSessionNotificationService : Service() {

    companion object {
        private const val CHANNEL_ID = "pulse_hrv_live_session"
        private const val NOTIFICATION_ID = 2002
        const val ACTION_UPDATE = "com.pulsehrv.app.mobile.ACTION_UPDATE_SESSION_NOTIF"
        const val ACTION_STOP_SESSION = "com.pulsehrv.app.mobile.ACTION_STOP_SESSION"
        const val EXTRA_REMAINING_SEC = "extra_remaining_sec"
        const val EXTRA_HEART_RATE = "extra_heart_rate"

        fun startOrUpdate(context: Context, remainingSeconds: Int, heartRate: Int) {
            val intent = Intent(context, MobileSessionNotificationService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_REMAINING_SEC, remainingSeconds)
                putExtra(EXTRA_HEART_RATE, heartRate)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {}
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, MobileSessionNotificationService::class.java))
            } catch (_: Exception) {}
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_SESSION -> {
                TelemetryRepository.cancelRemote180s()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE, null -> {
                val remaining = intent?.getIntExtra(EXTRA_REMAINING_SEC, 180) ?: 180
                val hr = intent?.getIntExtra(EXTRA_HEART_RATE, 0) ?: 0
                val notif = buildNotification(remaining, hr)
                // Not dataSync: Android 15 allows that type 6 hours a day, then throws here and the whole app stops
                // (28 Dec, 6 am: it took the night strap recording with it).
                runCatching {
                    ServiceCompat.startForeground(this, NOTIFICATION_ID, notif,
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0)
                }.onFailure { stopSelf() }
            }
        }
        return START_NOT_STICKY
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Live 180s HRV Session",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing countdown and heart rate during 180s HRV capture"
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(remainingSec: Int, bpm: Int): Notification {
        val mins = remainingSec.coerceAtLeast(0) / 60
        val secs = remainingSec.coerceAtLeast(0) % 60
        val timer = String.format(Locale.US, "%02d:%02d", mins, secs)
        val bpmText = if (bpm > 0) "$bpm BPM" else "-- BPM"

        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val openPending = PendingIntent.getActivity(
            this,
            201,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, MobileSessionNotificationService::class.java).apply {
            action = ACTION_STOP_SESSION
        }
        val stopPending = PendingIntent.getService(
            this,
            202,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        return builder
            .setContentTitle("PulseHRV • 180s Live Capture")
            .setContentText("$timer remaining • $bpmText")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_pause,
                    "Stop",
                    stopPending
                ).build()
            )
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
