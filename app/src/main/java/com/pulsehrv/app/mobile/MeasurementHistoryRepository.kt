package com.pulsehrv.app.mobile

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DailyBackupSummary(
    val dateKey: String,
    val sessionCount: Int,
    val avgHeartRate: Int,
    val avgSdnn: Float,
    val avgRmssd: Float,
    val avgStressBaevsky: Int
)

data class PulseHrvBackupSnapshot(
    val schemaVersion: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val deviceModel: String = Build.MODEL ?: "Android",
    val sessionCount: Int = 0,
    val dailySummaries: List<DailyBackupSummary> = emptyList(),
    val sessions: List<MeasurementSession> = emptyList(),
    /** Beat intervals per reading (added later; older backups have none). */
    val ibis: List<SessionIbiEntity> = emptyList()
)

object MeasurementHistoryRepository {

    private val tag = "HistoryRepo"
    private const val FILE_NAME = "pulse_sessions.json"

    private val _sessions = MutableStateFlow<List<MeasurementSession>>(emptyList())
    val sessions: StateFlow<List<MeasurementSession>> = _sessions.asStateFlow()

    private val _latestSession = MutableStateFlow<MeasurementSession?>(null)
    val latestSession: StateFlow<MeasurementSession?> = _latestSession.asStateFlow()

