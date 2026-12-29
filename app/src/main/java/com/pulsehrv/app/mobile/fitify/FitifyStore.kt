package com.pulsehrv.app.mobile.fitify

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * Keeps the imported Fitify workouts in one JSON file on the phone, and in the backup through
 * [exportJson] / [importJson]. One shared state, so the importer and every screen see the same list.
 */
class FitifyStore(context: Context) {
    private val app = context.applicationContext
    private val file = AtomicFile(File(context.applicationContext.filesDir, "fitify_workouts.json"))

    val data: StateFlow<FitifyData> get() = shared(file)

    fun save(workout: FitifyWorkout) { update { it.with(workout) }; noteReceived() }
    fun save(workouts: List<FitifyWorkout>, muscles: Map<String, Muscles>) { update { it.withAll(workouts).copy(muscles = it.muscles + muscles) }; noteReceived() }
    private fun noteReceived() = com.pulsehrv.app.mobile.data.Received.note(app, com.pulsehrv.app.mobile.data.Received.FITIFY)
    fun exportJson(): String = data.value.toJson()
    fun importJson(json: String, merge: Boolean) = update { it.mergedWith(FitifyData.fromJson(json), merge) }

    private fun update(change: (FitifyData) -> FitifyData) = synchronized(lock) {
        val flow = shared(file)
        val next = change(flow.value)
        val out = file.startWrite()
        try {
            out.write(next.toJson().toByteArray())
            file.finishWrite(out)
        } catch (e: java.io.IOException) {
            file.failWrite(out) // the previous file stays
            throw e
        }
        flow.value = next
    }

    companion object {
        private val lock = Any()
        @Volatile private var state: MutableStateFlow<FitifyData>? = null

        private fun shared(file: AtomicFile): MutableStateFlow<FitifyData> = state ?: synchronized(lock) {
            state ?: MutableStateFlow(
                FitifyData.fromJson(runCatching { file.readFully().decodeToString() }.getOrNull())
            ).also { state = it }
        }
    }
}

/** How far the long import got, and the exercise histories it has read, so it can go on after a break. On this phone only. */
class FitifyHistoryStore(context: Context) {
    private val file = AtomicFile(File(context.applicationContext.filesDir, "fitify_histories.json"))

    fun read(): FitifyProgress = FitifyProgress.fromJson(runCatching { file.readFully().decodeToString() }.getOrNull())

    fun save(p: FitifyProgress) {
        val out = file.startWrite()
        try { out.write(p.toJson().toByteArray()); file.finishWrite(out) } catch (e: java.io.IOException) { file.failWrite(out); throw e }
    }

    companion object { const val FIRST_YEAR = 2023 }
}
