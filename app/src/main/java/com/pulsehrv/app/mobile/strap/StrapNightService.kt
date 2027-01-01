package com.pulsehrv.app.mobile.strap

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.pulsehrv.app.mobile.MainActivity
import com.pulsehrv.app.mobile.R
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull

private const val CHANNEL = "strap_night"

private fun channel(c: Context) = c.getSystemService(NotificationManager::class.java)
    .createNotificationChannel(NotificationChannel(CHANNEL, "Night recording", NotificationManager.IMPORTANCE_LOW))

private fun openApp(c: Context) = PendingIntent.getActivity(c, 4712, Intent(c, MainActivity::class.java)
    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)

/** Records the strap through the night with the screen off. */
class StrapNightService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var link: StrapLink? = null
    private var wake: PowerManager.WakeLock? = null
    private val beats = BeatCollector()
    private var start = 0L
    private var log = NightLog(0L)
    private var ended: String? = null
    /** Set when the strap was taken off: the recording then ends at its last beat, not an hour later. */
    private var offAt: Long? = null
    @Volatile private var lastBeat = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { ended = "You stopped it."; stopSelf(); return START_NOT_STICKY }
        channel(this)
        val address = savedStrap(this)
        val ok = runCatching {
            channel(this)
            ServiceCompat.startForeground(this, ID, notice("Waiting for the strap…"),
                if (android.os.Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0)
        }.isSuccess
        // No intent: Android closed the recording and is starting it again.
        if (!ok || address == null || intent == null && !NightPlan.nightHours(System.currentTimeMillis())) { stopSelf(); return START_NOT_STICKY }
        if (start == 0L) begin(address)
        return START_STICKY
    }

    private fun notice(text: String): Notification = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle("Night recording").setContentText(text).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(openApp(this))
        .addAction(0, "Stop", PendingIntent.getService(this, 4713, Intent(this, StrapNightService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)).build()

    private fun begin(address: String) {
        start = System.currentTimeMillis()
        log = NightLog(start)
        running.value = true
        wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PulseHRV:night").apply { acquire(14 * 3_600_000L) }
        val strap = StrapLink(applicationContext) { p ->
            val now = System.currentTimeMillis()
            synchronized(beats) {
                beats.add(p, now)
                log.packet(now, p.contact, p.rrMs.isNotEmpty())
            }
            if (p.contact && p.rrMs.isNotEmpty()) lastBeat = now
        }.also { it.connect(address) }
        link = strap
        StrapDiary.note(this, "Night recording started")
        // The strap keeps its own copy of the night, so a lost phone link loses nothing.
        scope.launch { StrapHub.recording.filterNotNull().collect { StrapMemory.startRecording(applicationContext, notBefore = start - 3_600_000L, night = true) } }
        scope.launch { strap.state.collect { s -> synchronized(beats) { log.link(s == StrapLink.State.CONNECTED) } } }
        scope.launch {
            var ticks = 0
            var warned = false
            while (isActive) {
                delay(30_000)
                ticks++
                if (ticks % 2 == 0) withContext(Dispatchers.IO) { save() }
                strap.revive()
                val now = System.currentTimeMillis()
                if (!warned && NightPlan.silentStart(start, lastBeat, now)) { warned = true; warn() }
                if (lastBeat > 0L) getSystemService(NotificationManager::class.java).cancel(ALERT_ID)
                getSystemService(NotificationManager::class.java).notify(ID, notice(if (now - lastBeat < 60_000) "Recording. Put the phone on charge nearby." else "No signal from the strap."))
                if (NightPlan.over(start, lastBeat, now)) {
                    val off = lastBeat > 0L && now - lastBeat > NightPlan.OFF_MS
                    offAt = lastBeat.takeIf { off }
                    ended = if (off) "Ended after an hour with no heartbeat." else "Ended at 10 am."
                    if (lastBeat == 0L && !StrapBeats.nightSince(this@StrapNightService, start - 12 * 3_600_000L)) getSystemService(NotificationManager::class.java).notify(4715, NotificationCompat.Builder(this@StrapNightService, CHANNEL)
                        .setSmallIcon(R.mipmap.ic_launcher).setContentTitle("No strap found").setContentText("Last night was not recorded from the strap.")
                        .setContentIntent(openApp(this@StrapNightService)).setAutoCancel(true).build())
                    stopSelf(); break
                }
            }
        }
    }

    private fun warn() {
        StrapDiary.note(this, "Ten minutes with no heartbeat: told you")
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(ALERT, "Strap not heard", NotificationManager.IMPORTANCE_HIGH))
        manager.notify(ALERT_ID, NotificationCompat.Builder(this, ALERT).setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("No heartbeat from the strap").setContentText("Wet its pads, wear it snugly and keep Bluetooth on.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Wet its pads, wear it snugly and keep Bluetooth on."))
            .setContentIntent(openApp(this)).setAutoCancel(true).build())
    }

    private fun save() {
        val now = System.currentTimeMillis()
        val (all, at, breaks) = synchronized(beats) { Triple(beats.all(), beats.seconds(start), log.breaks(offAt ?: now)) }
        StrapBeats.save(applicationContext, start, "Night", all, at, breaks, ended, offAt ?: now)
    }

    override fun onDestroy() {
        if (ended == null) ended = "Stopped."
        if (start != 0L) {
            save()
            StrapDiary.note(this, "Night recording ended. $ended")
            if (StrapMemory.nightPending(this)) StrapMemory.collect(applicationContext)
        }
        running.value = false
        getSystemService(NotificationManager::class.java).cancel(ALERT_ID)
        scope.cancel()
        link?.close()
        wake?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    companion object {
        private const val ID = 4714
        private const val ALERT = "strap_silent"
        private const val ALERT_ID = 4717
        private const val ACTION_STOP = "stop"
        private val running = MutableStateFlow(false)
        val on = running.asStateFlow()

        fun start(context: Context) = ContextCompat.startForegroundService(context, Intent(context, StrapNightService::class.java))
        fun stop(context: Context) { context.startService(Intent(context, StrapNightService::class.java).setAction(ACTION_STOP)) }
    }
}

