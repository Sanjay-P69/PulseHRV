package com.pulsehrv.app.mobile.strap

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MainActivity
import com.pulsehrv.app.mobile.R
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the exercise screen shows. */
data class ExerciseRun(
    val running: Boolean = false,
    val seconds: Int = 0,
    val bpm: Int? = null,
    /** Seconds left of the quiet minute after finishing; null while exercising. */
    val cooling: Int? = null,
    /** The saved recording, once it is over. */
    val done: StrapExercise? = null,
    /** Finished, but too little was received to keep. */
    val nothing: Boolean = false
)

/** Records heart rate from the strap with the phone in the pocket and the screen off. */
class StrapExerciseService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var link: StrapLink? = null
    private var wake: PowerManager.WakeLock? = null
    private var job: Job? = null
    private val samples = ArrayList<List<Int>>()
    private var start = 0L
    private val beats = BeatCollector()
    private var endedAt = 0L
    @Volatile private var bpm: Int? = null
    @Volatile private var bpmAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_FINISH -> if (start == 0L) stopSelf() else if (endedAt == 0L) {
                endedAt = System.currentTimeMillis()
                finishedFlag(true)
                state.value = state.value.copy(cooling = COOL_SEC)
            }
            ACTION_SKIP -> if (start == 0L) stopSelf() else if (endedAt != 0L) complete()
            else -> {
                val address = intent?.getStringExtra(EXTRA_ADDRESS)
                // A start handed back after Finish was pressed must not begin a new recording.
                val stale = flags and START_FLAG_REDELIVERY != 0 && getSharedPreferences("pulse_prefs", 0).getBoolean(FINISHED, false)
                if (address == null || !goForeground() || stale) stopSelf() else {
                    finishedFlag(false)
                    if (start == 0L) begin(address)
                    // Started again with the same strap if Android closes it.
                    return START_REDELIVER_INTENT
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun finishedFlag(on: Boolean) = getSharedPreferences("pulse_prefs", 0).edit().putBoolean(FINISHED, on).apply()

    private fun goForeground(): Boolean = runCatching {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Exercise recording", NotificationManager.IMPORTANCE_LOW))
        ServiceCompat.startForeground(this, ID, notice("Connecting to the strap…"),
            if (android.os.Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0)
    }.isSuccess

    private fun notice(text: String): Notification = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.mipmap.ic_launcher).setContentTitle("Recording exercise").setContentText(text).setOngoing(true).setOnlyAlertOnce(true)
        .setContentIntent(PendingIntent.getActivity(this, ID, Intent(this, MainActivity::class.java).putExtra(EXTRA_OPEN, true)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()

    private fun begin(address: String) {
        start = System.currentTimeMillis()
        state.value = ExerciseRun(running = true)
        wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PulseHRV:strap").apply { acquire(MAX_MS) }
        val strap = StrapLink(applicationContext) { p ->
            if (p.contact && p.bpm > 0) { bpm = p.bpm; bpmAt = System.currentTimeMillis() }
            synchronized(beats) { beats.add(p, System.currentTimeMillis(), keep = endedAt == 0L) }
        }.also { it.connect(address) }
        link = strap
        job = scope.launch {
            var ticks = 0
            while (isActive) {
                delay(1000)
                val now = System.currentTimeMillis()
                val fresh = bpm?.takeIf { now - bpmAt < 5_000 }
                val seconds = ((now - start) / 1000).toInt()
                if (fresh != null) samples.add(listOf(seconds, fresh))
                val cooling = if (endedAt == 0L) null else (COOL_SEC - (now - endedAt) / 1000).toInt()
                state.value = ExerciseRun(true, seconds, fresh, cooling?.coerceAtLeast(0))
                ticks++
                if (ticks % 30 == 0) part(null)?.let { p -> withContext(Dispatchers.IO) { StrapExercises.save(applicationContext, p); saveBeats() } }
                if (ticks % 5 == 0) strap.revive()
                if (ticks % 5 == 0) getSystemService(NotificationManager::class.java)
                    .notify(ID, notice(fresh?.let { "$it bpm" } ?: "Waiting for the strap"))
                if ((cooling != null && cooling <= 0) || now - start > MAX_MS || now - maxOf(bpmAt, start) > SILENT_MS) { complete(); break }
            }
        }
    }

    /** What has been recorded so far; the quiet minute is not part of the exercise. */
    private fun part(recovery: Int?): StrapExercise? {
        val until = if (endedAt != 0L) endedAt else System.currentTimeMillis()
        val kept = samples.filter { start + it[0] * 1000L <= until }
        return if (kept.size < 30) null else StrapExercise(start, start + kept.last()[0] * 1000L, kept, recovery)
    }

    private fun saveBeats() {
        val (all, at) = synchronized(beats) { beats.all() to beats.seconds(start) }
        StrapBeats.save(applicationContext, start, "Exercise", all, at)
    }

    private fun save(recovery: Int?): StrapExercise? {
        saveBeats()
        return part(recovery)?.also { StrapExercises.save(applicationContext, it) }
    }

    private fun complete() {
        job?.cancel()
        // The drop: heart rate on finishing less the rate a minute later; only when the minute was sat through.
        val recovery = if (endedAt == 0L) null else {
            fun near(sec: Long) = samples.filter { kotlin.math.abs(it[0] - sec) <= 5 }.map { it[1] }.average().takeIf { !it.isNaN() }
            val at = (endedAt - start) / 1000
            val a = near(at); val b = near(at + COOL_SEC)
            if (a == null || b == null) null else (a - b).toInt()
        }
        val saved = save(recovery)
        state.value = ExerciseRun(done = saved, nothing = saved == null)
        HealthConnectRepository.showStrapWorkouts(applicationContext)
        stopSelf()
    }

    override fun onDestroy() {
        if (state.value.running) { save(null); state.value = ExerciseRun() }
        scope.cancel()
        link?.close()
        wake?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "strap_exercise"
        private const val ID = 4711
        private const val ACTION_FINISH = "finish"
        private const val ACTION_SKIP = "skip"
        const val EXTRA_OPEN = "open_strap_exercise"
        /** Set when the recording's notification is tapped. */
        val open = MutableStateFlow(false)
        private const val SILENT_MS = 5 * 60_000L
        private const val EXTRA_ADDRESS = "address"
        const val COOL_SEC = 60
        private const val FINISHED = "strap_exercise_finished"
        private const val MAX_MS = 4 * 3_600_000L

        private val state = MutableStateFlow(ExerciseRun())
        val run = state.asStateFlow()

        fun start(context: Context, address: String) = ContextCompat.startForegroundService(context,
            Intent(context, StrapExerciseService::class.java).putExtra(EXTRA_ADDRESS, address))
        /** Ends the exercise and starts the quiet minute. */
        fun finish(context: Context) { context.startService(Intent(context, StrapExerciseService::class.java).setAction(ACTION_FINISH)) }
        fun skip(context: Context) { context.startService(Intent(context, StrapExerciseService::class.java).setAction(ACTION_SKIP)) }
        fun clear() { if (!state.value.running) state.value = ExerciseRun() }
    }
}
