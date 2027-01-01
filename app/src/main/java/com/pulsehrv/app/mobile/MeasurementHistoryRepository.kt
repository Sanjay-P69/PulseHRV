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
import com.pulsehrv.app.HrvMaths
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
    val ibis: List<SessionIbiEntity> = emptyList(),
    /** Breathing practice log, remembered settings, favourites and own versions (JSON from PracticeStore; older backups have none). */
    val pranayama: String? = null,
    /** Workouts imported from Fitify (JSON from FitifyStore; older backups have none). */
    val fitify: String? = null,
    /** Nights from Samsung Health (JSON from SleepStore; older backups have none). */
    val sleep: String? = null,
    /** One record a day with the user's answers (JSON from DailyLog; older backups have none). */
    val daily: String? = null,
    /** Exercise recorded with the chest strap (older backups have none). */
    val strapExercise: String? = null,
    /** The chest strap's recordings, nights included, by file name (older backups have none; on Drive each is a file of its own). */
    val strapFiles: Map<String, String>? = null,
    /** The user's choices (JSON from SettingsBackup; older backups have none). */
    val settings: String? = null
)

object MeasurementHistoryRepository {

    private val tag = "HistoryRepo"
    private const val FILE_NAME = "pulse_sessions.json"

    private val _sessions = MutableStateFlow<List<MeasurementSession>>(emptyList())
    /** Everything stored, the watch readings that only compare with a strap reading included. */
    val allSessions: StateFlow<List<MeasurementSession>> = _sessions.asStateFlow()
    /** A strap reading is being taken now; a watch reading arriving meanwhile is its comparison. */
    @Volatile var strapRunning = false
    /** What the app counts and shows. */
    val sessions: StateFlow<List<MeasurementSession>> = com.pulsehrv.app.mobile.strap.CountedSessions(_sessions)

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

    /**
     * A new reading from the watch: store it, then save its RMSSD to Health Connect if allowed.
     * From a watch on older maths with beats, Health Connect gets the phone's recalculated reading.
     */
    fun addFromWatch(session: MeasurementSession, hasBeats: Boolean = false) {
        val stale = session.mathsVersion < HrvMaths.VERSION
        addSession(session)
        val ctx = appContext ?: return
        // A watch reading that only compares with the strap: no notice and no second Health Connect record.
        if (strapRunning || sessions.value.none { it.id == session.id }) return
        if (stale && hasBeats) pendingHealthConnect.add(session.id)
        runCatching { BreathingNotices.afterReading(ctx, session) }
        runCatching { ReadingNotice.show(ctx, session) }
        if (!stale || !hasBeats) {
            scope.launch { HealthConnectRepository.writeHrv(ctx, session) }
            return
        }
        // Recompute (also run after its beats are saved; whichever is later finds them)
        scope.launch {
            // A failed recalculation must not cancel the fallback export below
            runCatching { refreshStaleReadings() }.onFailure { Log.e(tag, "Recompute failed: ${it.message}") }
            // Beats never usable: send what the watch computed rather than nothing
            delay(HEALTH_CONNECT_FALLBACK_MS)
            if (pendingHealthConnect.remove(session.id)) {
                _sessions.value.firstOrNull { it.id == session.id }?.let { HealthConnectRepository.writeHrv(ctx, it) }
            }
        }
    }

    fun writeToHealthConnect(session: MeasurementSession) {
        val ctx = appContext ?: return
        scope.launch { HealthConnectRepository.writeHrv(ctx, session) }
    }

    /** Readings from an older watch whose Health Connect export waits for the recalculation. */
    private val pendingHealthConnect: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private const val HEALTH_CONNECT_FALLBACK_MS = 60_000L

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


