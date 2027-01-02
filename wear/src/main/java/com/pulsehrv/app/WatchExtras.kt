package com.pulsehrv.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Calendar

/** Two short, light taps: a practice on the phone has ended. */
object WatchTaps {
    fun play(context: Context, strong: Boolean = false) {
        val v = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)
        val amp = if (strong) 200 else 120
        v?.takeIf { it.hasVibrator() }?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 50, 140, 50), intArrayOf(0, amp, 0, amp), -1))
    }
}

/**
 * The practice running on the phone, as the watch knows it: name, when it ends, paused. Sent by the phone when it starts,
 * pauses or grows; cleared when it ends. Lets the watch show a reading and a practice side by side.
 */
object PracticeMirror {
    data class Practice(val name: String, val endMs: Long, val paused: Boolean, val pausedLeftSec: Int, val totalSec: Int = 0, val heardMs: Long = 0L)
    private val _now = MutableStateFlow<Practice?>(null)
    val now: StateFlow<Practice?> = _now

    /** "Name|endEpochMs|paused|leftSec|totalSec"; an empty payload ends it. */
    fun received(payload: String, nowMs: Long = System.currentTimeMillis()) {
        val p = payload.split('|')
        _now.value = if (p.size < 4) null else Practice(p[0], p[1].toLongOrNull() ?: 0L, p[2] == "1", p[3].toIntOrNull() ?: 0, p.getOrNull(4)?.toIntOrNull() ?: 0, nowMs)
    }

    private const val LATE_MS = 15_000L
    private const val PAUSED_MS = 30 * 60_000L

    /** True once the practice cannot still be running, so the phone's "ended" message was lost. */
    fun over(p: Practice, nowMs: Long): Boolean = if (p.paused) nowMs - p.heardMs > PAUSED_MS else nowMs > p.endMs + LATE_MS

    /** The practice running now; one whose time is over is forgotten here. */
    fun current(nowMs: Long = System.currentTimeMillis()): Practice? {
        _now.value?.let { if (over(it, nowMs)) ended() }
        return _now.value
    }
    fun ended() { _now.value = null; _phase.value = null; HrvLines.clear() }

    /** The part of the breath going on: its word, when it ends, and the line's height (0 empty, 1 full) before, during and after. */
    data class Phase(val word: String, val endMs: Long, val durationMs: Long, val before: Float, val from: Float, val to: Float, val after: Float)
    private val _phase = MutableStateFlow<Phase?>(null)
    val phase: StateFlow<Phase?> = _phase

    /** "Exhale|secondsLeft|seconds|before|from|to|after" */
    fun phaseReceived(payload: String, nowMs: Long = System.currentTimeMillis()) {
        val p = payload.split('|')
        val left = p.getOrNull(1)?.toDoubleOrNull() ?: return
        fun level(i: Int) = p.getOrNull(i)?.toFloatOrNull() ?: 0f
        val whole = p.getOrNull(2)?.toDoubleOrNull() ?: left
        _phase.value = Phase(p[0], nowMs + (left * 1000).toLong(), (whole * 1000).toLong(), level(3), level(4), level(5), level(6))
    }

    fun leftSec(p: Practice, nowMs: Long = System.currentTimeMillis()): Int = if (p.paused) p.pausedLeftSec else ((p.endMs - nowMs) / 1000).toInt().coerceAtLeast(0)

    fun send(context: Context, path: String) {
        val app = context.applicationContext
        runCatching { Wearable.getNodeClient(app).connectedNodes.addOnSuccessListener { ns -> ns.forEach { Wearable.getMessageClient(app).sendMessage(it.id, path, byteArrayOf()) } } }
    }
    const val PATH_STATE = "/pulse_practice_state"
    const val PATH_PHASE = "/pulse_practice_phase"
    const val PATH_PAUSE = "/pulse_practice_pause"
    const val PATH_STOP = "/pulse_practice_stop"
}

/**
 * The mark on the watch face, like a call, for a practice that measures no HRV (one that does has the heart-rate
 * service's, and a running reading has its own). Tapping it opens the practice with Pause.
 */
object PracticeMarker {
    private const val ID = 7332
    private const val CHANNEL = "live_heart"

