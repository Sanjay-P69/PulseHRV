package com.pulsehrv.app.mobile

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.google.android.gms.wearable.Wearable

/**
 * When a practice ends by itself: a soft bell and two light taps on the phone, and the same two taps on the
 * watch. Each can be turned off in Settings, Breathing. Not played when a practice is stopped early.
 */
object PracticeEndFeedback {
    private const val PREFS = "pranayama_prefs"
    const val KEY_BELL = "end_bell"
    const val KEY_TAPS = "end_taps"
    const val WATCH_PATH = "/pulse_practice_done"

    fun bellOn(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_BELL, true)
    fun tapsOn(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_TAPS, true)
    fun set(context: Context, key: String, on: Boolean) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(key, on).apply()

    fun play(context: Context) {
        val app = context.applicationContext
        if (bellOn(app)) runCatching {
            MediaPlayer.create(app, R.raw.practice_end_bell, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(), 0)
                ?.apply { setOnCompletionListener { it.release() }; start() }
        }
        if (tapsOn(app)) {
            taps(app)
            runCatching {
                Wearable.getNodeClient(app).connectedNodes.addOnSuccessListener { nodes -> nodes.forEach { Wearable.getMessageClient(app).sendMessage(it.id, WATCH_PATH, byteArrayOf()) } }
            }
        }
    }

    /** Two short, light taps. */
    fun taps(context: Context) {
        val v = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)
        v?.takeIf { it.hasVibrator() }?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 45, 140, 45), intArrayOf(0, 120, 0, 120), -1))
    }
}
