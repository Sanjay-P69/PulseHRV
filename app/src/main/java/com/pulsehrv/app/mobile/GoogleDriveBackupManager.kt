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
            val jsonPayload = MeasurementHistoryRepository.createBackupSnapshotJson()
            val sessionCount = MeasurementHistoryRepository.allSessions.value.size
            val deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

            val boundary = "PulseHrvDriveBoundary_${System.currentTimeMillis()}"
            val metadata = JsonObject().apply {
                addProperty("name", fileName)
                add("parents", Gson().toJsonTree(listOf("appDataFolder")))
                add("appProperties", JsonObject().apply {
                    addProperty("deviceModel", deviceModel)
                    addProperty("sessionCount", sessionCount.toString())
                    addProperty("exportedAt", System.currentTimeMillis().toString())
                })
            }.toString()

            val body = buildString {
                append("--$boundary\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(metadata)
                append("\r\n--$boundary\r\n")
                append("Content-Type: application/json\r\n\r\n")
                append(jsonPayload)
                append("\r\n--$boundary--")
            }

            val url = URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            }

            conn.outputStream.use { os ->
                os.write(body.toByteArray(Charsets.UTF_8))
                os.flush()
            }

            val code = conn.responseCode
            if (code in 200..299) {
                val nowMs = System.currentTimeMillis()
                _lastSyncedAtMs.value = nowMs
                _lastSyncedCount.value = sessionCount
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putLong(KEY_LAST_SYNC_MS, nowMs)
                    .putInt(KEY_LAST_SYNC_COUNT, sessionCount)
                    .apply()
                Result.success(fileName)
            } else {
                val err = conn.errorStream?.bufferedReader()?.readText() ?: "HTTP $code"
                Result.failure(Exception("Drive upload failed ($code): $err"))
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
            val url = URL("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("Authorization", "Bearer $token")
            }
            val code = conn.responseCode
            if (code in 200..299) {
                val json = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                val count = MeasurementHistoryRepository.importBackupSnapshotJson(json, merge)
                if (count >= 0) {
                    Result.success(count)
                } else {
                    Result.failure(Exception("Invalid backup file format."))
                }
            } else {
                val err = conn.errorStream?.bufferedReader()?.readText() ?: "HTTP $code"
                Result.failure(Exception("Drive download failed ($code): $err"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _isSyncing.value = false
        }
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