/** The 10 pm alarm; also sets it again after a restart or an update. */
class StrapNightReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_NIGHT && NightAlarm.isOn(context)) {
            if (runCatching { StrapNightService.start(context) }.isFailure) runCatching {
                channel(context)
                val text = "Tap, then start it from Settings, Watch and strap, Polar data." + if (NightAlarm.exactAllowed(context)) "" else " There, also tap Allow it to start on time."
                context.getSystemService(NotificationManager::class.java).notify(4715, NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.mipmap.ic_launcher).setContentTitle("Night recording did not start")
                    .setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(openApp(context)).setAutoCancel(true).build())
            }
        }
        NightAlarm.arm(context)
    }

    companion object { const val ACTION_NIGHT = "com.pulsehrv.app.STRAP_NIGHT" }
}

/** Whether tonight starts by itself. Without the permission Android may start it late, or refuse it. */
enum class NightStart { OFF, ON_TIME, NEEDS_PERMISSION }

/** Whether the night is recorded by itself, and the alarm that does it. */
object NightAlarm {
    private const val KEY = "strap_night_auto"
    private fun prefs(c: Context) = c.getSharedPreferences("pulse_prefs", 0)
    /** On by default once a strap is set up (the owner asked for it). */
    fun isOn(c: Context) = prefs(c).getBoolean(KEY, true) && savedStrap(c) != null && System.currentTimeMillis() < until(c)

    /** A two-week trial (owner, 27 Dec 2026), counted from the first time it is armed; switching it on after that keeps it on. */
    fun until(c: Context): Long = prefs(c).getLong(UNTIL, 0L).takeIf { it > 0L }
        ?: (System.currentTimeMillis() + TRIAL_MS).also { if (savedStrap(c) != null) prefs(c).edit().putLong(UNTIL, it).apply() }
    fun trialOver(c: Context) = savedStrap(c) != null && System.currentTimeMillis() >= until(c)
    private const val UNTIL = "strap_night_until"
    private const val TRIAL_MS = 14 * 86_400_000L
    fun exactAllowed(c: Context) = android.os.Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    fun state(c: Context): NightStart = if (!isOn(c)) NightStart.OFF else if (exactAllowed(c)) NightStart.ON_TIME else NightStart.NEEDS_PERMISSION

    fun set(c: Context, on: Boolean) {
        val edit = prefs(c).edit().putBoolean(KEY, on)
        if (on && trialOver(c)) edit.putLong(UNTIL, Long.MAX_VALUE)
        edit.apply()
        arm(c)
    }

    /** Opened after 10 pm and before 1 am with nothing recorded yet tonight: a missed start is made up. */
    fun catchUp(c: Context) {
        val now = System.currentTimeMillis()
        if (!isOn(c) || StrapNightService.on.value || !NightPlan.shouldHaveStarted(now)) return
        if (StrapBeats.nightSince(c, NightPlan.nextStart(now) - 86_400_000L)) return
        runCatching { StrapNightService.start(c) }
    }

    fun arm(c: Context) {
        val alarms = c.getSystemService(AlarmManager::class.java) ?: return
        val due = PendingIntent.getBroadcast(c, 4716, Intent(c, StrapNightReceiver::class.java).setAction(StrapNightReceiver.ACTION_NIGHT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (!isOn(c)) { alarms.cancel(due); return }
        val at = NightPlan.nextStart(System.currentTimeMillis())
        runCatching {
            if (exactAllowed(c)) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, due)
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, due)
        }
    }
}
