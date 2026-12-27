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
 * Heart rate for a breathing practice on the phone, and HRV of the last minute when the phone asks for it. It never
 * starts a reading and saves nothing on the watch; an automatic reading can run beside it (see [LiveHrv]).
 */
class LiveHeartService : Service(), SensorEventListener {
    private val sensors by lazy { getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    private val main = Handler(Looper.getMainLooper())
    private var rule: LiveHeartRule? = null
    private var wake: PowerManager.WakeLock? = null
    private var wantHrv = false
    private var own: LiveHrv.Source? = null
    private var mark = -1
    private var marked: HrvEngine? = null
    private val check = object : Runnable {
        override fun run() {
            if (rule?.over(System.currentTimeMillis()) != false) { stopSelf(); return }
            if (wantHrv) hrvTick()
            main.postDelayed(this, TICK_MS)
        }
    }

    /** The beats since this practice began, from the reading's sensor if one is running, else from our own. */
    private fun hrvTick() {
        val source = LiveHrv.reading ?: own ?: takeSensor()
        source.tracker.flush()
        val beats = source.engine.rawBeats()
        // A reading that was already running has older beats; a new one starts counting from zero again.
        if (marked !== source.engine) { marked = source.engine; mark = if (source === own) -1 else beats.lastOrNull()?.seq ?: -1 }
        if ((beats.lastOrNull()?.seq ?: 0) < mark) mark = -1
        val rmssd = RollingRmssd.of(beats.filter { it.seq > mark })
        val before = LiveHrv.now.value
        LiveHrv.show(LiveHrv.Values(before?.bpm ?: 0, rmssd ?: before?.rmssd))
        HrvLines.watch(rmssd) // fresh values only, so a lost signal does not draw a flat line
        rmssd?.let { send("/pulse_live_hrv", it) }
        getSystemService(NotificationManager::class.java).notify(NOTE_ID, notification())
    }

    private fun takeSensor(): LiveHrv.Source {
        val engine = HrvEngine()
        val tracker = SamsungIbiTracker(this, engine)
        tracker.acceptFrom(System.currentTimeMillis())
        tracker.start()
        LiveHrv.releaseOwn = ::dropSensor
        return LiveHrv.Source(tracker, engine).also { own = it }
    }

    private fun dropSensor() {
        own?.tracker?.stop()
        own = null
        LiveHrv.releaseOwn = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android wants the notification up first, also when the command is only to stop.
        val note = notification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) startForeground(NOTE_ID, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH) else startForeground(NOTE_ID, note)
        if (intent?.action != ACTION_START) { stopSelf(); return START_NOT_STICKY }
        val now = System.currentTimeMillis()
        wantHrv = intent.getBooleanExtra(EXTRA_HRV, false)
        if (wantHrv && LiveHrv.now.value == null) LiveHrv.show(LiveHrv.Values(0, null))
        if (wantHrv) PracticeMarker.cancel(this) // its own marker takes over
        if (!wantHrv) { dropSensor(); LiveHrv.show(null) }
        rule?.let { it.asked(now); return START_NOT_STICKY }
        val heart = sensors.getDefaultSensor(Sensor.TYPE_HEART_RATE)
        if (heart == null) { stopSelf(); return START_NOT_STICKY }
        rule = LiveHeartRule(now)
        wake = (getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PulseHRV:LiveHeart").apply { acquire(MAX_MS) }
        sensors.registerListener(this, heart, SensorManager.SENSOR_DELAY_NORMAL)
        main.postDelayed(check, 1_000L)
        return START_NOT_STICKY
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val bpm = event?.values?.firstOrNull()?.toInt() ?: return
        if (rule?.send(bpm, System.currentTimeMillis()) != true) return
        LiveHrv.heart(bpm)
        send("/pulse_live_hr", bpm)
    }

    private fun send(path: String, value: Int) {
        try {
            Wearable.getNodeClient(this).connectedNodes.addOnSuccessListener { nodes ->
                nodes.forEach { Wearable.getMessageClient(this).sendMessage(it.id, path, value.toString().toByteArray()) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not send to the phone: ${e.message}")
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onDestroy() {
        sensors.unregisterListener(this)
        main.removeCallbacks(check)
        dropSensor()
        LiveHrv.show(null)
        wake?.let { if (it.isHeld) it.release() }
        rule = null
        super.onDestroy()
    }

    private fun notification() = run {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Heart rate during a practice", NotificationManager.IMPORTANCE_LOW))
        // These flags tell the open activity it was tapped, so it offers Reading and Breathing again.
        val tapped = Intent(this, WearMainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val open = PendingIntent.getActivity(this, 103, tapped, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(this, CHANNEL).setContentTitle("Breathing practice").setContentText(if (wantHrv) "Measuring HRV while you breathe" else "Showing your heart rate on the phone")
            .setSmallIcon(R.drawable.ic_ongoing_heart).setContentIntent(open).setOnlyAlertOnce(true).setOngoing(true)
        // The marker on the watch face, like a call. A running reading has its own, which names both.
        val practice = PracticeMirror.now.value
        if (wantHrv && practice != null && !PulseSensorService.isMeasuring180s) runCatching {
            val status = androidx.wear.ongoing.Status.Builder().addTemplate("Breathe #b#")
                .addPart("b", androidx.wear.ongoing.Status.TimerPart(android.os.SystemClock.elapsedRealtime() + PracticeMirror.leftSec(practice) * 1000L)).build()
            androidx.wear.ongoing.OngoingActivity.Builder(applicationContext, NOTE_ID, builder)
                .setStaticIcon(R.drawable.ic_ongoing_heart).setTouchIntent(open).setStatus(status).build().apply(applicationContext)
        }
        builder.build()
    }

    companion object {
        const val ACTION_START = "com.pulsehrv.app.LIVE_HEART_START"
        const val EXTRA_HRV = "hrv"
        private const val TICK_MS = 5_000L
        private const val TAG = "LiveHeart"
        private const val CHANNEL = "live_heart"
        private const val NOTE_ID = 7331
        /** The longest practice is 30 minutes; the sensor never stays awake beyond this. */
        private const val MAX_MS = 45 * 60_000L
    }
}
