package com.pulsehrv.app.mobile.ui.settings

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsehrv.app.mobile.DriveBackupFile
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.ui.common.BackBar
import com.pulsehrv.app.mobile.ui.common.BigTitle
import kotlinx.coroutines.launch


private enum class Page(val title: String) { MORNING("Morning reading"), WATCH("Galaxy Watch"), HEALTH("Sleep and workouts"), DRIVE("Google Drive"), COPY("A copy on this phone"), PROFILE("Age and sex"), NUMBERS("Beat settings"), ABOUT("PulseHRV"),
    MY_WATCH("My watch"), BATTERY("Watch battery"), WORKOUTS("Workout apps"),
    TODAY("Customise Today"), LINES("Average lines") }

/**
 * Settings: one grouped list in plain words; details open on their own page. The cards of each page live in their own files.
 * This screen only draws [SettingsViewModel]'s state and passes taps to it; it also owns the snackbar
 * wording and the Android pickers/permission prompts, which need a screen to launch from.
 */
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    sessionsCount: Int,
    isConnected: Boolean = false,
    onReconnect: () -> Unit = {},
    onShowMessage: (String) -> Unit,
    onPageOpen: (Boolean) -> Unit = {},
    viewModel: SettingsViewModel = viewModel()
) {
    val scope = rememberCoroutineScope()

    val watchSettings by viewModel.watchSettings.collectAsState()
    val profile by viewModel.profile.collectAsState()
    val hcConnected by viewModel.healthConnectConnected.collectAsState()
    val hrvWrite by viewModel.hrvWriteAllowed.collectAsState()
    val pressureAllowed by viewModel.bloodPressureAllowed.collectAsState()
    val stepsAllowed by viewModel.stepsAllowed.collectAsState()
    val hcProfile by viewModel.healthProfile.collectAsState()
    val bodyAllowed by viewModel.bodyAllowed.collectAsState()

    val user by viewModel.signedInUser.collectAsState()
    val avatar by viewModel.avatar.collectAsState()
    val autoSyncEnabled by viewModel.autoSyncEnabled.collectAsState()
    val lastSyncedAtMs by viewModel.lastSyncedAtMs.collectAsState()
    val lastSyncedCount by viewModel.lastSyncedCount.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val pendingConsent by viewModel.pendingConsent.collectAsState()

    // The Age box keeps exactly what was typed (e.g. "0"); the saved value is the number.
    var ageText by remember { mutableStateOf(profile.age.takeIf { it > 0 }?.toString() ?: "") }

    var showDriveRestoreDialog by remember { mutableStateOf(false) }
    var driveBackups by remember { mutableStateOf<List<DriveBackupFile>>(emptyList()) }
    var isLoadingDriveList by remember { mutableStateOf(false) }
    var selectedDriveBackup by remember { mutableStateOf<DriveBackupFile?>(null) }

    var showLocalImportDialog by remember { mutableStateOf(false) }
    var selectedLocalJson by remember { mutableStateOf<String?>(null) }
    var selectedLocalName by remember { mutableStateOf("") }

    val healthPermissionLauncher = rememberLauncherForActivityResult(
        viewModel.healthPermissionContract()
    ) { _ -> viewModel.refreshHealthConnect() }
    LaunchedEffect(Unit) { viewModel.refreshHealthConnect() }

    val signInLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.handleSignInResult(result.data)
            .onSuccess { u -> onShowMessage("Signed in as ${u.email ?: u.displayName}") }
            .onFailure { err -> onShowMessage(err.message ?: "Google Sign-In cancelled") }
    }

    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.clearPendingConsent()
        if (result.resultCode == Activity.RESULT_OK) {
            onShowMessage("Google Drive permission granted. Tap Back Up Now or Restore.")
        }
    }

    val openJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) scope.launch {
            try {
                val json = viewModel.readPickedFile(uri)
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
        pendingConsent?.let { consentLauncher.launch(it) }
    }

    val syncTimeStr = remember(lastSyncedAtMs) { formatLastSynced(lastSyncedAtMs) }

    var page by rememberSaveable { mutableStateOf<Page?>(null) }
    var group by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(page, group) { onPageOpen(page != null || group != null) }
    val open = page
    val place = androidx.compose.foundation.lazy.rememberLazyListState() // back from a page returns to the same row
    val context = androidx.compose.ui.platform.LocalContext.current
    val setup by remember { com.pulsehrv.app.mobile.data.AppSetup.state(context) }.collectAsState()
    val groupPlace = key(group) { androidx.compose.foundation.lazy.rememberLazyListState() }
    val list: @Composable (Modifier) -> Unit = { m ->
        SettingsList(
            setup, watchSettings, isConnected, hcConnected, if (user == null) "Not signed in" else if (lastSyncedAtMs > 0L) "Last backup: $syncTimeStr" else "No backup yet", m,
            onInterval = viewModel::setIntervalMode, onSilentNight = viewModel::setSilentNight, onMorningCharts = viewModel::setChartsMorningOnly, onOpen = { page = Page.entries[it] },
            place = if (group == null) place else groupPlace, group = group, onGroup = { group = it }
        )
    }
    if (open == null && group == null) list(modifier)
    else if (open == null) Column(modifier.fillMaxSize()) {
        androidx.activity.compose.BackHandler { group = null }
        BackBar("Settings", { group = null })
        list(Modifier.weight(1f))
    } else Column(modifier.fillMaxSize()) {
        androidx.activity.compose.BackHandler { page = null }
        BackBar(group?.let { GROUPS[it] } ?: "Settings", { page = null })
        val scrolled = androidx.compose.foundation.lazy.rememberLazyListState()
        LazyColumn(state = scrolled, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BigTitle(open.title, Modifier.padding(start = 4.dp, bottom = 4.dp)) }
            when (open) {
                Page.MORNING -> item { MorningReadingCard(
                    enabled = watchSettings.morningEnabled, start = watchSettings.morningStartHour, end = watchSettings.morningEndHour,
                    onEnabledChange = viewModel::setMorningEnabled, onStartEarlier = viewModel::morningStartEarlier, onStartLater = viewModel::morningStartLater,
                    onEndEarlier = viewModel::morningEndEarlier, onEndLater = viewModel::morningEndLater) }
                Page.WATCH -> item { WatchPage(isConnected, onReconnect) }
                Page.HEALTH -> item {
            HealthConnectCard(
                available = viewModel.healthConnectAvailable,
                connected = hcConnected,
                hrvWriteAllowed = hrvWrite,
                bloodPressureAllowed = pressureAllowed, stepsAllowed = stepsAllowed,
                onRequestPermissions = { healthPermissionLauncher.launch(viewModel.healthPermissions) }
            )
                }
                Page.PROFILE -> item {
            ProfileCard(
                weightKg = hcProfile.weightKg,
                heightCm = hcProfile.heightCm,
                connected = hcConnected,
                allowed = bodyAllowed,
                ageText = ageText,
                sex = profile.sex,
                onAgeTextChange = { typed ->
                    ageText = cleanAgeInput(typed)
                    viewModel.setAge(ageText.toIntOrNull() ?: 0)
                },
                onSexChange = viewModel::setSex,
                onRequestPermissions = { healthPermissionLauncher.launch(viewModel.healthPermissions) }
            )
                }
                Page.DRIVE -> {
                    item {
            GoogleAccountCard(
                user = user,
                avatar = avatar,
                onSignIn = { signInLauncher.launch(viewModel.signInIntent()) },
                onSignOut = { viewModel.signOut { onShowMessage("Signed out of Google") } }
            )
                    }
                    item {
            DriveSyncCard(
                syncTimeText = syncTimeStr,
                hasSynced = lastSyncedAtMs > 0L,
                shownSessionCount = if (lastSyncedAtMs > 0L) lastSyncedCount else sessionsCount,
                isSyncing = isSyncing,
                autoSyncEnabled = autoSyncEnabled,
                canBackUp = !isSyncing && user != null,
                onAutoSyncChange = { enabled ->
                    viewModel.setAutoSync(enabled)
                    if (enabled && user == null) {
                        onShowMessage("Auto-Sync enabled. Sign in with Google above to start backing up.")
                    }
                },
                onBackUpNow = {
                    scope.launch {
                        viewModel.backUpNow()
                            .onSuccess { fileName -> onShowMessage("Backed up $sessionsCount sessions to Drive ($fileName)") }
                            .onFailure { err -> onShowMessage(err.message ?: "Backup failed") }
                    }
                }
            )
                    }
                    item { RestoreFromDriveButton(
                onRestoreFromDrive = {
                    if (user == null) {
                        onShowMessage("Sign in with Google first to browse Drive backups.")
                    } else {
                        showDriveRestoreDialog = true
                        isLoadingDriveList = true
                        scope.launch {
                            val res = viewModel.listDriveBackups()
                            isLoadingDriveList = false
                            res.onSuccess { list -> driveBackups = list }
                                .onFailure { err -> onShowMessage(err.message ?: "Could not load Drive backups") }
                        }
                    }
                }
                    ) }
                }
                Page.COPY -> item { LocalCopyCard(
                onExportLocal = {
                    scope.launch {
                        val fileName = viewModel.exportLocalBackup()
                        onShowMessage(if (fileName != null) "Saved to Documents/PulseHRV/$fileName" else "The backup file could not be saved")
                    }
                },
                onImportLocal = {
                    scope.launch {
                        val latest = runCatching { viewModel.latestLocalBackup() }.getOrNull()
                        if (latest != null) {
                            selectedLocalName = latest.first
                            selectedLocalJson = latest.second
                            showLocalImportDialog = true
                        } else {
                            openJsonLauncher.launch(arrayOf("application/json", "*/*"))
                        }
                    }
                }
            ) }
                Page.NUMBERS -> {
                    item { Text("These change your numbers. The standard choices suit most people.", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(horizontal = 4.dp)) }
                    item { BeatSourceCard(watchSettings.beatSource, viewModel::setBeatSource) }
                    item { BeatFilterCard(watchSettings.beatFilterTolerancePct, watchSettings.beatFilterCapMs, viewModel::setBeatFilter) }
                }
                Page.ABOUT -> item { AboutCard() }
                Page.TODAY -> item { CustomiseTodayPage { scrolled.dispatchRawDelta(it) } }
                Page.LINES -> item { AverageLinesPage() }
                Page.MY_WATCH -> item { MyWatchPage(setup, isConnected) }
                Page.BATTERY -> item { BatteryPage(setup) }
                Page.WORKOUTS -> item { WorkoutAppsPage(setup, onAllowHealth = { healthPermissionLauncher.launch(viewModel.healthPermissions) }) }
            }
        }
    }

    if (showDriveRestoreDialog) {
        val closeDialog = {
            showDriveRestoreDialog = false
            selectedDriveBackup = null
        }
        fun restore(chosen: DriveBackupFile, merge: Boolean) {
            closeDialog()
            scope.launch {
                viewModel.restoreFromDrive(chosen, merge)
                    .onSuccess { count ->
                        onShowMessage(if (merge) "Merged $count sessions from Google Drive" else "Replaced all data with $count sessions from Drive")
                    }
                    .onFailure { err -> onShowMessage(err.message ?: "Restore failed") }
            }
        }
        DriveRestoreDialog(
            isLoading = isLoadingDriveList,
            backups = driveBackups,
            chosen = selectedDriveBackup,
            onChoose = { selectedDriveBackup = it },
            onMerge = { restore(it, merge = true) },
            onReplace = { restore(it, merge = false) },
            onDismiss = closeDialog
        )
    }

    val localJson = selectedLocalJson
    if (showLocalImportDialog && localJson != null) {
        val (count, device) = remember(localJson) { viewModel.describeBackup(localJson) }
        val closeDialog = {
            showLocalImportDialog = false
            selectedLocalJson = null
        }
        fun importBackup(merge: Boolean) {
            closeDialog()
            scope.launch {
                val imported = runCatching { viewModel.importLocalBackup(localJson, merge) }.getOrNull()
                onShowMessage(
                    when {
                        imported == null -> "The restore stopped before the end. Free some space and try again."
                        imported < 0 -> "This is not a PulseHRV backup file"
                        merge -> "Merged $imported readings from the backup file"
                        else -> "Replaced data with $imported readings"
                    }
                )
            }
        }
        LocalImportDialog(
            summary = "$selectedLocalName ($count sessions, $device)",
            onMerge = { importBackup(merge = true) },
            onReplace = { importBackup(merge = false) },
            onOther = { closeDialog(); openJsonLauncher.launch(arrayOf("application/json", "*/*")) },
            onDismiss = closeDialog
        )
    }
}

@Composable
private fun AboutCard() {
    Surface(shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("PulseHRV", color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold, fontSize = TypeScale.body)
            Text("Heart rate variability from your Galaxy Watch, compared with your own normal of the last 30 days.", color = HealthColors.bodyColor, fontSize = TypeScale.body)
            Text("Wellness guidance, not a medical device. See a doctor about symptoms.", color = HealthColors.captionColor, fontSize = TypeScale.caption)
            val context = androidx.compose.ui.platform.LocalContext.current
            val version = androidx.compose.runtime.remember {
                runCatching {
                    val info = context.packageManager.getPackageInfo(context.packageName, 0)
                    "Version ${info.versionName} (build ${androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info)})"
                }.getOrDefault("Version unknown")
            }
            Text(version, color = HealthColors.captionColor, fontSize = TypeScale.caption)
        }
    }
}
