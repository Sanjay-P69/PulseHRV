package com.pulsehrv.app.mobile.strap

import android.content.Context
import com.polar.sdk.api.PolarBleApi
import com.polar.sdk.api.PolarH10OfflineExerciseApi.RecordingInterval
import com.polar.sdk.api.PolarH10OfflineExerciseApi.SampleType
import com.polar.sdk.api.model.PolarExerciseEntry
import com.pulsehrv.app.RawIbi
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import java.io.File
import java.util.Calendar

/**
 * Recording inside the H10's own memory, through Polar's BLE SDK (© Polar Electro Oy, under the Polar SDK licence).
 * The strap keeps every beat interval itself, so a lost or closed phone link loses nothing. It holds one recording.
 * A recording another app made is never touched, and ours is removed only after its beats are written to the phone.
 */
object StrapMemory {
    /** Our recordings carry this and the second they were started. */
    private const val MARK = "PHRV"
    private const val CONNECT_MS = 40_000L
    private const val WORK_MS = 10 * 60_000L
    private const val SINCE = "strap_memory_since"

    data class State(val busy: Boolean = false, val says: String = "")

    private val _state = MutableStateFlow(State())
    val state = _state.asStateFlow()
    /** Not tied to a screen: leaving the page must not cut a download in half. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun idFor(start: Long) = "$MARK${start / 1000}"
    fun startOf(id: String): Long? = id.trim('/').split('/').firstNotNullOfOrNull { part ->
        part.takeIf { it.startsWith(MARK) }?.removePrefix(MARK)?.takeWhile(Char::isDigit)?.toLongOrNull()?.times(1000)
    }

    /** Beat intervals from the strap as numbered beats and the second each one ended. */
    fun beats(rrMs: List<Int>): Pair<List<RawIbi>, List<Int>> {
        var ms = 0L
        return rrMs.mapIndexed { i, v -> RawIbi(i, v) } to rrMs.map { ms += it; (ms / 1000).toInt() }
    }

    /** Two hours or more begun in the evening or at night is a night; anything else stands on its own. */
    fun kindFor(start: Long, end: Long): String {
        val hour = Calendar.getInstance().apply { timeInMillis = start }.get(Calendar.HOUR_OF_DAY)
        return if (end - start >= 2 * 3_600_000L && (hour >= 20 || hour < 4)) "Night" else "Memory"
    }

    /** When our recording in the strap was started, as far as the phone knows; 0 when there is none. */
    fun since(context: Context): Long = context.getSharedPreferences("pulse_prefs", 0).getLong(SINCE, 0L)
    private fun since(context: Context, at: Long) = context.getSharedPreferences("pulse_prefs", 0).edit().putLong(SINCE, at).apply()

    /** A recording of ours begun before [notBefore] is stopped, collected and replaced; [night] marks the night's backup. */
    fun startRecording(context: Context, notBefore: Long = 0L, night: Boolean = false) = run(context.applicationContext) { api, strap, app ->
        val status = api.requestRecordingStatus(strap)
        if (status.ongoing) {
            val ours = startOf(status.entryId) ?: return@run "Another app is recording in the strap. Stop it there first."
            if (ours >= notBefore) {
                since(app, ours)
                if (night) nightBackup(app, true)
                return@run "The strap is already recording."
            }
            api.stopRecording(strap)
        }
        val kept = api.listExercises(strap).toList()
        if (kept.any { startOf(it.path) == null }) return@run "The strap holds another app's recording. Collect it in that app first."
        // Ours, not yet collected: saved before anything new is started.
        kept.forEach { collectOne(app, api, strap, it) ?: return@run "An earlier recording is still in the strap, so nothing new was started. Press Stop and collect." }
        val at = System.currentTimeMillis()
        api.startRecording(strap, idFor(at), RecordingInterval.INTERVAL_1S, SampleType.RR)
        if (!api.requestRecordingStatus(strap).ongoing) return@run "The strap did not start recording."
        since(app, at)
        nightBackup(app, night)
        "Recording in the strap. You can leave the phone behind."
    }