    /** [strapFiles] false leaves the strap's recordings out: they are by far the largest part. */
    fun createBackupSnapshotJson(deviceModel: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim(), strapFiles: Boolean = true): String {
        val allSessions = _sessions.value.sortedByDescending { it.timestamp }
        val countedIds = sessions.value.mapTo(HashSet()) { it.id }
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        // Low-quality sessions stay in `sessions` (flagged) but never feed the daily summaries.
        val summaries = allSessions.filter { it.id in countedIds }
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
            ibis = runCatching { runBlocking(Dispatchers.IO) { dao()?.allIbis() } }.getOrNull().orEmpty(),
            pranayama = appContext?.let { com.pulsehrv.app.mobile.pranayama.PracticeStore(it).exportJson() },
            fitify = appContext?.let { com.pulsehrv.app.mobile.fitify.FitifyStore(it).exportJson() },
            sleep = appContext?.let { SleepStore(it).read().toJson() },
            daily = appContext?.let { com.pulsehrv.app.mobile.data.DailyLog.read(it).toJson() },
            strapExercise = appContext?.let { com.pulsehrv.app.mobile.strap.StrapExercise.toJson(com.pulsehrv.app.mobile.strap.StrapExercises.read(it)) },
            strapFiles = if (strapFiles) appContext?.let { com.pulsehrv.app.mobile.strap.StrapBeats.exportFiles(it) } else null,
            settings = appContext?.let { com.pulsehrv.app.mobile.data.SettingsBackup.export(it) }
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
        snapshot.pranayama?.let { p -> appContext?.let { com.pulsehrv.app.mobile.pranayama.PracticeStore(it).importJson(p, merge) } }
        snapshot.fitify?.let { f -> appContext?.let { com.pulsehrv.app.mobile.fitify.FitifyStore(it).importJson(f, merge) } }
        snapshot.sleep?.let { n -> appContext?.let { SleepStore(it).importJson(n, merge); HealthConnectRepository.showStoredSleep(it) } }
        snapshot.strapExercise?.let { j -> appContext?.let { com.pulsehrv.app.mobile.strap.StrapExercises.importJson(it, j, merge); HealthConnectRepository.showStrapWorkouts(it) } }
        snapshot.daily?.let { d -> appContext?.let { com.pulsehrv.app.mobile.data.DailyLog.importJson(it, d, merge) } }
        snapshot.strapFiles?.let { f -> appContext?.let { com.pulsehrv.app.mobile.strap.StrapBeats.importFiles(it, f, merge) } }
        snapshot.settings?.let { s -> appContext?.let { com.pulsehrv.app.mobile.data.SettingsBackup.import(it, s, merge); settingsRestored(it) } }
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
                return@launch
            }
            // Restored readings from an older backup are brought onto the current maths
            runCatching { refreshStaleReadings() }.onFailure { Log.e(tag, "Recompute after restore failed: ${it.message}") }
        }
        return incoming.size
    }

    /** Screens, the watch and the night alarm each keep their own copy of the settings; all are told. */
    private fun settingsRestored(context: Context) {
        ThemeChoice.reload(context)
        com.pulsehrv.app.mobile.ui.common.reloadScreenChoices(context)
        com.pulsehrv.app.mobile.data.AppSetup.reload(context)
        com.pulsehrv.app.mobile.data.SettingsRepository.get(context).run { reload(); runCatching { resendAll() } }
        runCatching { com.pulsehrv.app.mobile.strap.NightAlarm.arm(context) }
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
        } catch (e: OutOfMemoryError) {
            // Years of strap nights in one file: say that it failed instead of closing the app.
            Log.e(tag, "Local backup too large")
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
                refreshStaleReadings()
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
     * Brings readings computed with older maths (mathsVersion < HrvMaths.VERSION) up to date from their
     * stored beats: after loading, after a restore/import, and when a reading arrives from a watch
     * that still runs older maths. Readings without stored beats keep their values.
     * Each reading is merged into the current in-memory copy (so edits, tags or deletes made
     * meanwhile win) and written straight away.
     */
    private suspend fun refreshStaleReadings() = refreshLock.withLock {
        val ctx = appContext ?: return@withLock
        val d = dao() ?: return@withLock
        val stale = _sessions.value.filter { it.mathsVersion < HrvMaths.VERSION }.associateBy { it.id }
        if (stale.isEmpty()) return@withLock
        val ids = d.idsWithIbis().filter { it in stale }
        if (ids.isEmpty()) return@withLock
        val (tolerance, capMs) = ReadingRecalc.currentSetting(ctx)
        val results = HashMap<String, MeasurementSession>()
        for (id in ids) {
            val ibis = d.ibis(id) ?: continue
            runCatching { ReadingRecalc.recalc(stale.getValue(id), ibis, tolerance, capMs) }
                .onSuccess { results[id] = it }
                .onFailure { Log.e(tag, "Recompute failed for one reading: ${it.message}") }
        }
        if (results.isEmpty()) return@withLock
        // Write first, publish after: if the write fails, the readings stay stale in memory and the
        // next refresh retries them. The publish merges into the current list, so readings deleted
        // meanwhile stay deleted and tags or edits made meanwhile are kept.
        val written = _sessions.value.mapNotNull { cur -> results[cur.id]?.let { ReadingRecalc.mergeMetrics(cur, it) } }
        d.upsertAll(written.map { it.toEntity() })
        val merged = ArrayList<MeasurementSession>()
        _sessions.update { list ->
            merged.clear()
            list.map { cur -> results[cur.id]?.let { ReadingRecalc.mergeMetrics(cur, it).also(merged::add) } ?: cur }
        }
        // Rows edited between the write and the publish: write their merged version too
        val writtenById = written.associateBy { it.id }
        merged.filter { it != writtenById[it.id] }.takeIf { it.isNotEmpty() }?.let { d.upsertAll(it.map { m -> m.toEntity() }) }
        _latestSession.value = _sessions.value.firstOrNull()
        for (m in merged) if (pendingHealthConnect.remove(m.id)) HealthConnectRepository.writeHrv(ctx, m)
        Log.i(tag, "Maths v${HrvMaths.VERSION}: recomputed ${merged.size} readings from their beats.")
        PulseWidget.refresh(ctx)
        GoogleDriveBackupManager.queueAutoSyncIfEnabled(ctx)
    }

    private val refreshLock = Mutex()

    /** Stores the beat intervals of a reading so it can be recalculated and drawn later. */
    fun saveIbis(sessionId: String, raw: String, totalBeats: Int, sensorHrAvg: Int) {
        scope.launch {
            dao()?.upsertIbis(SessionIbiEntity(sessionId, raw, totalBeats, sensorHrAvg))
            // Only now are the beats committed: recompute the reading if it came from older maths
            refreshStaleReadings()
        }
    }

    suspend fun loadIbis(sessionId: String): SessionIbiEntity? =
        try { dao()?.ibis(sessionId) } catch (e: Exception) { Log.e(tag, "Beat intervals unreadable: ${e.message}"); null }

    /**
     * Applies recalculated metrics to the reading as it is now (keeping tags or other edits made
     * since the preview). Does nothing if the reading was deleted meanwhile.
     */
    fun applyRecalc(id: String, r: MeasurementSession) {
        val cur = _sessions.value.firstOrNull { it.id == id } ?: return
        addSession(ReadingRecalc.mergeMetrics(cur, r))
    }
}