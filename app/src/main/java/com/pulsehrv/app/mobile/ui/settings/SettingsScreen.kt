package com.pulsehrv.app.mobile.ui.settings

import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.DriveBackupFile
import com.pulsehrv.app.mobile.GoogleDriveBackupManager
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementHistoryRepository
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The Settings tab: Measurement, Health Connect, Sync and backup, About. Each section lives in its own file. */
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    sessionsCount: Int,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val account by GoogleDriveBackupManager.signedInAccount.collectAsState()
    val avatar by GoogleDriveBackupManager.profileAvatar.collectAsState()
    val autoSyncEnabled by GoogleDriveBackupManager.autoSyncEnabled.collectAsState()
    val lastSyncedAtMs by GoogleDriveBackupManager.lastSyncedAtMs.collectAsState()
    val lastSyncedCount by GoogleDriveBackupManager.lastSyncedCount.collectAsState()
    val isSyncing by GoogleDriveBackupManager.isSyncing.collectAsState()
    val pendingConsent by GoogleDriveBackupManager.pendingConsentIntent.collectAsState()

    var showDriveRestoreDialog by remember { mutableStateOf(false) }
    var driveBackups by remember { mutableStateOf<List<DriveBackupFile>>(emptyList()) }
    var isLoadingDriveList by remember { mutableStateOf(false) }
    var selectedDriveBackup by remember { mutableStateOf<DriveBackupFile?>(null) }

    var showLocalImportDialog by remember { mutableStateOf(false) }
    var localBackups by remember { mutableStateOf<List<File>>(emptyList()) }
    var selectedLocalJson by remember { mutableStateOf<String?>(null) }
    var selectedLocalName by remember { mutableStateOf("") }

    val signInLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val res = GoogleDriveBackupManager.handleSignInResult(context, result.data)
        res.onSuccess { acc ->
            onShowMessage("Signed in as ${acc.email ?: acc.displayName}")
        }.onFailure { err ->
            onShowMessage(err.message ?: "Google Sign-In cancelled")
        }
    }

    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        GoogleDriveBackupManager.clearPendingConsentIntent()
        if (result.resultCode == Activity.RESULT_OK) {
            onShowMessage("Google Drive permission granted. Tap Back Up Now or Restore.")
        }
    }

    val openJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                if (!json.isNullOrBlank()) {
                    selectedLocalJson = json
                    selectedLocalName = "Selected JSON file"
                    showLocalImportDialog = true
                }
            } catch (e: Exception) {
                onShowMessage("Failed to read file: ${e.message}")
            }
        }
    }

    LaunchedEffect(pendingConsent) {
        val intent = pendingConsent
        if (intent != null) {
            consentLauncher.launch(intent)
        }
    }

    val syncTimeStr = remember(lastSyncedAtMs) {
        if (lastSyncedAtMs <= 0L) {
            "Never synced"
        } else {
            val todayCal = java.util.Calendar.getInstance()
            val syncCal = java.util.Calendar.getInstance().apply { timeInMillis = lastSyncedAtMs }
            val isToday = todayCal.get(java.util.Calendar.YEAR) == syncCal.get(java.util.Calendar.YEAR) &&
                todayCal.get(java.util.Calendar.DAY_OF_YEAR) == syncCal.get(java.util.Calendar.DAY_OF_YEAR)
            val timePart = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(lastSyncedAtMs))
            if (isToday) "Today, $timePart" else SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(lastSyncedAtMs))
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 160.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = HealthColors.titleColor,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Measurement, sync and backup, about",
                    style = MaterialTheme.typography.labelMedium,
                    color = HealthColors.subtitleColor,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        item { SectionLabel("Measurement") }
        item { AutoReadingIntervalCard() }
        item { BeatFilterCard() }
        item { MorningReadingCard() }
        item { AutoReadingTriggerCard() }

        item { SectionLabel("Health Connect") }
        item { HealthConnectCard() }
        item { ProfileCard() }

        item { SectionLabel("Sync and backup") }
        item {
            GoogleAccountCard(
                user = account?.let { SignedInUser(it.displayName, it.email) },
                avatar = avatar,
                onSignIn = { signInLauncher.launch(GoogleDriveBackupManager.getSignInClient(context).signInIntent) },
                onSignOut = { GoogleDriveBackupManager.signOut(context) { onShowMessage("Signed out of Google") } }
            )
        }
        item {
            DriveSyncCard(
                syncTimeText = syncTimeStr,
                hasSynced = lastSyncedAtMs > 0L,
                shownSessionCount = if (lastSyncedAtMs > 0L) lastSyncedCount else sessionsCount,
                isSyncing = isSyncing,
                autoSyncEnabled = autoSyncEnabled,
                canBackUp = !isSyncing && account != null,
                onAutoSyncChange = { enabled ->
                    GoogleDriveBackupManager.setAutoSyncEnabled(context, enabled)
                    if (enabled && account == null) {
                        onShowMessage("Auto-Sync enabled. Sign in with Google above to start backing up.")
                    }
                },
                onBackUpNow = {
                    scope.launch {
                        val res = GoogleDriveBackupManager.backupNow(context)
                        res.onSuccess { fileName ->
                            onShowMessage("Backed up $sessionsCount sessions to Drive ($fileName)")
                        }.onFailure { err ->
                            onShowMessage(err.message ?: "Backup failed")
                        }
                    }
                }
            )
        }
        item {
            RestoreCard(
                onRestoreFromDrive = {
                    if (account == null) {
                        onShowMessage("Sign in with Google first to browse Drive backups.")
                    } else {
                        showDriveRestoreDialog = true
                        isLoadingDriveList = true
                        scope.launch {
                            val res = GoogleDriveBackupManager.listBackups(context)
                            isLoadingDriveList = false
                            res.onSuccess { list ->
                                driveBackups = list
                            }.onFailure { err ->
                                onShowMessage(err.message ?: "Could not load Drive backups")
                            }
                        }
                    }
                },
                onExportLocal = {
                    val exported = MeasurementHistoryRepository.exportLocalBackup(context)
                    if (exported != null) {
                        onShowMessage("Saved to Documents/PulseHRV/${exported.first}")
                    } else {
                        onShowMessage("Local JSON export failed")
                    }
                },
                onImportLocal = {
                    localBackups = MeasurementHistoryRepository.listLocalBackups(context)
                    if (localBackups.isNotEmpty()) {
                        val latest = localBackups.first()
                        selectedLocalJson = latest.readText()
                        selectedLocalName = latest.name
                        showLocalImportDialog = true
                    } else {
                        openJsonLauncher.launch(arrayOf("application/json", "*/*"))
                    }
                }
            )
        }

        item { SectionLabel("About") }
        item { AboutCard() }
    }

    if (showDriveRestoreDialog) {
        val closeDialog = {
            showDriveRestoreDialog = false
            selectedDriveBackup = null
        }
        DriveRestoreDialog(
            isLoading = isLoadingDriveList,
            backups = driveBackups,
            chosen = selectedDriveBackup,
            onChoose = { selectedDriveBackup = it },
            onMerge = { chosen ->
                closeDialog()
                scope.launch {
                    val res = GoogleDriveBackupManager.downloadAndRestoreBackup(context, chosen.id, merge = true)
                    res.onSuccess { count ->
                        onShowMessage("Merged $count sessions from Google Drive")
                    }.onFailure { err ->
                        onShowMessage(err.message ?: "Restore failed")
                    }
                }
            },
            onReplace = { chosen ->
                closeDialog()
                scope.launch {
                    val res = GoogleDriveBackupManager.downloadAndRestoreBackup(context, chosen.id, merge = false)
                    res.onSuccess { count ->
                        onShowMessage("Replaced all data with $count sessions from Drive")
                    }.onFailure { err ->
                        onShowMessage(err.message ?: "Restore failed")
                    }
                }
            },
            onDismiss = closeDialog
        )
    }

    val localJson = selectedLocalJson
    if (showLocalImportDialog && localJson != null) {
        val snap = MeasurementHistoryRepository.parseBackupSnapshot(localJson)
        val closeDialog = {
            showLocalImportDialog = false
            selectedLocalJson = null
        }
        LocalImportDialog(
            summary = "$selectedLocalName (${snap?.sessions?.size ?: 0} sessions, ${snap?.deviceModel ?: Build.MODEL})",
            onMerge = {
                val count = MeasurementHistoryRepository.importBackupSnapshotJson(localJson, merge = true)
                closeDialog()
                onShowMessage(if (count >= 0) "Merged $count sessions from local JSON" else "Invalid JSON backup")
            },
            onReplace = {
                val count = MeasurementHistoryRepository.importBackupSnapshotJson(localJson, merge = false)
                closeDialog()
                onShowMessage(if (count >= 0) "Replaced data with $count sessions" else "Invalid JSON backup")
            },
            onDismiss = closeDialog
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, color = HealthColors.teal, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun AboutCard() {
    Surface(shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("PulseHRV", color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text("Heart rate variability from your Galaxy Watch, compared with your own 7‑day normal.", color = HealthColors.bodyColor, fontSize = 14.sp)
            Text("Wellness guidance, not a medical device. See a doctor about symptoms.", color = HealthColors.captionColor, fontSize = 13.sp)
        }
    }
}
