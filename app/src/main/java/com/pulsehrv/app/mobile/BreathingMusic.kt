package com.pulsehrv.app.mobile

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.annotation.RawRes
import kotlin.concurrent.thread

/** The four pieces for breathing practice, made for PulseHRV. Each repeats from 1 s to 65 s, where the seam can't be heard. */
enum class BreathingTune(val key: String, val label: String, val about: String, @RawRes val res: Int) {
    OCEAN("ocean", "Ocean waves", "Gentle waves with a quiet, low tone", R.raw.breathing_ocean_waves),
    RIVER("river", "River", "A real river, flowing steadily", R.raw.breathing_river),
    STREAM("stream", "Small stream", "A real stream over small stones", R.raw.breathing_stream),
    RAIN("rain", "Soft rain", "Light rain, even and quiet", R.raw.breathing_rain),
    LAKE("lake", "Lake shore", "Small waves lapping on the shore", R.raw.breathing_lake),
    WATERFALL("waterfall", "Distant waterfall", "A soft, steady rush far away", R.raw.breathing_waterfall),
    CHORDS("chords", "Soft chords", "Slow, warm notes with a light bell", R.raw.breathing_soft_chords),
    TANPURA("tanpura", "Tanpura", "Steady Indian drone", R.raw.breathing_tanpura),
    BOWLS("bowls", "Singing bowls", "Deep bowls that fade slowly", R.raw.breathing_singing_bowls);

    companion object {
        private const val PREFS = "pranayama_prefs"
        private const val KEY = "breathing_tune"
        fun isWater(t: BreathingTune) = t.ordinal < 6
        fun chosen(context: Context): BreathingTune =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null).let { k -> entries.firstOrNull { it.key == k } ?: OCEAN }
        fun choose(context: Context, tune: BreathingTune) =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, tune.key).apply()
    }
}

/**
 * Plays one tune in an endless loop, with slow fades. The file is decoded on a background thread straight
 * into the speaker stream; jumping back 64 s inside the decoded sound keeps the loop free of gaps.
 */
class BreathingMusic(context: Context) {
    private val app = context.applicationContext
    private var player: Player? = null

    val playing: Boolean get() = player != null

    fun start(tune: BreathingTune = BreathingTune.chosen(app)) {
        if (player?.tune == tune) { player?.target = 1f; return }
        player?.finish()
        player = Player(app, tune)
    }

    /** Fades out and stops. */
    fun stop() { player?.finish(); player = null }

    /** Quieter while the voice speaks, then back. */
    fun duck(on: Boolean) { player?.target = if (on) DUCKED else 1f }

    private class Player(context: Context, val tune: BreathingTune) {
        @Volatile var target = 1f
        @Volatile private var ending = false
        fun finish() { ending = true; target = 0f }

        init { thread(name = "breathing-music", isDaemon = true) { runCatching { play(context) }.onFailure { android.util.Log.w("BreathingMusic", "Music stopped: ${it.javaClass.simpleName}") } } }

        private fun play(context: Context) {
            val extractor = MediaExtractor()
            context.resources.openRawResourceFd(tune.res).use { extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            extractor.selectTrack(0)
            val format = extractor.getTrackFormat(0)
            val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            var track: AudioTrack? = null
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                val rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                track = newTrack(rate, channels)
                track.play()
                val loopStart = rate * LOOP_START_SEC * channels
                val loopEnd = rate * LOOP_END_SEC * channels
                var pcm = ShortArray(loopEnd)
                var have = 0
                var gain = 0f
                // About 1.2 s from silence to full, so nothing starts or stops abruptly; ducking uses the same slope.
                val step = 1f / (rate * FADE_SEC)
                val chunk = ShortArray(CHUNK * channels)
                var at = loopStart
                var inputDone = false; var decoded = false
                val info = MediaCodec.BufferInfo()
                while (true) {
                    // Keep decoding a little ahead of the speaker until the whole loop is in memory.
                    while (!decoded && have < minOf(at + rate * channels, loopEnd)) {
                        if (!inputDone) codec.dequeueInputBuffer(5_000).takeIf { it >= 0 }?.let { i ->
                            val n = extractor.readSampleData(codec.getInputBuffer(i)!!, 0)
                            if (n < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
                            else { codec.queueInputBuffer(i, 0, n, extractor.sampleTime, 0); extractor.advance() }
                        }
                        val o = codec.dequeueOutputBuffer(info, 5_000)
                        if (o >= 0) {
                            val buf = codec.getOutputBuffer(o)!!.order(java.nio.ByteOrder.nativeOrder()).asShortBuffer()
                            val n = minOf(info.size / 2, loopEnd - have)
                            if (n > 0) { buf.get(pcm, have, n); have += n }
                            codec.releaseOutputBuffer(o, false)
                            if (have >= loopEnd || info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) decoded = true
                        }
                        if (ending) return
                    }
                    if (decoded && have < loopEnd) { pcm = pcm.copyOf(have.coerceAtLeast(loopStart + chunk.size)); }
                    val end = if (decoded) minOf(have, loopEnd) else have
                    var i = 0
                    while (i < chunk.size) {
                        if (at >= end) at = loopStart
                        gain = if (gain < target) minOf(target, gain + step) else maxOf(target, gain - step)
                        for (c in 0 until channels) chunk[i++] = (pcm[at++] * gain * VOLUME).toInt().toShort()
                    }
                    if (track.write(chunk, 0, chunk.size) < 0) return
                    if (ending && gain <= 0.001f) return
                }
            } finally {
                runCatching { track?.stop() }; track?.release()
                runCatching { codec.stop() }; codec.release(); extractor.release()
            }
        }

        private fun newTrack(rate: Int, channels: Int): AudioTrack {
            val mask = if (channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
            val size = AudioTrack.getMinBufferSize(rate, mask, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(CHUNK * 2 * channels) * 2
            return AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(mask).build())
                .setBufferSizeInBytes(size).setTransferMode(AudioTrack.MODE_STREAM).build()
        }
    }

    private companion object {
        const val LOOP_START_SEC = 1
        const val LOOP_END_SEC = 65
        const val FADE_SEC = 1.2f
        const val CHUNK = 2048
        const val DUCKED = 0.4f
        const val VOLUME = 0.9f
    }
}