    private const val NIGHT = "strap_memory_night"
    fun nightPending(context: Context) = since(context) > 0L && context.getSharedPreferences("pulse_prefs", 0).getBoolean(NIGHT, false)
    private fun nightBackup(context: Context, on: Boolean) = context.getSharedPreferences("pulse_prefs", 0).edit().putBoolean(NIGHT, on).apply()

    /** A night's backup is brought over by itself once it is morning; one started by hand waits for its button. Pure. */
    fun due(since: Long, now: Long): Boolean = since > 0L && now - since > 3 * 3_600_000L &&
        Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY) in NightPlan.WAKE_HOUR until NightPlan.START_HOUR

    fun collectIfDue(context: Context) {
        // Never while the night is still being recorded: that would end the backup early.
        if (!StrapNightService.on.value && nightPending(context) && due(since(context), System.currentTimeMillis())) collect(context)
    }

    /** Stops our recording and brings it to the phone. */
    fun collect(context: Context) = run(context.applicationContext) { api, strap, app ->
        val status = api.requestRecordingStatus(strap)
        if (status.ongoing) {
            if (startOf(status.entryId) == null) return@run "The recording in the strap belongs to another app."
            api.stopRecording(strap)
        }
        val ours = api.listExercises(strap).toList().filter { startOf(it.path) != null }
        if (ours.isEmpty()) { since(app, 0L); return@run "The strap holds no recording of ours." }
        val counts = ours.map { collectOne(app, api, strap, it) ?: return@run "No beats could be read. The recording is still in the strap; try again." }
        since(app, 0L)
        "Collected ${counts.sum()} beats from the strap."
    }

    /** Beats written to the phone; null when nothing was, and the recording then stays in the strap. */
    private suspend fun collectOne(context: Context, api: PolarBleApi, strap: String, entry: PolarExerciseEntry): Int? {
        val start = startOf(entry.path) ?: return null
        val rr = api.fetchExercise(strap, entry).hrSamples
        if (rr.isEmpty()) return null
        withContext(Dispatchers.IO) {
            // Every interval as it came, however few. A fuller copy from an earlier try is kept.
            val raw = File(File(context.filesDir, "strap_memory").apply { mkdirs() }, "$start.txt")
            if (!raw.exists() || raw.readLines().size < rr.size) raw.writeText(rr.joinToString("\n"))
            check(raw.readLines().size >= rr.size) { "not written" }
            val (beats, seconds) = beats(rr)
            val fuller = StrapBeats.all(context).any { it.start == start && it.memory && it.beats.size >= beats.size }
            if (beats.size >= 30 && !fuller) {
                val end = start + seconds.last() * 1000L
                StrapBeats.save(context, start, kindFor(start, end), beats, seconds, endAt = end, memory = true)
                check(StrapBeats.all(context).any { it.start == start && it.memory && it.beats.size >= beats.size }) { "not saved" }
            }
        }
        // Safe on the phone already: a strap that cannot be cleared now is cleared next time.
        try { api.removeExercise(strap, entry) } catch (e: CancellationException) { throw e } catch (e: Exception) { android.util.Log.w("StrapMemory", "not cleared", e) }
        return rr.size
    }

    private fun run(context: Context, work: suspend (PolarBleApi, String, Context) -> String) {
        if (_state.value.busy) return
        _state.value = State(true, "Talking to the strap…")
        scope.launch {
            val says = withStrap(context, work)
            StrapDiary.note(context, "Strap memory: $says")
            _state.value = State(false, says)
        }
    }

    private suspend fun withStrap(context: Context, work: suspend (PolarBleApi, String, Context) -> String): String {
        val address = savedStrap(context) ?: return "Choose your strap on the strap screen and allow Nearby devices."
        val link = StrapLink(context) {}
        return try {
            link.connect(address)
            val strap = withTimeoutOrNull(CONNECT_MS) { StrapHub.recording.filterNotNull().first() }
            val api = StrapHub.api
            if (strap == null || api == null) return "The strap did not answer. Wet its pads, wear it, and close other apps that use it."
            withTimeoutOrNull(WORK_MS) { work(api, strap, context) } ?: "The strap took too long. Its recording has not been removed; try again."        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("StrapMemory", "strap memory failed", e)
            "The strap could not do it. Keep it on, close other apps that use it, and try again."
        } finally {
            link.close()
        }
    }
}
