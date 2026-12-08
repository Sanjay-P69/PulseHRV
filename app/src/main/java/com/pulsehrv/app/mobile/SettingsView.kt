package com.pulsehrv.app.mobile

import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsView(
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
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Measurement, sync and backup, about",
                    style = MaterialTheme.typography.labelMedium,
                    color = HealthColors.subtitleColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        item {
            Text("Measurement", color = HealthColors.teal, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        }
        // 0A. AUTO-READING INTERVAL SELECTOR
        item {
            val prefs = remember { context.getSharedPreferences("pulse_prefs", android.content.Context.MODE_PRIVATE) }
            var intervalMode by remember { mutableStateOf(prefs.getString("auto_interval_mode", "1H") ?: "1H") }
            val intervals = listOf(
                "30M" to "30 Min (Heavy)",
                "1H" to "1 Hour (Rec.)",
                "2H" to "2 Hours (Saver)",
                "NIGHT" to "Night Only"
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = HealthColors.cardBackground,
                border = BorderStroke(1.dp, HealthColors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Auto-Reading Interval",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = HealthColors.titleColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = when (intervalMode) {
                            "30M" -> "Every 30 min • Heavy on Watch battery"
                            "2H" -> "Every 2 hours • Extended Watch battery"
                            "NIGHT" -> "11:00 PM – 6:00 AM only • Max battery"
                            else -> "Top of every hour • Balanced battery"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = HealthColors.subtitleColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        intervals.forEach { (key, label) ->
                            val selected = intervalMode == key
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) Color(0xFF1F6F5B) else HealthColors.innerSurface)
                                    .border(1.dp, if (selected) HealthColors.teal else HealthColors.cardBorder, RoundedCornerShape(10.dp))
                                    .clickable {
                                        intervalMode = key
                                        prefs.edit().putString("auto_interval_mode", key).apply()
                                        com.google.android.gms.wearable.Wearable.getNodeClient(context).connectedNodes
                                            .addOnSuccessListener { nodes ->
                                                nodes.forEach { node ->
                                                    com.google.android.gms.wearable.Wearable.getMessageClient(context)
                                                        .sendMessage(node.id, "/set_auto_interval", key.toByteArray())
                                                }
                                            }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else HealthColors.subtitleColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // 0A2. BEAT FILTER (advanced): artifact tolerance and successive-difference cap, sent to the watch
        item {
            val prefs = remember { context.getSharedPreferences("pulse_prefs", android.content.Context.MODE_PRIVATE) }
            var tolerance by remember { mutableStateOf(prefs.getInt("beat_filter_tolerance_pct", 25)) }
            var cap by remember { mutableStateOf(prefs.getInt("beat_filter_cap_ms", 0)) }
            fun push(t: Int, c: Int) {
                tolerance = t; cap = c
                prefs.edit().putInt("beat_filter_tolerance_pct", t).putInt("beat_filter_cap_ms", c).apply()
                com.google.android.gms.wearable.Wearable.getNodeClient(context).connectedNodes
                    .addOnSuccessListener { nodes ->
                        nodes.forEach { node ->
                            com.google.android.gms.wearable.Wearable.getMessageClient(context)
                                .sendMessage(node.id, "/set_beat_filter", "$t|$c".toByteArray())
                        }
                    }
            }
            @Composable
            fun ChipRow(options: List<Pair<Int, String>>, selected: Int, onPick: (Int) -> Unit) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { (v, label) ->
                        val sel = v == selected
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) Color(0xFF1F6F5B) else HealthColors.innerSurface)
                                .border(1.dp, if (sel) HealthColors.teal else HealthColors.cardBorder, RoundedCornerShape(10.dp))
                                .clickable { onPick(v) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(label, fontSize = 12.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                color = if (sel) Color.White else HealthColors.subtitleColor)
                        }
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = HealthColors.cardBackground,
                border = BorderStroke(1.dp, HealthColors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Beat filter (advanced)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = HealthColors.titleColor)
                    Text("Filter tolerance", color = HealthColors.bodyColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    ChipRow(listOf(20 to "20%", 25 to "25% (default)", 30 to "30%"), tolerance) { push(it, cap) }
                    Text("Higher keeps more natural beat-to-beat swings; lower removes more noise.", color = HealthColors.subtitleColor, fontSize = 12.sp)
                    Text("Beat-difference cap", color = HealthColors.bodyColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    ChipRow(listOf(150 to "150 ms", 250 to "250 ms", 0 to "Off (default)"), cap) { push(tolerance, it) }
                    Text("A cap limits how much one big beat jump can raise RMSSD; Off counts every jump that passed the filter.", color = HealthColors.subtitleColor, fontSize = 12.sp)
                }
            }
        }

        // 0A3. MORNING READING: optional 1-minute reading on waking, inside a time window
        item {
            val prefs = remember { context.getSharedPreferences("pulse_prefs", android.content.Context.MODE_PRIVATE) }
            var enabled by remember { mutableStateOf(prefs.getBoolean("morning_enabled", false)) }
            var start by remember { mutableStateOf(prefs.getInt("morning_start_hour", 6)) }
            var end by remember { mutableStateOf(prefs.getInt("morning_end_hour", 9)) }
            fun push(e: Boolean, s: Int, en: Int) {
                enabled = e; start = s; end = en
                prefs.edit().putBoolean("morning_enabled", e).putInt("morning_start_hour", s).putInt("morning_end_hour", en).apply()
                com.google.android.gms.wearable.Wearable.getNodeClient(context).connectedNodes
                    .addOnSuccessListener { nodes ->
                        nodes.forEach { node ->
                            com.google.android.gms.wearable.Wearable.getMessageClient(context)
                                .sendMessage(node.id, "/set_morning", "${if (e) 1 else 0}|$s|$en".toByteArray())
                        }
                    }
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = HealthColors.cardBackground,
                border = BorderStroke(1.dp, HealthColors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Morning reading", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = HealthColors.titleColor)
                            Text("A 1-minute reading the first time you put the watch on after waking. Once you have 3 or more, your baseline uses morning readings.",
                                color = HealthColors.subtitleColor, fontSize = 12.sp)
                        }
                        Switch(checked = enabled, onCheckedChange = { push(it, start, end) })
                    }
                    if (enabled) {
                        Text("Window", color = HealthColors.bodyColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        @Composable
                        fun Stepper(label: String, value: Int, onMinus: () -> Unit, onPlus: () -> Unit) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(label, color = HealthColors.subtitleColor, fontSize = 13.sp, modifier = Modifier.width(48.dp))
                                TextButton(onClick = onMinus) { Text("−", fontSize = 18.sp) }
                                Text("%02d:00".format(value), color = HealthColors.bodyColor, fontWeight = FontWeight.SemiBold)
                                TextButton(onClick = onPlus) { Text("+", fontSize = 18.sp) }
                            }
                        }
                        Stepper("From", start, { if (start > 0) push(enabled, start - 1, end) }, { if (start + 1 < end) push(enabled, start + 1, end) })
                        Stepper("To", end, { if (end - 1 > start) push(enabled, start, end - 1) }, { if (end < 24) push(enabled, start, end + 1) })
                    }
                }
            }
        }

        // 0. HOURLY TRIGGER SOURCE (Mobile Slave-Watch vs Watch Standalone)
        item {
            val prefs = remember { context.getSharedPreferences("pulse_prefs", android.content.Context.MODE_PRIVATE) }
            var triggerSource by remember { mutableStateOf(prefs.getString("hourly_trigger_source", "MOBILE") ?: "MOBILE") }
            val sendSourceToWatch = { src: String ->
                triggerSource = src
                prefs.edit().putString("hourly_trigger_source", src).apply()
                com.google.android.gms.wearable.Wearable.getNodeClient(context).connectedNodes
                    .addOnSuccessListener { nodes ->
                        nodes.forEach { node ->
                            com.google.android.gms.wearable.Wearable.getMessageClient(context)
                                .sendMessage(node.id, "/set_hourly_trigger_source", src.toByteArray())
                        }
                    }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = HealthColors.cardBackground,
                border = BorderStroke(1.dp, HealthColors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Auto-Reading Trigger",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = HealthColors.titleColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (triggerSource == "MOBILE") "Mobile governs Watch (max Watch battery)" else "Watch triggers standalone (works offline)",
                        style = MaterialTheme.typography.bodySmall,
                        color = HealthColors.subtitleColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("MOBILE" to "Mobile (Max Battery)", "WATCH" to "Watch (Standalone)").forEach { (key, label) ->
                            val selected = triggerSource == key
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) Color(0xFF1F6F5B) else HealthColors.innerSurface)
                                    .border(1.dp, if (selected) HealthColors.teal else HealthColors.cardBorder, RoundedCornerShape(10.dp))
                                    .clickable { sendSourceToWatch(key) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else HealthColors.subtitleColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // 1. GOOGLE ACCOUNT SIGN-IN CARD
        item {
            Text("Health Connect", color = HealthColors.teal, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        }
        item {
            val hcConnected by HealthConnectRepository.connected.collectAsState()
            val hcScope = rememberCoroutineScope()
            val hcAvailable = remember { HealthConnectRepository.isAvailable(context) }
            val hcLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                HealthConnectRepository.permissionContract()
            ) { _ -> hcScope.launch { HealthConnectRepository.refresh(context) } }
            LaunchedEffect(Unit) { HealthConnectRepository.refresh(context) }
            Surface(shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Sleep and workouts from Samsung Health", color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(
                        when {
                            !hcAvailable -> "Health Connect isn't installed or needs an update on this phone. Install it from the Play Store, then come back."
                            hcConnected -> "Connected. Night recovery uses your real sleep times and workouts appear in the daily summary. In Samsung Health, turn on sharing to Health Connect for Sleep and Exercise."
                            else -> "Let PulseHRV read sleep and exercise sessions (read only). In Samsung Health, also turn on sharing to Health Connect."
                        },
                        color = HealthColors.bodyColor, fontSize = 14.sp
                    )
                    if (hcAvailable && !hcConnected) {
                        Button(
                            onClick = { hcLauncher.launch(HealthConnectRepository.permissions) },
                            colors = ButtonDefaults.buttonColors(containerColor = HealthColors.teal, contentColor = HealthColors.onAccent),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Connect Health Connect", fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }
        // Profile for calorie estimates: weight and height from Health Connect, age and sex entered once here
        item {
            val hcConnected by HealthConnectRepository.connected.collectAsState()
            val hcProfile by HealthConnectRepository.profile.collectAsState()
            val pScope = rememberCoroutineScope()
            val bodyLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                HealthConnectRepository.permissionContract()
            ) { _ -> pScope.launch { HealthConnectRepository.refresh(context) } }
            val prefs = remember { context.getSharedPreferences("pulse_prefs", android.content.Context.MODE_PRIVATE) }
            var ageText by remember { mutableStateOf(prefs.getInt(UserProfile.PREF_AGE, 0).takeIf { it > 0 }?.toString() ?: "") }
            var sex by remember { mutableStateOf(prefs.getString(UserProfile.PREF_SEX, "") ?: "") }
            Surface(shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your profile (for exercise calories)", color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(
                        "Weight: ${hcProfile.weightKg?.let { "%.1f kg".format(it) + " · from Health Connect" } ?: "not available"}\n" +
                            "Height: ${hcProfile.heightCm?.let { "${it.toInt()} cm · from Health Connect" } ?: "not available"}",
                        color = HealthColors.bodyColor, fontSize = 14.sp
                    )
                    if (hcConnected && (hcProfile.weightKg == null || hcProfile.heightCm == null)) {
                        OutlinedButton(onClick = { bodyLauncher.launch(HealthConnectRepository.permissions) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Allow weight and height", color = HealthColors.teal)
                        }
                    }
                    Text("Health Connect has no age or sex, so enter them once:", color = HealthColors.subtitleColor, fontSize = 13.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = ageText,
                            onValueChange = { v ->
                                ageText = v.filter { it.isDigit() }.take(3)
                                prefs.edit().putInt(UserProfile.PREF_AGE, ageText.toIntOrNull() ?: 0).apply()
                            },
                            label = { Text("Age") },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                            modifier = Modifier.width(96.dp)
                        )
                        listOf("M" to "Male", "F" to "Female").forEach { (key, label) ->
                            FilterChip(
                                selected = sex == key,
                                onClick = { sex = key; prefs.edit().putString(UserProfile.PREF_SEX, key).apply() },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }
        item {
            Text("Sync and backup", color = HealthColors.teal, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        }
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = HealthColors.cardBackground,
                border = BorderStroke(1.dp, HealthColors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Google Account",
                        style = MaterialTheme.typography.titleMedium,
                        color = HealthColors.titleColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    val currentAcc = account
                    if (currentAcc == null) {
                        Text(
                            text = "Sign in with Google to back up and restore your PulseHRV history on Google Drive",
                            style = MaterialTheme.typography.bodyMedium,
                            color = HealthColors.bodyColor
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                signInLauncher.launch(GoogleDriveBackupManager.getSignInClient(context).signInIntent)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HealthColors.neutral,
                                contentColor = Color(0xFF042F4B)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Sign in with Google",
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (avatar != null) {
                                Image(
                                    bitmap = avatar!!,
                                    contentDescription = "Profile photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .border(1.dp, HealthColors.optimal.copy(alpha = 0.6f), CircleShape)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(HealthColors.innerSurface)
                                        .border(1.dp, HealthColors.cardBorder, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = (currentAcc.displayName ?: currentAcc.email ?: "G")
                                            .first().uppercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = HealthColors.neutral
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = currentAcc.displayName ?: "Google User",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = HealthColors.titleColor,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(HealthColors.optimal.copy(alpha = 0.16f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "Connected",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                            color = HealthColors.optimal,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                Text(
                                    text = currentAcc.email ?: "",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = HealthColors.subtitleColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            OutlinedButton(
                                onClick = {
                                    GoogleDriveBackupManager.signOut(context) {
                                        onShowMessage("Signed out of Google")
                                    }
                                },
                                border = BorderStroke(1.dp, HealthColors.cardBorder),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "Sign Out",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HealthColors.strained,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. GOOGLE DRIVE SYNC & BACKUP CARD
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = HealthColors.cardBackground,
                border = BorderStroke(1.dp, HealthColors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Google Drive Sync & Backup",
                                style = MaterialTheme.typography.titleMedium,
                                color = HealthColors.titleColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Last synced: $syncTimeStr • ${if (lastSyncedAtMs > 0L) lastSyncedCount else sessionsCount} sessions",
                                style = MaterialTheme.typography.labelMedium,
                                color = HealthColors.subtitleColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = HealthColors.neutral
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = null,
                                tint = if (lastSyncedAtMs > 0L) HealthColors.optimal else HealthColors.captionColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(HealthColors.innerSurface)
                            .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Sync",
                                style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
                                color = HealthColors.titleColor,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "Auto-backup new readings to Google Drive",
                                style = MaterialTheme.typography.labelSmall,
                                color = HealthColors.subtitleColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Switch(
                            checked = autoSyncEnabled,
                            onCheckedChange = { enabled ->
                                GoogleDriveBackupManager.setAutoSyncEnabled(context, enabled)
                                if (enabled && account == null) {
                                    onShowMessage("Auto-Sync enabled. Sign in with Google above to start backing up.")
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = {
                            scope.launch {
                                val res = GoogleDriveBackupManager.backupNow(context)
                                res.onSuccess { fileName ->
                                    onShowMessage("Backed up $sessionsCount sessions to Drive ($fileName)")
                                }.onFailure { err ->
                                    onShowMessage(err.message ?: "Backup failed")
                                }
                            }
                        },
                        enabled = !isSyncing && account != null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HealthColors.neutral,
                            contentColor = Color(0xFF042F4B),
                            disabledContainerColor = HealthColors.innerSurface,
                            disabledContentColor = HealthColors.captionColor
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Backup,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isSyncing) "Backing Up..." else "Back Up Now",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // 3. DATA RESTORE & LOCAL FALLBACK CARD
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = HealthColors.cardBackground,
                border = BorderStroke(1.dp, HealthColors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Data Restore & Local Fallback",
                        style = MaterialTheme.typography.titleMedium,
                        color = HealthColors.titleColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Restore snapshots from Google Drive or manage offline JSON backups in Documents/PulseHRV.",
                        style = MaterialTheme.typography.bodySmall,
                        color = HealthColors.subtitleColor
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = {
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
                        border = BorderStroke(1.dp, HealthColors.neutral.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDownload,
                            contentDescription = null,
                            tint = HealthColors.neutral,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Restore from Google Drive",
                            color = HealthColors.neutral,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val exported = MeasurementHistoryRepository.exportLocalBackup(context)
                                if (exported != null) {
                                    onShowMessage("Saved to Documents/PulseHRV/${exported.first}")
                                } else {
                                    onShowMessage("Local JSON export failed")
                                }
                            },
                            border = BorderStroke(1.dp, HealthColors.cardBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SaveAlt,
                                contentDescription = null,
                                tint = HealthColors.teal,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Export Local JSON",
                                style = MaterialTheme.typography.labelSmall,
                                color = HealthColors.titleColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                localBackups = MeasurementHistoryRepository.listLocalBackups(context)
                                if (localBackups.isNotEmpty()) {
                                    val latest = localBackups.first()
                                    selectedLocalJson = latest.readText()
                                    selectedLocalName = latest.name
                                    showLocalImportDialog = true
                                } else {
                                    openJsonLauncher.launch(arrayOf("application/json", "*/*"))
                                }
                            },
                            border = BorderStroke(1.dp, HealthColors.cardBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = HealthColors.neutral,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Import Local JSON",
                                style = MaterialTheme.typography.labelSmall,
                                color = HealthColors.titleColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        item {
            Text("About", color = HealthColors.teal, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        }
        item {
            Surface(shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("PulseHRV", color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text("Heart rate variability from your Galaxy Watch, compared with your own 7‑day normal.", color = HealthColors.bodyColor, fontSize = 14.sp)
                    Text("Wellness guidance, not a medical device. See a doctor about symptoms.", color = HealthColors.captionColor, fontSize = 13.sp)
                }
            }
        }
    }

    // GOOGLE DRIVE RESTORE DIALOG
    if (showDriveRestoreDialog) {
        AlertDialog(
            onDismissRequest = {
                showDriveRestoreDialog = false
                selectedDriveBackup = null
            },
            containerColor = HealthColors.cardBackground,
            title = {
                Text(
                    text = if (selectedDriveBackup == null) "Google Drive Backups" else "Restore Strategy",
                    color = HealthColors.titleColor,
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                if (selectedDriveBackup == null) {
                    if (isLoadingDriveList) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = HealthColors.neutral)
                        }
                    } else if (driveBackups.isEmpty()) {
                        Text(
                            text = "No PulseHRV backups found in your Google Drive app folder yet.",
                            color = HealthColors.bodyColor,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            driveBackups.take(8).forEach { item ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(HealthColors.innerSurface)
                                        .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(10.dp))
                                        .clickable { selectedDriveBackup = item }
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = HealthColors.titleColor,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.deviceModel} • ${item.sessionCount} sessions • ${item.createdTime.take(16).replace('T', ' ')}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HealthColors.subtitleColor,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val chosen = selectedDriveBackup!!
                    Text(
                        text = "Restore ${chosen.sessionCount} sessions from ${chosen.name} (${chosen.deviceModel})?",
                        color = HealthColors.bodyColor,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                if (selectedDriveBackup != null) {
                    val chosen = selectedDriveBackup!!
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                showDriveRestoreDialog = false
                                selectedDriveBackup = null
                                scope.launch {
                                    val res = GoogleDriveBackupManager.downloadAndRestoreBackup(context, chosen.id, merge = true)
                                    res.onSuccess { count ->
                                        onShowMessage("Merged $count sessions from Google Drive")
                                    }.onFailure { err ->
                                        onShowMessage(err.message ?: "Restore failed")
                                    }
                                }
                            }
                        ) {
                            Text("Merge", color = HealthColors.neutral, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(
                            onClick = {
                                showDriveRestoreDialog = false
                                selectedDriveBackup = null
                                scope.launch {
                                    val res = GoogleDriveBackupManager.downloadAndRestoreBackup(context, chosen.id, merge = false)
                                    res.onSuccess { count ->
                                        onShowMessage("Replaced all data with $count sessions from Drive")
                                    }.onFailure { err ->
                                        onShowMessage(err.message ?: "Restore failed")
                                    }
                                }
                            }
                        ) {
                            Text("Replace All Data", color = HealthColors.strained, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDriveRestoreDialog = false
                        selectedDriveBackup = null
                    }
                ) {
                    Text("Close", color = HealthColors.subtitleColor)
                }
            }
        )
    }

    // LOCAL JSON IMPORT DIALOG
    if (showLocalImportDialog && selectedLocalJson != null) {
        val snap = MeasurementHistoryRepository.parseBackupSnapshot(selectedLocalJson!!)
        AlertDialog(
            onDismissRequest = {
                showLocalImportDialog = false
                selectedLocalJson = null
            },
            containerColor = HealthColors.cardBackground,
            title = {
                Text(
                    text = "Import Local Backup",
                    color = HealthColors.titleColor,
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "$selectedLocalName (${snap?.sessions?.size ?: 0} sessions, ${snap?.deviceModel ?: Build.MODEL})",
                        color = HealthColors.bodyColor,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Choose Merge (keep existing + add missing) or Replace All Data.",
                        color = HealthColors.subtitleColor,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            val count = MeasurementHistoryRepository.importBackupSnapshotJson(selectedLocalJson!!, merge = true)
                            showLocalImportDialog = false
                            selectedLocalJson = null
                            onShowMessage(if (count >= 0) "Merged $count sessions from local JSON" else "Invalid JSON backup")
                        }
                    ) {
                        Text("Merge", color = HealthColors.neutral, fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(
                        onClick = {
                            val count = MeasurementHistoryRepository.importBackupSnapshotJson(selectedLocalJson!!, merge = false)
                            showLocalImportDialog = false
                            selectedLocalJson = null
                            onShowMessage(if (count >= 0) "Replaced data with $count sessions" else "Invalid JSON backup")
                        }
                    ) {
                        Text("Replace All Data", color = HealthColors.strained, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showLocalImportDialog = false
                        selectedLocalJson = null
                    }
                ) {
                    Text("Cancel", color = HealthColors.subtitleColor)
                }
            }
        )
    }
}
