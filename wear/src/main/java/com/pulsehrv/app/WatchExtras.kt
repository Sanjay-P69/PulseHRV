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
    data class Practice(val name: String, val endMs: Long, val paused: Boolean, val pausedLeftSec: Int)
    private val _now = MutableStateFlow<Practice?>(null)
    val now: StateFlow<Practice?> = _now

    /** "Name|endEpochMs|paused|leftSec"; an empty payload ends it. */
    fun received(payload: String) {
        val p = payload.split('|')
        _now.value = if (p.size < 4) null else Practice(p[0], p[1].toLongOrNull() ?: 0L, p[2] == "1", p[3].toIntOrNull() ?: 0)
    }
    fun ended() { _now.value = null }

    fun leftSec(p: Practice, nowMs: Long = System.currentTimeMillis()): Int = if (p.paused) p.pausedLeftSec else ((p.endMs - nowMs) / 1000).toInt().coerceAtLeast(0)

    fun send(context: Context, path: String) {
        val app = context.applicationContext
        runCatching { Wearable.getNodeClient(app).connectedNodes.addOnSuccessListener { ns -> ns.forEach { Wearable.getMessageClient(app).sendMessage(it.id, path, byteArrayOf()) } } }
    }
    const val PATH_STATE = "/pulse_practice_state"
    const val PATH_PAUSE = "/pulse_practice_pause"
    const val PATH_STOP = "/pulse_practice_stop"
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