    private var appContext: Context? = null
    // One writer at a time so database writes keep their order.
    // Supervisor + handler: a failed write (e.g. storage full) is logged and never cancels later writes
    // or crashes the app.
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO.limitedParallelism(1) +
            CoroutineExceptionHandler { _, e -> Log.e("HistoryRepo", "Database write failed: ${e.message}", e) }
    )
    private fun dao() = appContext?.let { PulseDatabase.get(it).sessions() }

    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        loadSessions()
        GoogleDriveBackupManager.init(context.applicationContext)
    }

    fun addSession(session: MeasurementSession) {
        val currentList = _sessions.value.toMutableList()
        currentList.removeAll { it.id == session.id }
        currentList.add(0, session) // newest first
        val sorted = currentList.sortedByDescending { it.timestamp }

        _sessions.value = sorted
        _latestSession.value = sorted.firstOrNull()

        Log.i(tag, "Added new 180s session: ${session.triggerType} at ${session.timestamp}. Total: ${sorted.size}")
        scope.launch {
            dao()?.upsert(session.toEntity())
            appContext?.let { PulseWidget.refresh(it) }
        }
        appContext?.let { GoogleDriveBackupManager.queueAutoSyncIfEnabled(it) }
    }

    /** A new reading from the watch: store it, then save its RMSSD to Health Connect if allowed. */
    fun addFromWatch(session: MeasurementSession) {
        addSession(session)
        appContext?.let { ctx -> scope.launch { HealthConnectRepository.writeHrv(ctx, session) } }
    }

    fun deleteSession(sessionId: String) {
        val currentList = _sessions.value.toMutableList()
        val removed = currentList.removeAll { it.id == sessionId }
        if (!removed) return

        val sorted = currentList.sortedByDescending { it.timestamp }
        _sessions.value = sorted
        _latestSession.value = sorted.firstOrNull()

        Log.i(tag, "Deleted session $sessionId. Remaining: ${sorted.size}")
        scope.launch {
            dao()?.delete(sessionId)
            appContext?.let { PulseWidget.refresh(it) }
        }
        // Beat intervals go only after the Undo window, so Undo brings the reading back whole.
        scope.launch {
            delay(15_000L)
            if (_sessions.value.none { it.id == sessionId }) dao()?.deleteIbis(sessionId)
        }
        appContext?.let { GoogleDriveBackupManager.queueAutoSyncIfEnabled(it) }
    }


    fun createBackupSnapshotJson(deviceModel: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()): String {
        val allSessions = _sessions.value.sortedByDescending { it.timestamp }
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        // Low-quality sessions stay in `sessions` (flagged) but never feed the daily summaries.
        val summaries = allSessions
            .filter { !it.isLowQuality }
            .groupBy { dayFmt.format(Date(it.timestamp)) }
            .map { (day, list) ->
                DailyBackupSummary(
                    dateKey = day,
                    sessionCount = list.size,
                    avgHeartRate = list.map { it.heartRateAvg }.average().toInt(),
                    avgSdnn = list.map { it.sdnnStandard }.average().toFloat(),
                    avgRmssd = list.map { it.rmssdStandard }.average().toFloat(),
                    avgStressBaevsky = list.map { it.stressBaevsky }.average().toInt()
                )
            }
            .sortedByDescending { it.dateKey }

        val snapshot = PulseHrvBackupSnapshot(
            schemaVersion = 1,
            exportedAt = System.currentTimeMillis(),
            deviceModel = deviceModel,
            sessionCount = allSessions.size,
            dailySummaries = summaries,
            sessions = allSessions,
            // Beat intervals travel with the backup so restored readings keep their tachogram and recalculation.
            ibis = runCatching { runBlocking(Dispatchers.IO) { dao()?.allIbis() } }.getOrNull().orEmpty()
        )
        return GsonBuilder().setPrettyPrinting().create().toJson(snapshot)
    }

    fun parseBackupSnapshot(json: String): PulseHrvBackupSnapshot? {
        return try {
            val gson = Gson()
            val snap = gson.fromJson(json, PulseHrvBackupSnapshot::class.java)
            if (snap != null && snap.sessions != null) {
                snap
            } else {
                val type = object : TypeToken<List<MeasurementSession>>() {}.type
                val list: List<MeasurementSession> = gson.fromJson(json, type) ?: return null
                PulseHrvBackupSnapshot(
                    schemaVersion = 1,
                    exportedAt = System.currentTimeMillis(),
                    deviceModel = "Legacy Export",
                    sessionCount = list.size,
                    sessions = list
                )
            }
        } catch (e: Exception) {
            Log.e(tag, "Failed to parse backup JSON: ${e.message}")
            null
        }
    }

    fun importBackupSnapshotJson(json: String, merge: Boolean): Int {
        val snapshot = parseBackupSnapshot(json) ?: return -1
        val incoming = snapshot.sessions
        val resultList = if (merge) {
            val map = _sessions.value.associateBy { it.id }.toMutableMap()
            for (item in incoming) {
                if (!map.containsKey(item.id)) {
                    map[item.id] = item
                }
            }
            map.values.sortedByDescending { it.timestamp }
        } else {
            incoming.sortedByDescending { it.timestamp }
        }
        val ibis = snapshot.ibis.orEmpty().filter { i -> resultList.any { it.id == i.sessionId } }
        _sessions.value = resultList
        _latestSession.value = resultList.firstOrNull()
        scope.launch {
            val d = dao() ?: return@launch
            try {
                d.importAll(resultList.map { it.toEntity() }, ibis, replace = !merge)
            } catch (e: Exception) {
                // The transaction rolled back: show what the database really holds.
                Log.e(tag, "Restore failed, history unchanged: ${e.message}")
                reloadFromDatabase(keepUnsaved = false)
            }
        }
        return incoming.size
    }

    fun exportLocalBackup(context: Context): Pair<String, File>? {
        return try {
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "pulsehrv_backup_$ts.json"
            val json = createBackupSnapshotJson()

            val privateDir = File(context.filesDir, "backups").apply { if (!exists()) mkdirs() }
            val privateFile = File(privateDir, fileName)
            privateFile.writeText(json)

            // Also save to public Documents/PulseHRV
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Files.FileColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.Files.FileColumns.MIME_TYPE, "application/json")
                    put(MediaStore.Files.FileColumns.RELATIVE_PATH, Environment.DIRECTORY_DOCUMENTS + "/PulseHRV")
                    put(MediaStore.Files.FileColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Files.getContentUri("external"), values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { os ->
                        os.write(json.toByteArray(Charsets.UTF_8))
                        os.flush()
                    }
                    values.clear()
                    values.put(MediaStore.Files.FileColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
            } else {
                val docsDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                    "PulseHRV"
                ).apply { if (!exists()) mkdirs() }
                File(docsDir, fileName).writeText(json)
            }
            fileName to privateFile
        } catch (e: Exception) {
            Log.e(tag, "Local backup export error: ${e.message}")
            null
        }
    }

    fun listLocalBackups(context: Context): List<File> {
        val result = mutableListOf<File>()
        val privateDir = File(context.filesDir, "backups")
        if (privateDir.exists()) {
            privateDir.listFiles { f -> f.extension.equals("json", ignoreCase = true) }
                ?.let { result.addAll(it) }
        }
        val publicDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
            "PulseHRV"
        )
        if (publicDir.exists()) {
            publicDir.listFiles { f -> f.extension.equals("json", ignoreCase = true) }
                ?.forEach { pub ->
                    if (result.none { it.name == pub.name }) result.add(pub)
                }
        }
        return result.sortedByDescending { it.lastModified() }
    }

    private fun MeasurementSession.toEntity() = SessionEntity(id, timestamp, Gson().toJson(this))

    /**
     * Loads readings from the Room database. On the first run after the update, readings from the
     * old JSON file are copied in once, and the file is kept as pulse_sessions.pre_room_backup.json.
     */
    private fun loadSessions() {
        val ctx = appContext ?: return
        scope.launch {
            try {
                val d = PulseDatabase.get(ctx).sessions()
                val legacy = File(ctx.filesDir, FILE_NAME)
                if (legacy.exists()) {
                    val type = object : TypeToken<List<MeasurementSession>>() {}.type
                    val old: List<MeasurementSession> = Gson().fromJson<List<MeasurementSession>>(legacy.readText(), type) ?: emptyList()
                    val existing = d.all().map { it.id }.toSet()
                    d.upsertAll(old.filter { it.id !in existing }.map { it.toEntity() })
                    val backup = File(ctx.filesDir, "pulse_sessions.pre_room_backup.json")
                    val inDb = d.all().map { it.id }.toSet()
                    if (old.map { it.id }.toSet().all { it in inDb }) {
                        legacy.copyTo(backup, overwrite = true)
                        legacy.delete()
                        Log.i(tag, "Migrated ${old.size} sessions to Room; old file kept as ${backup.name}")
                    }
                }
                reloadFromDatabase()
                refreshMathsOnce(ctx)
            } catch (e: Exception) {
                Log.e(tag, "Error loading sessions: ${e.message}")
            }
        }
    }

    /**
     * Publishes the database contents. Readings added in memory meanwhile (their write is queued
     * behind this one on the single writer) are kept, so a startup load never hides a new reading.
     */
    private suspend fun reloadFromDatabase(keepUnsaved: Boolean = true) {
        val d = dao() ?: return
        val gson = Gson()
        val fromDb = d.all().mapNotNull { runCatching { gson.fromJson(it.json, MeasurementSession::class.java) }.getOrNull() }
        val ids = fromDb.map { it.id }.toSet()
        val extra = if (keepUnsaved) _sessions.value.filter { it.id !in ids } else emptyList()
        val list = (fromDb + extra).sortedByDescending { it.timestamp }
        _sessions.value = list
        _latestSession.value = list.firstOrNull()
        Log.i(tag, "Loaded ${list.size} measurement sessions from the database.")
    }

    /**
     * Once per maths change: recomputes saved readings from their stored beats, so old and new
     * readings stay comparable. Version 2 (2026-12): spectrum in ms², HF-band breathing, Energy re-fit.
     * Readings without stored beats keep their values.
     */
    private suspend fun refreshMathsOnce(ctx: Context) {
        val prefs = ctx.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE)
        if (prefs.getInt(PREF_MATHS_VERSION, 1) >= MATHS_VERSION) return
        val d = dao() ?: return
        val tolerance = ReadingRecalc.currentSetting(ctx).first
        val byId = _sessions.value.associateBy { it.id }
        val updated = d.allIbis().mapNotNull { ibis ->
            val s = byId[ibis.sessionId] ?: return@mapNotNull null
            runCatching { ReadingRecalc.refreshSpectral(s, ibis, tolerance) }.getOrNull()
        }
        d.upsertAll(updated.map { it.toEntity() })
        prefs.edit().putInt(PREF_MATHS_VERSION, MATHS_VERSION).apply()
        Log.i(tag, "Maths v$MATHS_VERSION: recomputed ${updated.size} readings from their beats.")
        reloadFromDatabase()
    }

    private const val PREF_MATHS_VERSION = "maths_version"
    private const val MATHS_VERSION = 2

    /** Stores the beat intervals of a reading so it can be recalculated and drawn later. */
    fun saveIbis(sessionId: String, raw: String, totalBeats: Int, sensorHrAvg: Int) {
        scope.launch { dao()?.upsertIbis(SessionIbiEntity(sessionId, raw, totalBeats, sensorHrAvg)) }
    }

    suspend fun loadIbis(sessionId: String): SessionIbiEntity? =
        try { dao()?.ibis(sessionId) } catch (e: Exception) { Log.e(tag, "Beat intervals unreadable: ${e.message}"); null }

    /**
     * Applies recalculated metrics to the reading as it is now (keeping tags or other edits made
     * since the preview). Does nothing if the reading was deleted meanwhile.
     */
    fun applyRecalc(id: String, r: MeasurementSession) {
        val cur = _sessions.value.firstOrNull { it.id == id } ?: return
        addSession(cur.copy(
            rmssdStandard = r.rmssdStandard, sdnnStandard = r.sdnnStandard, pnn50Standard = r.pnn50Standard,
            meanIbiMs = r.meanIbiMs, heartRateAvg = r.heartRateAvg, breathingRateAvg = r.breathingRateAvg,
            validIbiCount = r.validIbiCount, artifactRatio = r.artifactRatio, isLowQuality = r.isLowQuality,
            energyWelltory = r.energyWelltory, lfHfRatio = r.lfHfRatio, coherenceScore = r.coherenceScore
        ))
    }
}