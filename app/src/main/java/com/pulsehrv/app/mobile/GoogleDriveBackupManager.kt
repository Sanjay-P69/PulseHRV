package com.pulsehrv.app.mobile

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.pulsehrv.app.mobile.strap.StrapBeats
import com.pulsehrv.app.mobile.strap.StrapNightService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DriveBackupFile(
    val id: String,
    val name: String,
    val createdTime: String,
    val deviceModel: String,
    val sessionCount: Int
)

object GoogleDriveBackupManager {

    private const val TAG = "DriveBackupMgr"
    private const val PREFS_NAME = "pulse_drive_prefs"
    private const val KEY_AUTO_SYNC = "auto_sync_enabled"
    private const val KEY_LAST_SYNC_MS = "last_synced_at_ms"
    private const val KEY_LAST_SYNC_COUNT = "last_synced_count"
    /** Marks a file on Drive that holds one strap recording, and its size on the phone. */
    private const val STRAP = "strapRecording"
    private const val SIZE = "size"

    private const val SCOPE_DRIVE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"
    private const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
    private const val OAUTH_SCOPE_STR = "oauth2:$SCOPE_DRIVE_APPDATA $SCOPE_DRIVE_FILE"

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var autoSyncJob: Job? = null

    private val _signedInAccount = MutableStateFlow<GoogleSignInAccount?>(null)
    val signedInAccount: StateFlow<GoogleSignInAccount?> = _signedInAccount.asStateFlow()

    private val _profileAvatar = MutableStateFlow<ImageBitmap?>(null)
    val profileAvatar: StateFlow<ImageBitmap?> = _profileAvatar.asStateFlow()

    private val _autoSyncEnabled = MutableStateFlow(false)
    val autoSyncEnabled: StateFlow<Boolean> = _autoSyncEnabled.asStateFlow()

    private val _lastSyncedAtMs = MutableStateFlow(0L)
    val lastSyncedAtMs: StateFlow<Long> = _lastSyncedAtMs.asStateFlow()

    private val _lastSyncedCount = MutableStateFlow(0)
    val lastSyncedCount: StateFlow<Int> = _lastSyncedCount.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _pendingConsentIntent = MutableStateFlow<Intent?>(null)
    val pendingConsentIntent: StateFlow<Intent?> = _pendingConsentIntent.asStateFlow()

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _autoSyncEnabled.value = prefs.getBoolean(KEY_AUTO_SYNC, false)
        _lastSyncedAtMs.value = prefs.getLong(KEY_LAST_SYNC_MS, 0L)
        _lastSyncedCount.value = prefs.getInt(KEY_LAST_SYNC_COUNT, 0)

