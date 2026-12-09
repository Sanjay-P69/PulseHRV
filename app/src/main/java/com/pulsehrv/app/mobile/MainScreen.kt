package com.pulsehrv.app.mobile

import android.os.Bundle
import com.pulsehrv.app.mobile.ui.settings.SettingsScreen
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class PulseHrvNavTab {
    FEED, DATA, SETTINGS
}

@Composable
fun PulseHrvMainScreen() {
    val context = LocalContext.current
    val packet by TelemetryRepository.currentPacket.collectAsState()
    val history by TelemetryRepository.history.collectAsState()
    val connectionStatus by TelemetryRepository.connectionStatus.collectAsState()
    val isConnected by TelemetryRepository.isConnected.collectAsState()
    val sessions by MeasurementHistoryRepository.sessions.collectAsState()

    var activeTab by remember { mutableStateOf(PulseHrvNavTab.FEED) }
    var showAllParametersDialog by remember { mutableStateOf(false) }
    var selectedModalSessionIndex by remember { mutableIntStateOf(0) }
    var showActivityPromptDialog by remember { mutableStateOf(false) }
    var sessionPendingDelete by remember { mutableStateOf<MeasurementSession?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val feedListState = rememberLazyListState()
    val isWatchCharging = packet.isCharging || packet.hardwareState == "CHARGING"

    // Synchronized countdown for Red Heart Button
    var localMeasuring by remember { mutableStateOf(false) }
    var localRemainingSeconds by remember { mutableIntStateOf(180) }
    var overlayHidden by remember { mutableStateOf(false) }
    LaunchedEffect(localMeasuring) { if (localMeasuring) overlayHidden = false }

    // Start requested from the phone, not yet confirmed by the watch.
    var awaitingStart by remember { mutableStateOf(false) }
    LaunchedEffect(awaitingStart) {
        if (awaitingStart) {
            snackbarHostState.currentSnackbarData?.dismiss()
            launch { snackbarHostState.showSnackbar("Starting reading on the watch…") }
            delay(15_000L)
            if (awaitingStart) {
                awaitingStart = false
                TelemetryRepository.clearUnconfirmedStart(context)
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar("The watch didn't start a reading. Check it is connected and on your wrist.")
            }
        }
    }
    // The watch refused or stopped a reading (charging / not on wrist).
    val rejection by TelemetryRepository.startRejected.collectAsState()
    LaunchedEffect(rejection) {
        val r = rejection ?: return@LaunchedEffect
        if (System.currentTimeMillis() - r.second > 20_000L) return@LaunchedEffect
        awaitingStart = false
        localMeasuring = false
        localRemainingSeconds = 0
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(
            if (r.first == "CHARGING") "Watch charging — unplug it and wear it to measure."
            else "Watch not on wrist — wear it snugly to measure."
        )
    }

    LaunchedEffect(packet.isMeasuring180s, packet.remainingSeconds180s) {
        if (packet.isMeasuring180s) {
            awaitingStart = false
            localMeasuring = true
            if (packet.remainingSeconds180s > 0) {
                localRemainingSeconds = packet.remainingSeconds180s
            }
        } else if (!packet.isMeasuring180s && localMeasuring) {
            localMeasuring = false
            localRemainingSeconds = 0
        }
    }

    LaunchedEffect(localMeasuring, packet.isMeasuring180s) {
        if (localMeasuring || packet.isMeasuring180s) {
            activeTab = PulseHrvNavTab.FEED
            feedListState.animateScrollToItem(1)
        }
    }

    LaunchedEffect(localMeasuring) {
        if (localMeasuring) {
            while (localRemainingSeconds > 0 && localMeasuring) {
                delay(1000L)
                localRemainingSeconds--
            }
            localMeasuring = false
        }
    }

    var prevOnBody by remember { mutableStateOf(true) }
    var prevCharging by remember { mutableStateOf(false) }
    LaunchedEffect(packet.isOnBody, isWatchCharging, isConnected) {
        if (isConnected) {
            if (isWatchCharging && !prevCharging) {
                coroutineScope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar("Watch is charging — put watch on wrist to measure.")
                }
            } else if (!isWatchCharging && !packet.isOnBody && prevOnBody) {
                coroutineScope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar("Watch off-body • Wear your Galaxy Watch 7 snugly to resume tracking.")
                }
            }
            prevOnBody = packet.isOnBody
            prevCharging = isWatchCharging
        }
    }

    // Liquid wave phase animation
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * Math.PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "liquidWave"
    )

    // Blinking animation for disconnected state
    val blinkAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "blinkAlpha"
    )

    Scaffold(
        containerColor = HealthColors.background,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = HealthColors.innerSurface,
                    contentColor = HealthColors.titleColor,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        },
        bottomBar = {
            PulseHrvBottomNavigation(
                activeTab = activeTab,
                onTabSelected = { activeTab = it }
            )
        },
        floatingActionButtonPosition = FabPosition.End,
        floatingActionButton = {
            ManualMeasureFab(
                isMeasuring = localMeasuring || packet.isMeasuring180s,
                remainingSeconds = if (packet.isMeasuring180s && packet.remainingSeconds180s > 0) packet.remainingSeconds180s else localRemainingSeconds,
                isConnected = isConnected,
                isOnBody = packet.isOnBody,
                isCharging = isWatchCharging,
                onMeasureClicked = {
                    if (localMeasuring || packet.isMeasuring180s) {
                        localMeasuring = false
                        localRemainingSeconds = 0
                        TelemetryRepository.cancelWatch180sTest(context)
                        coroutineScope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar("Measurement session cancelled.")
                        }
                    } else if (awaitingStart) {
                        // A start is already on its way to the watch; ignore repeat taps.
                    } else if (isWatchCharging) {
                        coroutineScope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar("Watch is charging — put watch on wrist to measure.")
                        }
                    } else {
                        showActivityPromptDialog = true
                    }
                }
            )
        }
    ) { innerPadding ->
        when (activeTab) {
            PulseHrvNavTab.FEED -> {
                FeedView(
                    modifier = Modifier.padding(innerPadding),
                    listState = feedListState,
                    packet = packet,
                    history = history,
                    sessions = sessions,
                    connectionStatus = connectionStatus,
                    isConnected = isConnected,
                    blinkAlpha = blinkAlpha,
                    wavePhase = wavePhase,
                    isMeasuring = localMeasuring || packet.isMeasuring180s,
                    remainingSeconds = if (packet.isMeasuring180s && packet.remainingSeconds180s > 0) packet.remainingSeconds180s else localRemainingSeconds,
                    onStopMeasuring = {
                        localMeasuring = false
                        localRemainingSeconds = 0
                        TelemetryRepository.cancelWatch180sTest(context)
                        coroutineScope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar("Measurement session stopped.")
                        }
                    },
                    onOpenAllParameters = { sessionIndex ->
                        selectedModalSessionIndex = sessionIndex
                        showAllParametersDialog = true
                    },
                    onDeleteSession = { session ->
                        sessionPendingDelete = session
                    },
                    onConnectClicked = {
                        TelemetryRepository.reconnect(context)
                        coroutineScope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar("Connecting to Galaxy Watch 7 PulseHRV app...")
                        }
                    }
                )
            }
            PulseHrvNavTab.DATA -> {
                InsightView(
                    modifier = Modifier.padding(innerPadding),
                    packet = packet,
                    sessions = sessions,
                    onDeleteSession = { session ->
                        sessionPendingDelete = session
                    }
                )
            }
            PulseHrvNavTab.SETTINGS -> {
                SettingsScreen(
                    modifier = Modifier.padding(innerPadding),
                    sessionsCount = sessions.size,
                    onShowMessage = { msg ->
                        coroutineScope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar(msg)
                        }
                    }
                )
            }
        }

        // Full Parameters & Daily Records Dialog
        if (showAllParametersDialog) {
            AllParametersAndDailyRecordsDialog(
                packet = packet,
                sessions = sessions,
                initialSessionIndex = selectedModalSessionIndex,
                onDismiss = { showAllParametersDialog = false }
            )
        }

        // Delete Reading Confirmation Dialog
        sessionPendingDelete?.let { targetSession ->
            val timeStr = remember(targetSession.id) {
                SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(targetSession.timestamp))
            }
            AlertDialog(
                onDismissRequest = { sessionPendingDelete = null },
                containerColor = HealthColors.cardBackground,
                title = {
                    Text(
                        text = "Delete reading from $timeStr?",
                        style = MaterialTheme.typography.titleMedium,
                        color = HealthColors.titleColor
                    )
                },
                text = {
                    Text(
                        text = "Today's baseline and charts will recalculate automatically.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = HealthColors.bodyColor
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            MeasurementHistoryRepository.deleteSession(targetSession.id)
                            sessionPendingDelete = null
                            coroutineScope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val result = snackbarHostState.showSnackbar(
                                    message = "Deleted reading from $timeStr",
                                    actionLabel = "Undo",
                                    duration = SnackbarDuration.Short
                                )
                                if (result == SnackbarResult.ActionPerformed) {
                                    MeasurementHistoryRepository.addSession(targetSession)
                                }
                            }
                        }
                    ) {
                        Text(
                            text = "Delete",
                            color = HealthColors.strained,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { sessionPendingDelete = null }) {
                        Text("Cancel", color = HealthColors.subtitleColor)
                    }
                }
            )
        }

        // Full-screen progress while a 3-minute reading runs
        // Overlay follows the local countdown only, so a stale watch packet can't keep it on screen;
        // Back hides it (the reading continues and the header chip still shows the countdown).
        if (localMeasuring && !overlayHidden) {
            MeasuringOverlay(
                remainingSeconds = if (packet.isMeasuring180s && packet.remainingSeconds180s > 0) packet.remainingSeconds180s else localRemainingSeconds,
                heartRate = packet.heartRate,
                rmssd = packet.rmssdStandard,
                signalWeak = packet.signalWeak,
                onHide = { overlayHidden = true },
                onCancel = {
                    localMeasuring = false
                    localRemainingSeconds = 0
                    TelemetryRepository.cancelWatch180sTest(context)
                }
            )
        }

        // Activity Prompt Dialog when starting manual reading
        if (showActivityPromptDialog) {
            ActivityPromptDialog(
                onDismiss = { showActivityPromptDialog = false },
                onActivitySelected = { selectedActivity ->
                    showActivityPromptDialog = false
                    TelemetryRepository.setPendingActivityContext(selectedActivity)
                    // The measuring screen opens only when the watch confirms the reading started.
                    awaitingStart = true
                    activeTab = PulseHrvNavTab.FEED
                    coroutineScope.launch { feedListState.animateScrollToItem(1) }
                    TelemetryRepository.triggerWatch180sTest(context)
                    val activityName = when (selectedActivity) {
                        "MORNING_REST" -> "Morning Rest"
                        "WORK_FOCUS" -> "Work Focus"
                        "EXERCISE" -> "Exercise / Workout"
                        "AFTERNOON_BREAK" -> "Afternoon Break"
                        "EVENING_UNWIND" -> "Evening Unwind"
                        "NIGHT_REST" -> "Night Rest"
                        else -> "Rest / Spot Check"
                    }
                    Toast.makeText(context, "Tagged: $activityName. Starting 3-minute measurement...", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

// -------------------------------------------------------------------------------------------------
// ACTIVITY PROMPT DIALOG (Tags User's Activity Before Manual Reading)
// -------------------------------------------------------------------------------------------------
@Composable
fun ActivityPromptDialog(
    onDismiss: () -> Unit,
    onActivitySelected: (String) -> Unit
) {
    val activities = listOf(
        Triple("MORNING_REST", "🌅 Morning Rest / Awakening", "Basal autonomic tone upon waking up"),
        Triple("WORK_FOCUS", "💼 Work Focus & Mental Task", "Desk work, meetings, or cognitive focus"),
        Triple("EXERCISE", "🏃 Exercise / High Exertion", "Cardio workout, gym training, or cooldown"),
        Triple("AFTERNOON_BREAK", "☕ Afternoon Break", "Midday relaxation or decompression"),
        Triple("EVENING_UNWIND", "🛋️ Evening Unwind", "Post-work relaxation, dinner, or leisure"),
        Triple("NIGHT_REST", "🌙 Night / Bedtime Rest", "Pre-sleep quiet time or resting in bed"),
        Triple("REST", "🧘 General Rest / Spot Check", "Standard seated resting measurement")
    )
    var tags by remember { mutableStateOf(setOf<String>()) }
    LaunchedEffect(Unit) { TelemetryRepository.setPendingTags("") }

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(HealthColors.cardBackground)
                .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(24.dp))
                .padding(20.dp)
        ) {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "What are you doing right now?",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = HealthColors.titleColor
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = HealthColors.captionColor
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Tagging your activity helps PulseHRV generate an accurate stage-by-stage daily summary and timeline.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    ),
                    color = HealthColors.subtitleColor
                )

                Spacer(modifier = Modifier.height(14.dp))
                Text("Tags (optional)", color = HealthColors.titleColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                TagPicker(tags) { tags = it }
                Spacer(modifier = Modifier.height(14.dp))
                Text("Then pick what you're doing to start", color = HealthColors.titleColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    activities.forEach { (code, title, desc) ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(HealthColors.innerSurface)
                                .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    // Tags are handed over only when a reading is actually requested.
                                    TelemetryRepository.setPendingTags(ReadingTags.join(tags))
                                    onActivitySelected(code)
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = HealthColors.titleColor
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                        color = HealthColors.bodyColor
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = HealthColors.subtitleColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

