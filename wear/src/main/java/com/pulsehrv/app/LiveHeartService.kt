package com.pulsehrv.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.google.android.gms.wearable.Wearable

/** When to send a heart rate to the phone, and when to stop. Pure, so it is unit-tested. */
class LiveHeartRule(private var askedAt: Long) {
    private var sentAt = 0L

    /** The phone asked again: the practice is still going on. */
    fun asked(now: Long) { askedAt = now }

    /** At most every two seconds, and only a real heart rate (0 means the watch is loose, off or charging). */
    fun send(bpm: Int, now: Long): Boolean {
        if (bpm !in 30..230 || now - sentAt < EVERY_MS) return false
        sentAt = now
        return true
    }

    /** The phone asks every 25 s; after 70 s without it (app closed, out of reach) the sensor must not stay on. */
    fun over(now: Long) = now - askedAt > STOP_AFTER_MS

    companion object { const val EVERY_MS = 2_000L; const val STOP_AFTER_MS = 70_000L }
}

/**
 * Heart rate only, for a breathing practice on the phone. It never starts a reading, computes no HRV and saves nothing,
 * and it is separate from [PulseSensorService], so an automatic reading can run beside it unchanged.
 */
class LiveHeartService : Service(), SensorEventListener {
    private val sensors by lazy { getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    private val main = Handler(Looper.getMainLooper())
    private var rule: LiveHeartRule? = null
    private var wake: PowerManager.WakeLock? = null
    private val check = object : Runnable {
        override fun run() { if (rule?.over(System.currentTimeMillis()) != false) stopSelf() else main.postDelayed(this, 10_000L) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android wants the notification up first, also when the command is only to stop.
        val note = notification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) startForeground(NOTE_ID, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH) else startForeground(NOTE_ID, note)
        if (intent?.action != ACTION_START) { stopSelf(); return START_NOT_STICKY }
        val now = System.currentTimeMillis()
        rule?.let { it.asked(now); return START_NOT_STICKY }
        val heart = sensors.getDefaultSensor(Sensor.TYPE_HEART_RATE)
        if (heart == null) { stopSelf(); return START_NOT_STICKY }
        rule = LiveHeartRule(now)
        wake = (getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PulseHRV:LiveHeart").apply { acquire(MAX_MS) }
        sensors.registerListener(this, heart, SensorManager.SENSOR_DELAY_NORMAL)
        main.postDelayed(check, 10_000L)
        return START_NOT_STICKY
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val bpm = event?.values?.firstOrNull()?.toInt() ?: return
        if (rule?.send(bpm, System.currentTimeMillis()) != true) return
        try {
            Wearable.getNodeClient(this).connectedNodes.addOnSuccessListener { nodes ->
                nodes.forEach { Wearable.getMessageClient(this).sendMessage(it.id, "/pulse_live_hr", bpm.toString().toByteArray()) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not send the heart rate: ${e.message}")
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onDestroy() {
        sensors.unregisterListener(this)
        main.removeCallbacks(check)
        wake?.let { if (it.isHeld) it.release() }
        rule = null
        super.onDestroy()
    }

    private fun notification() = run {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Heart rate during a practice", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 103, Intent(this, WearMainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        NotificationCompat.Builder(this, CHANNEL).setContentTitle("Breathing practice").setContentText("Showing your heart rate on the phone")
            .setSmallIcon(R.drawable.ic_ongoing_heart).setContentIntent(open).setOnlyAlertOnce(true).setOngoing(true).build()
    }

    companion object {
        const val ACTION_START = "com.pulsehrv.app.LIVE_HEART_START"
        private const val TAG = "LiveHeart"
        private const val CHANNEL = "live_heart"
        private const val NOTE_ID = 7331
        /** The longest practice is 30 minutes; the sensor never stays awake beyond this. */
        private const val MAX_MS = 45 * 60_000L
    }
}
