package com.pulsehrv.app.mobile

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.random.Random

/**
 * A soft, low "ocean-like" background sound made on the phone (brown noise with a slow swell),
 * so no audio files are bundled. Plays quietly in a loop while switched on.
 */
class AmbientSound {
    private var track: AudioTrack? = null

    fun set(on: Boolean) {
        if (on && track == null) start() else if (!on) stop()
    }

    private fun start() {
        val rate = 22050
        val seconds = 8
        val n = rate * seconds
        val pcm = ShortArray(n)
        var last = 0.0
        val rnd = Random(7)
        for (i in 0 until n) {
            last = (last + 0.02 * (rnd.nextDouble() * 2 - 1)) / 1.02          // brown noise
            val swell = 0.6 + 0.4 * kotlin.math.sin(2 * Math.PI * i / n)      // one slow swell per loop
            pcm[i] = (last * 3.5 * swell * Short.MAX_VALUE * 0.5).toInt().coerceIn(-32767, 32767).toShort()
        }
        // Normalise so the sound is clearly audible but soft (peak about 60 % of full scale).
        val peak = pcm.maxOf { kotlin.math.abs(it.toInt()) }.coerceAtLeast(1)
        for (i in 0 until n) pcm[i] = (pcm[i] * 0.6 * Short.MAX_VALUE / peak).toInt().coerceIn(-32767, 32767).toShort()
        // Fade the loop seam so it doesn't click.
        val fade = rate / 4
        for (i in 0 until fade) {
            val f = i.toDouble() / fade
            pcm[i] = (pcm[i] * f).toInt().toShort(); pcm[n - 1 - i] = (pcm[n - 1 - i] * f).toInt().toShort()
        }
        track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(n * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build().apply {
                    write(pcm, 0, n)
                    setLoopPoints(0, n, -1)
                    setVolume(0.8f)
                    play()
                }
        }.getOrNull()
    }

    private fun stop() { track?.runCatching { stop(); release() }; track = null }
    fun release() = stop()
}
