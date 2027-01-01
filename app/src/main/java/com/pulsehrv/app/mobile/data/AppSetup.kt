package com.pulsehrv.app.mobile.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.android.gms.wearable.Wearable
import com.google.gson.Gson
import com.pulsehrv.app.mobile.MainActivity
import com.pulsehrv.app.mobile.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Which watch the user wears. Only watches whose sensor PulseHRV can read get the watch features. */
enum class WatchModel(val label: String, val detail: String, val supported: Boolean) {
    GALAXY("Samsung Galaxy Watch 4 to 8, Ultra, Classic, FE", "Full: beat-to-beat sensor. Automatic, night and morning readings.", true),
    OTHER("Another watch (Pixel, Garmin, Fitbit, Amazfit, Huawei…)", "PulseHRV can't read its sensor. Readings with the phone camera; watch screens are hidden.", false),
    NONE("No watch", "Readings with the phone camera. Watch screens are hidden.", false)
}

/** A workout app added by its Play Store link; [shares] = its workouts reach Health Connect. */
data class WorkoutApp(val pkg: String, val name: String, val shares: Boolean)

/** What the user set up: the first-start questions, the watch, the workout apps and the evening battery check. */
data class Setup(
    val firstStartDone: Boolean = false,
    val watch: WatchModel = WatchModel.GALAXY,
    /** False: no workout cards anywhere. */
    val workouts: Boolean = true,
    val fitify: Boolean = true,
    val apps: List<WorkoutApp> = emptyList(),
    val batteryOn: Boolean = true,
    val batteryMinute: Int = 21 * 60,
    val batteryPercent: Int = 40,
    /** The last low-battery word from the watch: level and when. Cleared when the watch charges. */
    val lowBattery: Int? = null,
    val lowBatteryAt: Long = 0L
) {
    val hasWatch: Boolean get() = watch.supported
}

/** Kept in the phone's preferences; one shared state for every screen. The battery check is sent to the watch. */
object AppSetup {
    private const val PREFS = "pulse_prefs"
    private const val KEY = "app_setup"
    private val gson = Gson()
    private val _state = MutableStateFlow<Setup?>(null)

    fun state(context: Context): StateFlow<Setup> {
        if (_state.value == null) _state.value = load(context)
        @Suppress("UNCHECKED_CAST") return _state as StateFlow<Setup>
    }

    fun current(context: Context): Setup = state(context).value

    /** After a restore. */
    fun reload(context: Context) { _state.value = load(context); sendBattery(context) }

    @Suppress("SENSELESS_COMPARISON")
    private fun load(context: Context): Setup {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val s = p.getString(KEY, null)?.let { runCatching { gson.fromJson(it, Setup::class.java) }.getOrNull() }
        // Someone who used PulseHRV before this question existed has a Galaxy Watch and has seen the app.
        val usedBefore = p.contains("hourly_interval_mode") || p.contains("auto_sync_enabled") || p.all.isNotEmpty()
        return s?.let { it.copy(watch = it.watch ?: WatchModel.GALAXY, apps = it.apps ?: emptyList()) } ?: Setup(firstStartDone = usedBefore)
    }

    fun update(context: Context, change: (Setup) -> Setup) {
        val before = current(context)
        val next = change(before)
        _state.value = next
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, gson.toJson(next)).apply()
        if (before.batteryOn != next.batteryOn || before.batteryMinute != next.batteryMinute || before.batteryPercent != next.batteryPercent) sendBattery(context, next)
    }

    fun sendBattery(context: Context, s: Setup = current(context)) {
        val app = context.applicationContext
        val payload = "${if (s.batteryOn && s.hasWatch) 1 else 0}|${s.batteryMinute}|${s.batteryPercent}".toByteArray()
        runCatching { Wearable.getNodeClient(app).connectedNodes.addOnSuccessListener { ns -> ns.forEach { Wearable.getMessageClient(app).sendMessage(it.id, "/set_battery_reminder", payload) } } }
    }

    /** The watch said it is low in the evening: a message on the phone, and a card on Today until it charges. */
    fun batteryLow(context: Context, level: Int) {
        update(context) { it.copy(lowBattery = level, lowBatteryAt = System.currentTimeMillis()) }
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Watch charge reminder", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(context, 7301, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            NotificationManagerCompat.from(context).notify(7301, NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Charge your watch: $level%")
                .setContentText("It may not last the night. Without it there are no night or 7 am readings tomorrow.")
                .setStyle(NotificationCompat.BigTextStyle().bigText("It may not last the night. Without it there are no night or 7 am readings tomorrow."))
                .setCategory(NotificationCompat.CATEGORY_REMINDER).setAutoCancel(true).setContentIntent(open).build())
        }
    }

    /** The watch is charging (or a new day began): the card goes. */
    fun batteryFine(context: Context) { if (current(context).lowBattery != null) update(context) { it.copy(lowBattery = null) } }

    private const val CHANNEL = "watch_battery"
}