        val account = GoogleSignIn.getLastSignedInAccount(context)
        _signedInAccount.value = account
        if (account != null) {
            loadAvatarAsync(account)
        }
    }

    fun getSignInClient(context: Context): GoogleSignInClient {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken("411098214442-rhjb5vgsfg2qfnro9fv9i3umloj618jq.apps.googleusercontent.com")
            .requestEmail()
            .requestProfile()
            .requestScopes(Scope(SCOPE_DRIVE_APPDATA), Scope(SCOPE_DRIVE_FILE))
            .build()
        return GoogleSignIn.getClient(context, gso)
    }

    fun handleSignInResult(context: Context, data: Intent?): Result<GoogleSignInAccount> {
        return try {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            val account = task.getResult(ApiException::class.java)
            _signedInAccount.value = account
            loadAvatarAsync(account)
            Result.success(account)
        } catch (e: ApiException) {
            Log.e(TAG, "Google Sign-In failed code=${e.statusCode}: ${e.message}")
            Result.failure(Exception("Google Sign-In failed (code ${e.statusCode}). Check Play Services or OAuth config."))
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In error: ${e.message}")
            Result.failure(e)
        }
    }

    fun signOut(context: Context, onComplete: () -> Unit = {}) {
        getSignInClient(context).signOut().addOnCompleteListener {
            _signedInAccount.value = null
            _profileAvatar.value = null
            _pendingConsentIntent.value = null
            onComplete()
        }
    }

    fun setAutoSyncEnabled(context: Context, enabled: Boolean) {
        _autoSyncEnabled.value = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_SYNC, enabled)
            .apply()
    }

    fun clearPendingConsentIntent() {
        _pendingConsentIntent.value = null
    }

    fun queueAutoSyncIfEnabled(context: Context) {
        if (!_autoSyncEnabled.value || _signedInAccount.value == null) return
        autoSyncJob?.cancel()
        autoSyncJob = scope.launch {
            delay(2500L)
            backupNow(context)
        }
    }

    suspend fun backupNow(context: Context): Result<String> = withContext(Dispatchers.IO) {
        val account = _signedInAccount.value
            ?: return@withContext Result.failure(IllegalStateException("Sign in with Google first."))
        val androidAccount = account.account
            ?: return@withContext Result.failure(IllegalStateException("Google account unavailable."))

        _isSyncing.value = true
        try {
            val token = GoogleAuthUtil.getToken(context, androidAccount, OAUTH_SCOPE_STR)
            val tsStr = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "pulsehrv_backup_$tsStr.json"
            // Every new reading makes a copy, so the strap's recordings, half a megabyte a night, go up once each, on their own.
            val jsonPayload = MeasurementHistoryRepository.createBackupSnapshotJson(strapFiles = false)
            val sessionCount = MeasurementHistoryRepository.allSessions.value.size
            val deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

            upload(token, fileName, mapOf("deviceModel" to deviceModel, "sessionCount" to sessionCount.toString(),
                "exportedAt" to System.currentTimeMillis().toString()), jsonPayload)
            val nowMs = System.currentTimeMillis()
            _lastSyncedAtMs.value = nowMs
            _lastSyncedCount.value = sessionCount
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_SYNC_MS, nowMs)
                .putInt(KEY_LAST_SYNC_COUNT, sessionCount)
                .apply()
            try {
                val sizes = StrapBeats.files(context)
                for (name in missing(sizes, recordings(token).map { it.name to it.size }, skipNewest = StrapNightService.on.value))
                    upload(token, name, mapOf(STRAP to "1", SIZE to sizes.getValue(name).toString()), StrapBeats.exportFile(context, name))
                Result.success(fileName)
            } catch (e: java.io.IOException) {
                Log.e(TAG, "Strap recordings not uploaded: ${e.message}")
                Result.failure(Exception("Your readings are backed up, but not every strap recording. Tap Back Up Now again."))
            }
        } catch (recoverable: UserRecoverableAuthException) {
            _pendingConsentIntent.value = recoverable.intent
            Result.failure(Exception("Google Drive permission required. Please approve access."))
        } catch (e: Exception) {
            Log.e(TAG, "Backup error: ${e.message}")
            Result.failure(e)
        } finally {
            _isSyncing.value = false
        }
    }

    suspend fun listBackups(context: Context): Result<List<DriveBackupFile>> = withContext(Dispatchers.IO) {
        val account = _signedInAccount.value
            ?: return@withContext Result.failure(IllegalStateException("Sign in with Google first."))
        val androidAccount = account.account
            ?: return@withContext Result.failure(IllegalStateException("Google account unavailable."))

        try {
            val token = GoogleAuthUtil.getToken(context, androidAccount, OAUTH_SCOPE_STR)
            val url = URL(
                "https://www.googleapis.com/drive/v3/files" +
                    "?spaces=appDataFolder" +
                    "&fields=files(id,name,createdTime,appProperties)" +
                    "&orderBy=createdTime%20desc" +
                    "&q=" + java.net.URLEncoder.encode("name contains 'pulsehrv_backup'", "UTF-8") +
                    "&pageSize=25"
            )
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 15000
                setRequestProperty("Authorization", "Bearer $token")
            }
            val code = conn.responseCode
            if (code in 200..299) {
                val response = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                val root = Gson().fromJson(response, JsonObject::class.java)
                val filesArr = root.getAsJsonArray("files")
                val list = mutableListOf<DriveBackupFile>()
                filesArr?.forEach { elem ->
                    val obj = elem.asJsonObject
                    val props = obj.getAsJsonObject("appProperties")
                    list.add(
                        DriveBackupFile(
                            id = obj.get("id")?.asString ?: "",
                            name = obj.get("name")?.asString ?: "Backup",
                            createdTime = obj.get("createdTime")?.asString ?: "",
                            deviceModel = props?.get("deviceModel")?.asString ?: "Android Device",
                            sessionCount = props?.get("sessionCount")?.asString?.toIntOrNull() ?: 0
                        )
                    )
                }
                Result.success(list)
            } else {
                val err = conn.errorStream?.bufferedReader()?.readText() ?: "HTTP $code"
                Result.failure(Exception("Drive list failed ($code): $err"))
            }
        } catch (recoverable: UserRecoverableAuthException) {
            _pendingConsentIntent.value = recoverable.intent
            Result.failure(Exception("Google Drive permission required. Please approve access."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadAndRestoreBackup(
        context: Context,
        fileId: String,
        merge: Boolean
    ): Result<Int> = withContext(Dispatchers.IO) {
        val account = _signedInAccount.value
            ?: return@withContext Result.failure(IllegalStateException("Sign in with Google first."))
        val androidAccount = account.account
            ?: return@withContext Result.failure(IllegalStateException("Google account unavailable."))

        _isSyncing.value = true
        try {
            val token = GoogleAuthUtil.getToken(context, androidAccount, OAUTH_SCOPE_STR)
            val json = get(token, "https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
            val count = MeasurementHistoryRepository.importBackupSnapshotJson(json, merge)
            if (count < 0) return@withContext Result.failure(Exception("Invalid backup file format."))
            try {
                // A recording uploaded again after it grew is there twice; the longer one is the whole one.
                val here = StrapBeats.files(context)
                val wanted = recordings(token).groupBy { it.name }.map { (_, same) -> same.maxBy { it.size } }.filter { it.name !in here }
                for (r in wanted) StrapBeats.importFiles(context, mapOf(r.name to get(token, "https://www.googleapis.com/drive/v3/files/${r.id}?alt=media")), merge = true)
                Result.success(count)
            } catch (e: java.io.IOException) {
                Log.e(TAG, "Strap recordings not restored: ${e.message}")
                Result.failure(Exception("$count readings are restored, but not every strap recording. Restore again and choose Merge."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _isSyncing.value = false
        }
    }

    private data class Recording(val id: String, val name: String, val size: Long)

    /** Recordings not on Drive yet, or grown since. [skipNewest]: tonight's is still being written; it goes up once it has ended. Pure. */
    internal fun missing(here: Map<String, Long>, there: List<Pair<String, Long>>, skipNewest: Boolean): List<String> {
        val sent = there.toSet()
        val running = if (skipNewest) here.keys.filter { it.startsWith("strap_beats/") }.maxByOrNull { it.filter(Char::isDigit).toLong() } else null
        return here.filter { (name, size) -> name != running && (name to size) !in sent }.keys.sorted()
    }

    private fun recordings(token: String): List<Recording> {
        val which = java.net.URLEncoder.encode("appProperties has { key='$STRAP' and value='1' }", "UTF-8")
        val all = mutableListOf<Recording>()
        var page = ""
        do {
            val found = Gson().fromJson(get(token, "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder" +
                "&fields=nextPageToken,files(id,name,appProperties)&pageSize=1000&q=$which$page"), JsonObject::class.java)
            found.getAsJsonArray("files")?.forEach { f ->
                val o = f.asJsonObject
                all += Recording(o.get("id").asString, o.get("name").asString, o.getAsJsonObject("appProperties")?.get(SIZE)?.asString?.toLongOrNull() ?: 0L)
            }
            page = found.get("nextPageToken")?.asString?.let { "&pageToken=" + java.net.URLEncoder.encode(it, "UTF-8") } ?: ""
        } while (page.isNotEmpty())
        return all
    }

    /** One file into the app's own hidden Drive folder. */
    private fun upload(token: String, name: String, properties: Map<String, String>, text: String) {
        val boundary = "PulseHrvDriveBoundary_${System.currentTimeMillis()}"
        val metadata = JsonObject().apply {
            addProperty("name", name)
            add("parents", Gson().toJsonTree(listOf("appDataFolder")))
            add("appProperties", Gson().toJsonTree(properties))
        }.toString()
        val body = buildString {
            append("--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadata)
            append("\r\n--$boundary\r\n")
            append("Content-Type: application/json\r\n\r\n")
            append(text)
            append("\r\n--$boundary--")
        }
        val conn = (URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15000
            readTimeout = 60000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        if (code !in 200..299) throw java.io.IOException("Drive upload failed ($code): ${conn.errorStream?.bufferedReader()?.readText() ?: "HTTP $code"}")
    }

    private fun get(token: String, url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 60000
            setRequestProperty("Authorization", "Bearer $token")
        }
        val code = conn.responseCode
        if (code !in 200..299) throw java.io.IOException("Drive download failed ($code): ${conn.errorStream?.bufferedReader()?.readText() ?: "HTTP $code"}")
        return conn.inputStream.bufferedReader().use { it.readText() }
    }

    private fun loadAvatarAsync(account: GoogleSignInAccount) {
        val photoUri = account.photoUrl ?: return
        scope.launch {
            try {
                val bmp = URL(photoUri.toString()).openStream().use { BitmapFactory.decodeStream(it) }
                if (bmp != null) {
                    _profileAvatar.value = bmp.asImageBitmap()
                }
            } catch (_: Exception) {}
        }
    }
}
