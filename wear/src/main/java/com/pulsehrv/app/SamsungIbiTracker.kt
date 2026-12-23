package com.pulsehrv.app

import android.content.Context
import android.util.Log
import com.samsung.android.service.health.tracking.ConnectionListener
import com.samsung.android.service.health.tracking.HealthTracker
import com.samsung.android.service.health.tracking.HealthTrackerException
import com.samsung.android.service.health.tracking.HealthTrackingService
import com.samsung.android.service.health.tracking.data.DataPoint
import com.samsung.android.service.health.tracking.data.HealthTrackerType
import com.samsung.android.service.health.tracking.data.PpgType
import com.samsung.android.service.health.tracking.data.ValueKey

/**
 * Collects beat-to-beat intervals from the Samsung Health Sensor SDK (continuous heart rate tracker).
 *
 * Only IBIs reported with ibiStatus == 0 are handed to [HrvEngine.addIbi]. Every other beat goes to
 * [HrvEngine.noteRejectedIbi], which keeps it out of the data but preserves the gap so that RMSSD
 * never bridges across a beat the sensor itself flagged as unreliable.
 */
class SamsungIbiTracker(
    private val context: Context,
    private val engine: HrvEngine
) {
    private val tag = "SamsungIbiTracker"

    private var service: HealthTrackingService? = null
    private var tracker: HealthTracker? = null

    @Volatile
    private var active = false

    @Volatile
    private var flushLatch: java.util.concurrent.CountDownLatch? = null

    private val connectionListener = object : ConnectionListener {
        override fun onConnectionSuccess() {
            val svc = service ?: return
            if (!active) return
            try {
                tracker = svc.getHealthTracker(HealthTrackerType.HEART_RATE_CONTINUOUS).also {
                    it.setEventListener(trackerListener)
                }
                Log.i(tag, "HEART_RATE_CONTINUOUS tracker attached")
            } catch (e: Exception) {
                Log.e(tag, "Could not attach HEART_RATE_CONTINUOUS tracker: ${e.message}")
            }
            // Raw green pulse signal, for our own beat finder (compared side by side with Samsung's beats)
            try {
                ppgTracker = svc.getHealthTracker(HealthTrackerType.PPG_CONTINUOUS, setOf(PpgType.GREEN)).also {
                    it.setEventListener(ppgListener)
                }
                Log.i(tag, "PPG_CONTINUOUS (green) tracker attached")
            } catch (e: Exception) {
                Log.w(tag, "Raw pulse signal not available: ${e.message}")
            }
        }

        override fun onConnectionEnded() {
            Log.i(tag, "Health tracking service connection ended")
        }

        override fun onConnectionFailed(e: HealthTrackerException) {
            Log.e(tag, "Health tracking service connection failed: code=${e.errorCode} msg=${e.message}")
        }
    }

    private val trackerListener = object : HealthTracker.TrackerEventListener {
        override fun onDataReceived(dataPoints: List<DataPoint>) {
            for (dp in dataPoints) {
                // With the screen off the SDK delivers batches that can reach back before this reading
                // started, and a later batch can repeat points already received. Both put extra,
                // out-of-place beats into the reading (seen: 265 s of beats in a 180 s reading,
                // which made it low quality). Keep each point once, and only from the reading itself.
                val ts = dp.timestamp
                if (!acceptPoint(ts)) continue
                val ibis: List<Int> = dp.getValue(ValueKey.HeartRateSet.IBI_LIST) ?: continue
                val statuses: List<Int> = dp.getValue(ValueKey.HeartRateSet.IBI_STATUS_LIST) ?: emptyList()
                for (i in ibis.indices) {
                    val ibi = ibis[i]
                    if (ibi <= 0) continue                    // no beat reported in this slot
                    val status = statuses.getOrNull(i)        // missing status is treated as not valid
                    if (status == 0) engine.addIbi(ibi) else engine.noteRejectedIbi()
                }
            }
        }

        override fun onFlushCompleted() {
            flushLatch?.countDown()
        }

        override fun onError(error: HealthTracker.TrackerError) {
            Log.e(tag, "Tracker error: $error")
        }
    }

    private var ppgTracker: HealthTracker? = null

    // Raw green pulse samples of the current reading (25 Hz x 180 s = 4500; capped well above that)
    private val ppgLock = Any()
    private var ppgTimes = LongArray(16_000)
    private var ppgValues = FloatArray(16_000)
    private var ppgCount = 0
    private var ppgLastMs = 0L

    private val ppgListener = object : HealthTracker.TrackerEventListener {
        override fun onDataReceived(dataPoints: List<DataPoint>) {
            synchronized(ppgLock) {
                for (dp in dataPoints) {
                    val ts = dp.timestamp
                    if (!accept(ts, acceptFromMs, ppgLastMs)) continue
                    val status: Int? = dp.getValue(ValueKey.PpgSet.GREEN_STATUS)
                    val v: Int = dp.getValue(ValueKey.PpgSet.PPG_GREEN) ?: continue
                    if (status != null && status != 0) continue
                    if (ppgCount >= ppgTimes.size) return
                    ppgTimes[ppgCount] = ts; ppgValues[ppgCount] = v.toFloat(); ppgCount++
                    ppgLastMs = ts
                }
            }
        }
        override fun onFlushCompleted() {}
        override fun onError(error: HealthTracker.TrackerError) { Log.w(tag, "PPG tracker error: $error") }
    }

    /** Our own beats from the raw pulse signal of this reading (empty if none). */
    fun ppgBeats(): List<RawIbi> {
        val (t, v) = synchronized(ppgLock) { ppgTimes.copyOf(ppgCount) to ppgValues.copyOf(ppgCount) }
        return runCatching { PpgBeatDetector.detect(t, v) }.getOrDefault(emptyList())
    }

    /**
     * Keeps this reading's raw pulse signal on the watch (files/ppg/<time>.csv, "ms,value" lines;
     * last 20 readings) so the beat finder can be checked and tuned. Never leaves the watch.
     */
    fun saveRawSignal(filesDir: java.io.File) {
        runCatching {
            val (t, v) = synchronized(ppgLock) { ppgTimes.copyOf(ppgCount) to ppgValues.copyOf(ppgCount) }
            if (t.isEmpty()) return
            val dir = java.io.File(filesDir, "ppg").apply { mkdirs() }
            java.io.File(dir, "${t.first()}.csv").bufferedWriter().use { w ->
                for (i in t.indices) { w.write("${t[i]},${v[i].toInt()}"); w.newLine() }
            }
            dir.listFiles()?.sortedBy { it.name }?.dropLast(20)?.forEach { it.delete() }
        }.onFailure { Log.w(tag, "Raw pulse signal not saved: ${it.message}") }
    }

    @Volatile private var acceptFromMs = 0L
    @Volatile private var lastPointMs = 0L

    /** Beats from data points stamped before [ms] are ignored (call when a reading starts). */
    fun acceptFrom(ms: Long) {
        acceptFromMs = ms; lastPointMs = 0L
        synchronized(ppgLock) { ppgCount = 0; ppgLastMs = 0L }
    }

    private fun acceptPoint(ts: Long): Boolean = Companion.accept(ts, acceptFromMs, lastPointMs).also { if (it) lastPointMs = ts }

    companion object {
        /** Pure rule, for tests: a point is used if it is not older than the start and newer than the last one. */
        fun accept(ts: Long, fromMs: Long, lastMs: Long): Boolean =
            // Timestamps that aren't wall-clock ms (unknown clock) are never dropped.
            ts < 1_000_000_000_000L || (ts >= fromMs && ts > lastMs)
    }

    @Synchronized
    fun start() {
        if (active) return
        active = true
        try {
            service = HealthTrackingService(connectionListener, context.applicationContext).also {
                it.connectService()
            }
        } catch (e: Exception) {
            active = false
            Log.e(tag, "Failed to start Health Sensor SDK: ${e.message}")
        }
    }

    /** Asks for what is batched, without waiting. */
    fun flush() { runCatching { tracker?.flush() } }

    /**
     * With the watch screen off, the SDK batches HEART_RATE_CONTINUOUS data instead of delivering it
     * live. Without a flush, a 180 s reading that starts with the screen on only received the first
     * ~10 s of beats. Call this before finalizing a session: it delivers everything still batched.
     * Blocks the caller for at most [timeoutMs].
     */
    fun flushAndWait(timeoutMs: Long = 3000L) {
        val t = tracker ?: return
        val latch = java.util.concurrent.CountDownLatch(1)
        flushLatch = latch
        try {
            t.flush()
            if (!latch.await(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                Log.w(tag, "Flush did not complete within $timeoutMs ms")
            }
        } catch (e: Exception) {
            Log.e(tag, "Flush failed: ${e.message}")
        } finally {
            flushLatch = null
        }
    }

    @Synchronized
    fun stop() {
        if (!active && service == null) return
        active = false
        try { tracker?.unsetEventListener() } catch (_: Exception) {}
        try { ppgTracker?.unsetEventListener() } catch (_: Exception) {}
        try { service?.disconnectService() } catch (_: Exception) {}
        tracker = null
        ppgTracker = null
        service = null
    }
}
