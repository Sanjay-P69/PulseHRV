package com.pulsehrv.app.mobile

import android.content.Context
import android.util.AtomicFile
import com.google.gson.Gson
import java.io.File

/** Nights read from Samsung Health, newest first. Kept in one JSON file and carried in the backup. */
data class SleepData(val nights: List<HealthConnectRepository.Sleep> = emptyList()) {

    /** A night read again replaces the stored one: Samsung Health corrects a night for some hours after waking. */
    fun with(fresh: List<HealthConnectRepository.Sleep>): SleepData =
        SleepData((fresh + nights).distinctBy { it.start }.filter { old -> old in fresh || fresh.none { it.start < old.end && old.start < it.end } }
            .sortedByDescending { it.start }.take(MAX_NIGHTS))

    fun mergedWith(other: SleepData, merge: Boolean): SleepData = if (merge) other.with(nights) else other

    fun toJson(): String = gson.toJson(this)

    companion object {
        /** About two years, naps included. */
        const val MAX_NIGHTS = 1000
        private val gson = Gson()

        @Suppress("SENSELESS_COMPARISON") // Gson leaves missing fields null
        fun fromJson(json: String?): SleepData {
            val d = json?.let { runCatching { gson.fromJson(it, SleepData::class.java) }.getOrNull() } ?: return SleepData()
            return if (d.nights == null) SleepData() else SleepData(d.nights.filter { it != null && it.stages != null }
                // Nights kept before 26 Dec 2026 had each piece rounded down; worked out again from the pieces.
                .map { n -> n.timeline?.takeIf { it.isNotEmpty() }?.let { n.copy(stages = HealthConnectRepository.stageMinutes(it)) } ?: n })
        }
    }
}

/**
 * Health Connect gives only about the last month, so each night is kept here as it is read. Without this a new phone,
 * or a longer look back, would have no sleep.
 */
class SleepStore(context: Context) {
    private val file = AtomicFile(File(context.applicationContext.filesDir, "sleep_nights.json"))

    fun read(): SleepData = synchronized(lock) { SleepData.fromJson(runCatching { file.readFully().decodeToString() }.getOrNull()) }
    fun add(fresh: List<HealthConnectRepository.Sleep>): SleepData = change { it.with(fresh) }
    fun importJson(json: String, merge: Boolean): SleepData = change { it.mergedWith(SleepData.fromJson(json), merge) }

    private fun change(how: (SleepData) -> SleepData): SleepData = synchronized(lock) {
        val next = how(read())
        val out = file.startWrite()
        try { out.write(next.toJson().toByteArray()); file.finishWrite(out) } catch (e: Exception) { file.failWrite(out); throw e }
        next
    }

    private companion object { val lock = Any() }
}