    fun show(context: Context, p: PracticeMirror.Practice) {
        if (LiveHrv.now.value != null || PulseSensorService.isMeasuring180s) return cancel(context)
        runCatching {
            val app = context.applicationContext
            val manager = app.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Heart rate during a practice", NotificationManager.IMPORTANCE_LOW))
            val tapped = Intent(app, WearMainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val open = PendingIntent.getActivity(app, ID, tapped, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val left = PracticeMirror.leftSec(p)
            val builder = NotificationCompat.Builder(app, CHANNEL).setContentTitle(p.name).setContentText(if (p.paused) "Paused" else "Breathing practice")
                .setSmallIcon(R.drawable.ic_ongoing_heart).setContentIntent(open).setOnlyAlertOnce(true).setOngoing(true)
                // Goes away by itself if the phone's "ended" message is lost.
                .setTimeoutAfter(if (p.paused) 30 * 60_000L else (left + 60) * 1000L)
            val status = androidx.wear.ongoing.Status.Builder()
            if (p.paused) status.addTemplate("Paused") else status.addTemplate("Breathe #b#")
                .addPart("b", androidx.wear.ongoing.Status.TimerPart(android.os.SystemClock.elapsedRealtime() + left * 1000L))
            androidx.wear.ongoing.OngoingActivity.Builder(app, ID, builder)
                .setStaticIcon(R.drawable.ic_ongoing_heart).setTouchIntent(open).setStatus(status.build()).build().apply(app)
            manager.notify(ID, builder.build())
        }.onFailure { Log.w("PracticeMarker", "Could not show the marker: ${it.message}") }
    }

    fun cancel(context: Context) { context.getSystemService(NotificationManager::class.java)?.cancel(ID) }
}

/**
 * The evening battery check, set on the phone (Settings, Watch battery): at the chosen time, if the watch is below the
 * chosen level and not charging, it buzzes with a message and tells the phone. Without charging, the night and the
 * morning readings may be lost.
 */
object BatteryReminder {
    private const val PREFS = "pulse_prefs"
    private const val KEY = "battery_reminder" // "on|minuteOfDay|percent"
    private const val CHANNEL = "battery_reminder"
    private const val ID = 7301
    const val PATH_SET = "/set_battery_reminder"
    const val PATH_LOW = "/pulse_battery_low"

    data class Setting(val on: Boolean = true, val minute: Int = 21 * 60, val percent: Int = 40)

    fun read(context: Context): Setting = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)?.split('|')?.let {
        Setting(it.getOrNull(0) != "0", it.getOrNull(1)?.toIntOrNull() ?: 21 * 60, it.getOrNull(2)?.toIntOrNull() ?: 40)
    } ?: Setting()

    fun save(context: Context, payload: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, payload).apply()
        schedule(context)
    }

    fun schedule(context: Context) {
        val s = read(context)
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(context, ID, Intent(context, BatteryReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        am.cancel(pi)
        if (!s.on) return
        val at = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, s.minute / 60); set(Calendar.MINUTE, s.minute % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis
        // A few minutes late is fine; this needs no exact-alarm permission.
        am.setWindow(AlarmManager.RTC_WAKEUP, at, 5 * 60_000L, pi)
    }

    fun check(context: Context) {
        val s = read(context)
        val bm = context.getSystemService(BatteryManager::class.java) ?: return
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (!s.on || bm.isCharging || level < 0 || level >= s.percent) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Charge reminder", NotificationManager.IMPORTANCE_HIGH))
        nm.notify(ID, NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_ongoing_heart)
            .setContentTitle("Charge me tonight: $level%").setContentText("For the night and 7 am readings.")
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, ID, Intent(context, WearMainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build())
        WatchTaps.play(context, strong = true)
        val app = context.applicationContext
        runCatching { Wearable.getNodeClient(app).connectedNodes.addOnSuccessListener { ns -> ns.forEach { Wearable.getMessageClient(app).sendMessage(it.id, PATH_LOW, "$level".toByteArray()) } } }
        Log.i("BatteryReminder", "Below ${s.percent}%: $level%")
    }
}

class BatteryReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) { BatteryReminder.schedule(context); return }
        BatteryReminder.check(context)
        BatteryReminder.schedule(context) // tomorrow
    }
}
