package com.pulsehrv.app.mobile

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.pulsehrv.app.mobile.pranayama.BreathPhase
import com.pulsehrv.app.mobile.pranayama.BreathPhaseType
import com.pulsehrv.app.mobile.pranayama.BreathTimeline
import com.pulsehrv.app.mobile.pranayama.SessionConfig
import com.pulsehrv.app.mobile.pranayama.SessionCues
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/** The live state of a breathing session. The screen draws it; the service moves it, so it keeps going with the screen off. */
data class BreathingRun(
    val config: SessionConfig,
    val phases: List<BreathPhase>,
    val elapsedSec: Double,
    val paused: Boolean = false,
    val muted: Boolean = false,
    val music: Boolean = false,
    val finished: Boolean = false,
    /** Cycles added with the Add cycle button. */
    val added: Int = 0,
    /** Stopped with Discard: nothing is saved. */
    val discarded: Boolean = false,
    /** Seconds left of the count before starting again after a phone call; 0 while breathing. */
    val restartIn: Double = 0.0
) {
    val totalSec: Double get() = phases.lastOrNull()?.endSec ?: 0.0
    val cycles: Int get() = BreathTimeline.cycles(phases)
    val phase: BreathPhase? get() = phases.getOrNull(BreathTimeline.indexAt(phases, elapsedSec.coerceAtLeast(0.0)))
}

object BreathingSession {
    const val LEAD_IN_SEC = 1.0 // Get ready already gave five seconds
    internal val state = MutableStateFlow<BreathingRun?>(null)
    val run: StateFlow<BreathingRun?> get() = state

    fun start(context: Context, config: SessionConfig) {
        val musicOn = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_MUSIC, true)
        state.value = BreathingRun(config, BreathTimeline.build(config), -LEAD_IN_SEC, music = musicOn)
        ContextCompat.startForegroundService(context, Intent(context, BreathingService::class.java))
    }
    /** The hand position of the practice that is running, so it is still there when the screen is opened again; null = none chosen. */
    @Volatile var mudraId: String? = null
    fun togglePause(context: Context) = send(context, BreathingService.ACTION_PAUSE)
    fun toggleMute() { state.value = state.value?.let { it.copy(muted = !it.muted) } }
    /** Music is on by default; the choice is remembered for the next session. Which piece plays is chosen in Settings. */
    fun toggleMusic(context: Context) {
        val r = state.value ?: return
        state.value = r.copy(music = !r.music)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_MUSIC, !r.music).apply()
    }

    /** "+ 1 set": the whole set once more, before the slow finish. */
    fun addSet() {
        val r = state.value ?: return
        if (!r.finished) state.value = r.copy(phases = BreathTimeline.addSet(r.phases, r.config.practice), added = r.added + 1)
    }

    /** Adds one cycle while the practice goes on; the time already done stays the same. */
    fun addCycle() {
        val r = state.value ?: return
        if (!r.finished) state.value = r.copy(phases = BreathTimeline.addCycle(r.phases, r.elapsedSec), added = r.added + 1)
    }
    /** Jumps to [sec] of the session (a part of Sudarshan Kriya). */
    fun goTo(sec: Double) { jump.value = sec }
    internal val jump = MutableStateFlow<Double?>(null)
    /** Ends without saving. */
    fun discard(context: Context) {
        state.value = state.value?.copy(discarded = true)
        stop(context)
    }
    private const val PREFS = "pranayama_prefs"
    private const val KEY_MUSIC = "ambient_sound"
    fun stop(context: Context) = send(context, BreathingService.ACTION_STOP)
    /** Forget a finished or stopped session once the summary has been shown. */
    fun clear() { state.value = null }

    private fun send(context: Context, action: String) {
        if (state.value == null) return
        context.startService(Intent(context, BreathingService::class.java).setAction(action))
    }
}

/**
 * Foreground service (media playback type, as for any guided-audio app) that keeps time, speaks the
 * phase words with the phone's own voice, plays a soft tone, and shows a small notification with
 * Pause and Stop. A second, quiet copy of the notification is bridged to the watch, because Android
 * never bridges an ongoing one.
 */
