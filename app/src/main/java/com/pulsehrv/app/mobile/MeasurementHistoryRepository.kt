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
import kotlinx.coroutines.CoroutineScope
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
    val sessions: List<MeasurementSession> = emptyList()
)

object MeasurementHistoryRepository {

    private val tag = "HistoryRepo"
    private const val FILE_NAME = "pulse_sessions.json"

    private val _sessions = MutableStateFlow<List<MeasurementSession>>(emptyList())
    val sessions: StateFlow<List<MeasurementSession>> = _sessions.asStateFlow()

    private val _latestSession = MutableStateFlow<MeasurementSession?>(null)
    val latestSession: StateFlow<MeasurementSession?> = _latestSession.asStateFlow()

    private var appContext: Context? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    fun init(context: Context) {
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
        saveSessions(sorted)
        appContext?.let { GoogleDriveBackupManager.queueAutoSyncIfEnabled(it) }
    }

    fun deleteSession(sessionId: String) {
        val currentList = _sessions.value.toMutableList()
        val removed = currentList.removeAll { it.id == sessionId }
        if (!removed) return

        val sorted = currentList.sortedByDescending { it.timestamp }
        _sessions.value = sorted
        _latestSession.value = sorted.firstOrNull()

        Log.i(tag, "Deleted session $sessionId. Remaining: ${sorted.size}")
        saveSessions(sorted)
        appContext?.let { GoogleDriveBackupManager.queueAutoSyncIfEnabled(it) }
    }

    fun updateSessionActivity(sessionId: String, newActivity: String) {
        val currentList = _sessions.value.toMutableList()
        val index = currentList.indexOfFirst { it.id == sessionId }
        if (index != -1) {
            val updated = currentList[index].copy(activityContext = newActivity)
            currentList[index] = updated
            _sessions.value = currentList
            if (index == 0) {
                _latestSession.value = updated
            }
            Log.i(tag, "Updated session $sessionId activity to $newActivity")
            saveSessions(currentList)
        }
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
            sessions = allSessions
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
        _sessions.value = resultList
        _latestSession.value = resultList.firstOrNull()
        saveSessions(resultList)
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

    private fun loadSessions() {
        val ctx = appContext ?: return
        scope.launch {
            try {
                val file = File(ctx.filesDir, FILE_NAME)
                if (file.exists()) {
                    val json = file.readText()
                    val type = object : TypeToken<List<MeasurementSession>>() {}.type
                    val list: List<MeasurementSession> = (Gson().fromJson<List<MeasurementSession>>(json, type) ?: emptyList())
                        .sortedByDescending { it.timestamp }
                    _sessions.value = list
                    _latestSession.value = list.firstOrNull()
                    Log.i(tag, "Loaded ${list.size} measurement sessions from disk.")
                }
            } catch (e: Exception) {
                Log.e(tag, "Error loading sessions: ${e.message}")
            }
        }
    }

    private fun saveSessions(list: List<MeasurementSession>) {
        val ctx = appContext ?: return
        scope.launch {
            try {
                val file = File(ctx.filesDir, FILE_NAME)
                val json = Gson().toJson(list)
                file.writeText(json)
                Log.i(tag, "Persisted ${list.size} measurement sessions to ${file.absolutePath}")
            } catch (e: Exception) {
                Log.e(tag, "Error persisting sessions: ${e.message}")
            }
        }
    }
}
