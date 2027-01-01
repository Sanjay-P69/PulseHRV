package com.pulsehrv.app.mobile.ui.settings

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pulsehrv.app.mobile.DriveBackupFile
import com.pulsehrv.app.mobile.GoogleDriveBackupManager
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MeasurementHistoryRepository
import com.pulsehrv.app.mobile.data.ProfileSettings
import com.pulsehrv.app.mobile.data.SettingsRepository
import com.pulsehrv.app.mobile.data.WatchSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Everything the Settings screen shows and does. The screen draws this state and calls these
 * functions; it never touches the settings store, the watch, Google Drive or Health Connect itself.
 * Messages shown to the user (snackbar text) stay in the screen.
 */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val app get() = getApplication<Application>()
    private val settings = SettingsRepository.get(application).also { it.reload() }

    // ---- Measurement (sent to the watch) ----
    val watchSettings: StateFlow<WatchSettings> = settings.watchSettings

    fun setIntervalMode(mode: String) = settings.setIntervalMode(mode)
    fun setBeatFilter(tolerancePct: Int, capMs: Int) = settings.setBeatFilter(tolerancePct, capMs)
    fun setBeatSource(source: String) = settings.setBeatSource(source)
    fun setMorningEnabled(enabled: Boolean) = watchSettings.value.let { settings.setMorning(enabled, it.morningStartHour, it.morningEndHour) }
    fun morningStartEarlier() = applyMorningWindow(watchSettings.value.morningStartEarlier())
    fun morningStartLater() = applyMorningWindow(watchSettings.value.morningStartLater())
    fun morningEndEarlier() = applyMorningWindow(watchSettings.value.morningEndEarlier())
    fun morningEndLater() = applyMorningWindow(watchSettings.value.morningEndLater())
    fun setSilentNight(on: Boolean) = settings.setSilentNight(on)
    fun setChartsMorningOnly(on: Boolean) = settings.setChartsMorningOnly(on)

    private fun applyMorningWindow(window: Pair<Int, Int>?) {
        window ?: return
        settings.setMorning(watchSettings.value.morningEnabled, window.first, window.second)
    }

    // ---- Health Connect and profile ----
    val healthConnectAvailable: Boolean = HealthConnectRepository.isAvailable(application)
    val healthConnectConnected: StateFlow<Boolean> = HealthConnectRepository.connected
    val hrvWriteAllowed: StateFlow<Boolean> = HealthConnectRepository.hrvWriteAllowed
    val bloodPressureAllowed: StateFlow<Boolean> = HealthConnectRepository.bloodPressureAllowed
    val stepsAllowed: StateFlow<Boolean> = HealthConnectRepository.stepsAllowed
    val healthProfile: StateFlow<HealthConnectRepository.Profile> = HealthConnectRepository.profile
    val healthPermissions get() = HealthConnectRepository.permissions
    val bodyAllowed: StateFlow<Boolean> = HealthConnectRepository.bodyAllowed
    fun healthPermissionContract() = HealthConnectRepository.permissionContract()
    fun refreshHealthConnect() { viewModelScope.launch { HealthConnectRepository.refresh(app) } }

    val profile: StateFlow<ProfileSettings> = settings.profile
    fun setAge(age: Int) = settings.setAge(age)
    fun setSex(sex: String) = settings.setSex(sex)

    // ---- Google account and Drive backup ----
    val signedInUser: StateFlow<SignedInUser?> = GoogleDriveBackupManager.signedInAccount
        .map { acc -> acc?.let { SignedInUser(it.displayName, it.email) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly,
            GoogleDriveBackupManager.signedInAccount.value?.let { SignedInUser(it.displayName, it.email) })
    val avatar = GoogleDriveBackupManager.profileAvatar
    val autoSyncEnabled: StateFlow<Boolean> = GoogleDriveBackupManager.autoSyncEnabled
    val lastSyncedAtMs: StateFlow<Long> = GoogleDriveBackupManager.lastSyncedAtMs
    val lastSyncedCount: StateFlow<Int> = GoogleDriveBackupManager.lastSyncedCount
    val isSyncing: StateFlow<Boolean> = GoogleDriveBackupManager.isSyncing
    val pendingConsent: StateFlow<Intent?> = GoogleDriveBackupManager.pendingConsentIntent

    fun signInIntent(): Intent = GoogleDriveBackupManager.getSignInClient(app).signInIntent
    fun handleSignInResult(data: Intent?): Result<SignedInUser> =
        GoogleDriveBackupManager.handleSignInResult(app, data).map { SignedInUser(it.displayName, it.email) }
    fun signOut(onDone: () -> Unit) = GoogleDriveBackupManager.signOut(app, onDone)
    fun clearPendingConsent() = GoogleDriveBackupManager.clearPendingConsentIntent()
    fun setAutoSync(enabled: Boolean) = GoogleDriveBackupManager.setAutoSyncEnabled(app, enabled)

    suspend fun backUpNow(): Result<String> = GoogleDriveBackupManager.backupNow(app)
    suspend fun listDriveBackups(): Result<List<DriveBackupFile>> = GoogleDriveBackupManager.listBackups(app)
    suspend fun restoreFromDrive(backup: DriveBackupFile, merge: Boolean): Result<Int> =
        GoogleDriveBackupManager.downloadAndRestoreBackup(app, backup.id, merge = merge)

    // ---- Local JSON backups ----
    /** Saves a backup file; returns its file name, or null if it failed. */
    suspend fun exportLocalBackup(): String? = withContext(Dispatchers.IO) { MeasurementHistoryRepository.exportLocalBackup(app)?.first }

    /** The newest backup in Documents/PulseHRV as (file name, JSON), or null if there is none. */
    suspend fun latestLocalBackup(): Pair<String, String>? = withContext(Dispatchers.IO) {
        MeasurementHistoryRepository.listLocalBackups(app).firstOrNull()?.let { it.name to it.readText() }
    }

    /** Reads a JSON file the user picked. Throws if it can't be read. */
    suspend fun readPickedFile(uri: Uri): String? = withContext(Dispatchers.IO) {
        app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
    }

    /** What a backup holds: (number of readings, phone model it came from). */
    fun describeBackup(json: String): Pair<Int, String> {
        val snap = MeasurementHistoryRepository.parseBackupSnapshot(json)
        return (snap?.sessions?.size ?: 0) to (snap?.deviceModel ?: Build.MODEL)
    }

    /** Imports a backup; returns how many readings it brought in, or a negative number if the JSON is invalid. */
    suspend fun importLocalBackup(json: String, merge: Boolean): Int = withContext(Dispatchers.IO) {
        MeasurementHistoryRepository.importBackupSnapshotJson(json, merge = merge)
    }
}

/** "Never synced", "Today, 9:41 AM" or "Dec 8, 9:41 AM". */
internal fun formatLastSynced(atMs: Long, nowMs: Long = System.currentTimeMillis(), locale: Locale = Locale.getDefault()): String {
    if (atMs <= 0L) return "Never synced"
    val today = Calendar.getInstance().apply { timeInMillis = nowMs }
    val synced = Calendar.getInstance().apply { timeInMillis = atMs }
    val isToday = today.get(Calendar.YEAR) == synced.get(Calendar.YEAR) &&
        today.get(Calendar.DAY_OF_YEAR) == synced.get(Calendar.DAY_OF_YEAR)
    return if (isToday) "Today, ${SimpleDateFormat("h:mm a", locale).format(Date(atMs))}"
    else SimpleDateFormat("MMM d, h:mm a", locale).format(Date(atMs))
}

/** Keeps only digits, at most 3, from what the user typed in the Age box. */
internal fun cleanAgeInput(typed: String): String = typed.filter { it.isDigit() }.take(3)