class BreathingService : Service(), TextToSpeech.OnInitListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var ticker: Job? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var tone: ToneGenerator? = null
    private var bell: android.media.SoundPool? = null
    private var bellId: Int? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val music by lazy { BreathingMusic(this) }
    private var baseRealtime = 0L      // realtime at which elapsed was 0 (moves forward while paused)
    private var pausedAt = 0L
    private var inCall = false
    private var pausedByCall = false
    private var restartFrom: Double? = null   // the in-breath to start again from, while counting down
    private val audio by lazy { getSystemService(AudioManager::class.java) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
        tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 35) }.getOrNull()
        bell = android.media.SoundPool.Builder().setMaxStreams(2).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build().also { bellId = it.load(this, com.pulsehrv.app.mobile.R.raw.breath_bell, 1) }
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            // The words are English; a clear Indian English voice if the phone has one.
            listOf(Locale("en", "IN"), Locale.UK, Locale.US).firstOrNull { (tts?.isLanguageAvailable(it) ?: -2) >= TextToSpeech.LANG_AVAILABLE }?.let { tts?.language = it }
            tts?.setSpeechRate(0.85f)
            tts?.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA) // follows the media volume, so silent mode doesn't mute it
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = music.duck(true)
                override fun onDone(id: String?) = music.duck(false)
                override fun onStop(id: String?, interrupted: Boolean) = music.duck(false)
                @Deprecated("Deprecated in Java") override fun onError(id: String?) = music.duck(false)
            })
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val run = BreathingSession.state.value
        if (run == null) { stopSelf(); return START_NOT_STICKY }
        ensureChannels()
        val n = buildNotification(run, forWatch = false)
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID_PHONE, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(ID_PHONE, n)
        when (intent?.action) {
            ACTION_PAUSE -> togglePause()
            ACTION_STOP -> finish()
            else -> if (ticker == null) begin(run)
        }
        return START_NOT_STICKY
    }

    private fun begin(run: BreathingRun) {
        inCall = false; pausedByCall = false; restartFrom = null
        baseRealtime = SystemClock.elapsedRealtime() + (BreathingSession.LEAD_IN_SEC * 1000).toLong()
        wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PulseHRV:breathing")
            .apply { acquire(((run.totalSec + 30 * 60) * 1000).toLong()) /* room for pauses and added cycles */ }
        ticker = scope.launch {
            var lastIdx = -1
            while (isActive) {
                checkCall()
                val r = BreathingSession.state.value ?: break
                if (r.music && !r.paused) { if (!music.playing) music.start() } else if (music.playing) music.stop()
                BreathingSession.jump.value?.let { to ->
                    BreathingSession.jump.value = null
                    if (!r.paused) { baseRealtime = SystemClock.elapsedRealtime() - (to * 1000).toLong(); lastIdx = -1; restartFrom = null }
                }
                if (!r.paused) {
                    val t = (SystemClock.elapsedRealtime() - baseRealtime) / 1000.0
                    val from = restartFrom
                    if (from != null && t < from) {
                        // Counting down again: the clock waits at the start of the in-breath.
                        BreathingSession.state.value = r.copy(elapsedSec = from, restartIn = from - t)
                        lastIdx = -1
                        delay(50); continue
                    }
                    restartFrom = null
                    BreathingSession.state.value = r.copy(elapsedSec = t, restartIn = 0.0)
                    if (t >= r.totalSec) { PracticeEndFeedback.play(this@BreathingService); finish(); break }
                    if (t >= 0) {
                        val idx = BreathTimeline.indexAt(r.phases, t)
                        if (idx != lastIdx) { lastIdx = idx; onPhase(r.phases[idx], r); sayPhase(r.phases, t) }
                    }
                }
                delay(50)
            }
        }
    }

    private fun onPhase(p: BreathPhase, run: BreathingRun) {
        if (!run.muted && SessionCues.isFast(p)) {
            // Too quick for words: a bell each way, higher going in and lower going out.
            val pitch = if (p.type == com.pulsehrv.app.mobile.pranayama.BreathPhaseType.INHALE) 1.26f else 1f
            bellId?.let { bell?.play(it, 0.8f, 0.8f, 1, 0, pitch) }
        } else if (!run.muted) {
            val words = SessionCues.voiceFor(p)
            tts?.setSpeechRate(if (p.durationSec < SessionCues.FULL_WORD_SEC) 1.2f else 0.85f)
            if (words != null && ttsReady) tts?.speak(words, TextToSpeech.QUEUE_FLUSH, null, "phase")
            else tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
        }
        notifyBoth(run)
    }

    /** This part of the breath for the watch screen: its word, the seconds left and the shape of the line. */
    private fun sayPhase(phases: List<BreathPhase>, atSec: Double) {
        val i = BreathTimeline.indexAt(phases, atSec.coerceAtLeast(0.0))
        val phase = phases.getOrNull(i) ?: return
        val say = com.pulsehrv.app.mobile.pranayama.WatchBreath.message(phases, i, (phase.endSec - atSec).coerceIn(0.0, phase.durationSec.toDouble()))?.toByteArray() ?: return
        val app = applicationContext
        runCatching { com.google.android.gms.wearable.Wearable.getNodeClient(app).connectedNodes.addOnSuccessListener { ns -> ns.forEach { com.google.android.gms.wearable.Wearable.getMessageClient(app).sendMessage(it.id, "/pulse_practice_phase", say) } } }
    }

    /**
     * An answered call (phone, or an app such as WhatsApp) stops the practice at once; when it ends, a short count and then
     * the in-breath of the same breath. A practice the user paused stays paused.
     */
    private fun checkCall() {
        val mode = audio?.mode ?: return
        val call = mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
        if (call == inCall) return
        inCall = call
        val r = BreathingSession.state.value ?: return
        if (call) { if (!r.paused) { togglePause(); pausedByCall = true } }
        else if (pausedByCall && r.paused) restartAfterCall(r)
    }

    private fun restartAfterCall(r: BreathingRun) {
        pausedByCall = false
        val from = BreathTimeline.breathStart(r.phases, r.elapsedSec)
        restartFrom = from
        baseRealtime = SystemClock.elapsedRealtime() + ((BreathTimeline.RESTART_SEC - from) * 1000).toLong()
        BreathingSession.state.value = r.copy(paused = false, elapsedSec = from, restartIn = BreathTimeline.RESTART_SEC)
        if (!r.muted && ttsReady) tts?.speak("Get ready", TextToSpeech.QUEUE_FLUSH, null, "phase")
        notifyBoth(BreathingSession.state.value!!)
    }

    private fun togglePause() {
        val r = BreathingSession.state.value ?: return
        pausedByCall = false
        if (r.paused) baseRealtime += SystemClock.elapsedRealtime() - pausedAt else pausedAt = SystemClock.elapsedRealtime()
        BreathingSession.state.value = r.copy(paused = !r.paused)
        tts?.stop()
        notifyBoth(BreathingSession.state.value!!)
        // The watch counts from the phone's clock; tell it where this breath is after the pause.
        if (r.paused) sayPhase(r.phases, r.elapsedSec)
    }

    private fun finish() {
        BreathingSession.state.value = BreathingSession.state.value?.copy(finished = true)
        stopEverything()
    }

    private fun stopEverything() {
        tellWatch(null)
        ticker?.cancel(); ticker = null
        tts?.stop()
        music.stop()
        NotificationManagerCompat.from(this).cancel(ID_WATCH)
        wakeLock?.takeIf { it.isHeld }?.release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopEverything()
        tts?.shutdown(); tone?.release(); bell?.release()
        scope.cancel()
        super.onDestroy()
    }

    private var watchSaid = ""

    /** Tells the watch the practice's end time, so it can show it beside a reading there. Only when it changes. */
    private fun tellWatch(run: BreathingRun?) {
        val say = if (run == null || run.finished) "" else {
            val left = (run.totalSec - run.elapsedSec.coerceAtLeast(0.0)).toInt()
            "${run.config.practice.name}|${System.currentTimeMillis() + left * 1000L}|${if (run.paused) 1 else 0}|$left|${run.totalSec.toInt()}"
        }
        // Small drift of the end time is not worth a message.
        if (say.isNotEmpty() && watchSaid.isNotEmpty() && say.substringBefore('|') == watchSaid.substringBefore('|') && say.split('|')[2] == watchSaid.split('|')[2] &&
            kotlin.math.abs((say.split('|')[1].toLongOrNull() ?: 0) - (watchSaid.split('|')[1].toLongOrNull() ?: 0)) < 3000) return
        if (say == watchSaid) return
        watchSaid = say
        val app = applicationContext
        runCatching { com.google.android.gms.wearable.Wearable.getNodeClient(app).connectedNodes.addOnSuccessListener { ns -> ns.forEach { com.google.android.gms.wearable.Wearable.getMessageClient(app).sendMessage(it.id, "/pulse_practice_state", say.toByteArray()) } } }
    }

    private fun notifyBoth(run: BreathingRun) {
        tellWatch(run)
        val nm = NotificationManagerCompat.from(this)
        if (!nm.areNotificationsEnabled()) return
        runCatching {
            nm.notify(ID_PHONE, buildNotification(run, forWatch = false))
            nm.notify(ID_WATCH, buildNotification(run, forWatch = true))
        }
    }

    private fun buildNotification(run: BreathingRun, forWatch: Boolean) =
        NotificationCompat.Builder(this, if (forWatch) CHANNEL_WATCH else CHANNEL_PHONE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(run.config.practice.name)
            .setContentText(statusText(run))
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setContentIntent(PendingIntent.getActivity(this, 301,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE))
            .addAction(0, if (run.paused) "Resume" else "Pause", action(ACTION_PAUSE, 302))
            .addAction(0, "Stop", action(ACTION_STOP, 303))
            .apply {
                if (forWatch) setOngoing(false).setLocalOnly(false).setGroup("breathing_watch")
                else setOngoing(true).setLocalOnly(true)
            }
            .build()

    private fun action(a: String, code: Int) =
        PendingIntent.getService(this, code, Intent(this, BreathingService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE)

    private fun statusText(run: BreathingRun): String {
        if (run.paused) return "Paused"
        if (run.elapsedSec < 0 || run.restartIn > 0) return "Get ready"
        val p = run.phase ?: return ""
        val left = (run.totalSec - run.elapsedSec).coerceAtLeast(0.0).toInt()
        return "${p.type.label} · breath ${p.cycle} of ${run.cycles} · %d:%02d left".format(left / 60, left % 60)
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_PHONE, "Breathing session", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CHANNEL_WATCH, "Breathing session on watch", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { setSound(null, null); enableVibration(false) })
    }

    companion object {
        const val ACTION_PAUSE = "com.pulsehrv.breathing.PAUSE"
        const val ACTION_STOP = "com.pulsehrv.breathing.STOP"
        private const val CHANNEL_PHONE = "breathing_session"
        private const val CHANNEL_WATCH = "breathing_watch"
        private const val ID_PHONE = 4101
        private const val ID_WATCH = 4102
    }
}
