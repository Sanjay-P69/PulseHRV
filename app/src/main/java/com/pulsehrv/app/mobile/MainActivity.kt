package com.pulsehrv.app.mobile

import android.os.Bundle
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TelemetryRepository.init(this)
        setContent {
            PulseHrvTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = HealthColors.background
                ) {
                    PulseHrvMainScreen()
                }
            }
        }
    }
}

/**
 * Semantic colour tokens. Every screen reads colours from here (or MaterialTheme), never raw hex.
 * Values follow the system light/dark setting through [isDark], which PulseHrvTheme keeps in sync.
 */
object HealthColors {
    var isDark by mutableStateOf(true)
    private fun pick(dark: Long, light: Long) = Color(if (isDark) dark else light)

    // Status (same hue in both themes, darker shade in light for 4.5:1 text contrast)
    val optimal get() = pick(0xFF34D399, 0xFF0B7A5C)
    val moderate get() = pick(0xFFFBBF24, 0xFF9A5B00)
    val strained get() = pick(0xFFF87171, 0xFFC03A2B)
    val neutral get() = pick(0xFF38BDF8, 0xFF0369A1)
    val teal get() = pick(0xFF2DD4BF, 0xFF0F766E)
    val accent get() = pick(0xFFA78BFA, 0xFF6D28D9)

    // Text
    val titleColor get() = pick(0xFFF1F5F9, 0xFF0F172A)
    val subtitleColor get() = pick(0xFFA3B1C2, 0xFF475569)
    val bodyColor get() = pick(0xFFCBD5E1, 0xFF1E293B)
    val captionColor get() = pick(0xFF94A3B8, 0xFF5B6778)   // >= 4.5:1 on cards in both themes

    // Surfaces
    val background get() = pick(0xFF0D1117, 0xFFF4F6F8)
    val surface get() = background
    val cardBackground get() = pick(0xFF161B22, 0xFFFFFFFF)
    val innerSurface get() = pick(0xFF1C222B, 0xFFEEF1F4)
    val cardBorder get() = pick(0xFF2D3643, 0xFFDCE1E7)
    val divider get() = pick(0xFF26303D, 0xFFE3E7EC)
    val onSurface get() = titleColor
    val onSurfaceVariant get() = subtitleColor
    val onSurfaceMuted get() = captionColor
    val onAccent get() = pick(0xFF0D1117, 0xFFFFFFFF)
}

/** Spacing scale (4 dp base) and corner radii, so screens share one rhythm. */
object Space { val xs = 4.dp; val s = 8.dp; val m = 12.dp; val l = 16.dp; val xl = 24.dp }
object Corners { val small = RoundedCornerShape(12.dp); val large = RoundedCornerShape(16.dp) }

private val PulseHrvFontFamily = FontFamily.SansSerif

private val PulseHrvTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = PulseHrvFontFamily,
        fontSize = 32.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
        color = HealthColors.titleColor
    ),
    headlineMedium = TextStyle(
        fontFamily = PulseHrvFontFamily,
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
        color = HealthColors.titleColor
    ),
    titleLarge = TextStyle(
        fontFamily = PulseHrvFontFamily,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        color = HealthColors.titleColor
    ),
    titleMedium = TextStyle(
        fontFamily = PulseHrvFontFamily,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = HealthColors.titleColor
    ),
    titleSmall = TextStyle(
        fontFamily = PulseHrvFontFamily,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = HealthColors.titleColor
    ),
    bodyMedium = TextStyle(
        fontFamily = PulseHrvFontFamily,
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 20.sp,
        color = HealthColors.bodyColor
    ),
    bodySmall = TextStyle(
        fontFamily = PulseHrvFontFamily,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 18.sp,
        color = HealthColors.bodyColor
    ),
    labelMedium = TextStyle(
        fontFamily = PulseHrvFontFamily,
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        color = HealthColors.subtitleColor
    ),
    labelSmall = TextStyle(
        fontFamily = PulseHrvFontFamily,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = HealthColors.subtitleColor
    )
)

@Composable
fun PulseHrvTheme(content: @Composable () -> Unit) {
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    SideEffect { HealthColors.isDark = systemDark }
    val darkColors = if (!systemDark) lightColorScheme(
        primary = HealthColors.neutral,
        secondary = HealthColors.teal,
        tertiary = HealthColors.moderate,
        error = HealthColors.strained,
        background = HealthColors.background,
        onBackground = HealthColors.onSurface,
        surface = HealthColors.surface,
        onSurface = HealthColors.onSurface,
        surfaceVariant = HealthColors.cardBackground,
        onSurfaceVariant = HealthColors.onSurfaceVariant,
        outlineVariant = HealthColors.cardBorder
    ) else darkColorScheme(
        primary = HealthColors.neutral,
        onPrimary = Color(0xFF042F4B),
        primaryContainer = Color(0xFF1E3A5F),
        onPrimaryContainer = Color(0xFFE0F2FE),
        secondary = HealthColors.teal,
        onSecondary = Color(0xFF052E28),
        secondaryContainer = Color(0xFF134E4A),
        onSecondaryContainer = Color(0xFFCCFBF1),
        tertiary = HealthColors.moderate,
        onTertiary = Color(0xFF422006),
        error = HealthColors.strained,
        onError = Color(0xFF450A0A),
        background = HealthColors.background,
        onBackground = HealthColors.onSurface,
        surface = HealthColors.surface,
        onSurface = HealthColors.onSurface,
        surfaceVariant = HealthColors.cardBackground,
        onSurfaceVariant = HealthColors.onSurfaceVariant,
        outline = Color(0xFF3E4554),
        outlineVariant = HealthColors.cardBorder
    )
    MaterialTheme(
        colorScheme = darkColors,
        typography = PulseHrvTypography,
        content = content
    )
}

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
    var useModel1 by remember { mutableStateOf(true) } // true: Baevsky SI/Reserve, false: RSA/Autonomic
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

    LaunchedEffect(packet.isMeasuring180s, packet.remainingSeconds180s) {
        if (packet.isMeasuring180s) {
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
                    useModel1 = useModel1,
                    onToggleModel = { useModel1 = !useModel1 },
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
                SettingsView(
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
                useModel1 = useModel1,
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
            androidx.activity.compose.BackHandler { overlayHidden = true }
            MeasuringOverlay(
                remainingSeconds = if (packet.isMeasuring180s && packet.remainingSeconds180s > 0) packet.remainingSeconds180s else localRemainingSeconds,
                heartRate = packet.heartRate,
                rmssd = packet.rmssdStandard,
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
                    localMeasuring = true
                    localRemainingSeconds = 180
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

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF131720))
                .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(24.dp))
                .padding(20.dp)
        ) {
            Column {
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

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    activities.forEach { (code, title, desc) ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(HealthColors.innerSurface)
                                .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(12.dp))
                                .clickable { onActivitySelected(code) }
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

// -------------------------------------------------------------------------------------------------
// 1. FEED VIEW (3-Section Clutter-Free Architecture)
// -------------------------------------------------------------------------------------------------
@Composable
fun FeedView(
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    packet: TelemetryPacket,
    history: List<TelemetryPacket>,
    sessions: List<MeasurementSession>,
    connectionStatus: String,
    isConnected: Boolean,
    blinkAlpha: Float,
    useModel1: Boolean,
    onToggleModel: () -> Unit,
    wavePhase: Float,
    isMeasuring: Boolean,
    remainingSeconds: Int,
    onStopMeasuring: () -> Unit,
    onOpenAllParameters: (Int) -> Unit,
    onDeleteSession: (MeasurementSession) -> Unit = {},
    onConnectClicked: () -> Unit
) {
    val lastSession = sessions.filter { !it.isExercise }.maxByOrNull { it.timestamp }
    val lastCaptureTimeStr = if (lastSession != null) {
        val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
        timeFormat.format(Date(lastSession.timestamp))
    } else if (packet.heartRate > 0) {
        "Live"
    } else {
        "No readings"
    }

    // Filter measurements of the day (12:00 AM to 11:59 PM)
    val startOfDay = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val endOfDay = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis

    val context = LocalContext.current
    val todayAll = sessions.filter { it.timestamp in startOfDay..endOfDay }
    // Exercise-mode segments get their own summary card and stay out of the rest-reading views.
    val todayMeasurements = todayAll.filter { !it.isExercise }.sortedByDescending { it.timestamp }
    val todayExercise = remember(todayAll) { ExerciseSession.fromSessions(todayAll) }
    LaunchedEffect(Unit) { HealthConnectRepository.refresh(context) }
    val isCharging = packet.isCharging || packet.hardwareState == "CHARGING"

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 160.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header: title + one status chip (details live in Settings)
        item {
            SlimHeader(
                isConnected = isConnected,
                isMeasuring = isMeasuring,
                remainingSeconds = remainingSeconds,
                isOnBody = packet.isOnBody,
                isCharging = isCharging,
                onStopMeasuring = onStopMeasuring,
                onConnect = onConnectClicked
            )
        }
        if (!isConnected) {
            item { OfflineBanner(onReconnect = onConnectClicked) }
        }
        item {
            Row(verticalAlignment = Alignment.Bottom) {
                SectionTitle("Current Insight", Modifier.weight(1f))
                lastSession?.let {
                    Text(
                        java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date(it.timestamp)),
                        color = HealthColors.subtitleColor, fontSize = 14.sp, modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }
        }
        // One score card replaces the old overview (waveform + rings) so the summary isn't repeated
        item { ScoreHeroCard(lastSession = lastSession) }
        item {
            ExerciseControl(
                enabled = isConnected && packet.isOnBody && !isCharging,
                onStart = { TelemetryRepository.triggerWatchExercise(context, true) },
                onStop = { TelemetryRepository.triggerWatchExercise(context, false) }
            )
        }

        // SECTION 2: DAILY EXECUTIVE SUMMARY (night recovery first) + PROGRESS STATUS (day curve)
        item { SectionTitle("Today's Summary") }
        item { HealthConnectDayCard() }
        if (todayExercise.isNotEmpty()) {
            item { ExerciseSummaryCard(todayExercise) }
        }
        item {
            DailySummaryProgressCard(
                todayMeasurements = todayMeasurements,
                onExportDayPdf = {
                    PdfReportGenerator.generateFullDaySummaryReport(context, todayMeasurements, packet)
                }
            )
        }

        // SECTION 3: MEASUREMENTS OF THE DAY (Header + Stacked Reading Cards)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Today's Readings",
                        maxLines = 1,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                        color = HealthColors.titleColor,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(HealthColors.innerSurface)
                            .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${todayMeasurements.size}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                            color = HealthColors.neutral,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(HealthColors.innerSurface)
                        .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            PdfReportGenerator.generateFullDaySummaryReport(context, todayMeasurements, packet)
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Export Day PDF",
                        tint = HealthColors.neutral,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Export PDF",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                        color = HealthColors.titleColor,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        if (todayMeasurements.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = HealthColors.cardBackground,
                    border = BorderStroke(1.dp, HealthColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = null,
                            tint = HealthColors.strained.copy(alpha = 0.7f),
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No measurements recorded yet today",
                            style = MaterialTheme.typography.titleMedium,
                            color = HealthColors.titleColor
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Wear your Galaxy Watch 7 snugly and tap the heart button below to record a 3-minute reading.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = HealthColors.subtitleColor,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            item {
                StackedReadings(
                    readings = todayMeasurements,
                    onExportPdf = { session -> PdfReportGenerator.generateAndShareReport(context, session, emptyList()) },
                    onDelete = { session -> onDeleteSession(session) }
                )
            }
        }
    }
}

private fun buildSessionFromPacket(packet: TelemetryPacket): MeasurementSession {
    return MeasurementSession(
        timestamp = System.currentTimeMillis(),
        triggerType = "SPOT_CHECK",
        heartRateAvg = packet.heartRate,
        heartRateMin = (packet.heartRate - 5).coerceAtLeast(45),
        heartRateMax = (packet.heartRate + 15).coerceAtMost(160),
        meanIbiMs = packet.meanIbi,
        sampleCount = packet.ibiCount,
        rmssdStandard = packet.rmssdStandard,
        rmssdPeak = packet.rmssdPeak,
        sdnnStandard = packet.sdnnStandard,
        sdnnRsa = packet.sdnnRsa,
        pnn50Standard = packet.pnn50Standard,
        pnn50Rsa = packet.pnn50Rsa,
        baevskySi = (packet.stressBaevsky * 2.5f).coerceIn(30f, 350f),
        stressBaevsky = packet.stressBaevsky,
        stressVagal = packet.stressVagal,
        energyWelltory = packet.energyWelltory,
        energyAutonomic = packet.energyAutonomic,
        breathingRateAvg = packet.breathingRate,
        coherenceScore = packet.coherenceScore,
        lfHfRatio = packet.lfHfRatio
    )
}

// -------------------------------------------------------------------------------------------------
// SECTION 1: RECENT HRV OVERVIEW CARD (Waveform + Key Metrics + Short Insight)
// -------------------------------------------------------------------------------------------------
@Composable
fun RecentHrvOverviewCard(
    packet: TelemetryPacket,
    lastSession: MeasurementSession?,
    history: List<TelemetryPacket>,
    useModel1: Boolean,
    wavePhase: Float,
    isConnected: Boolean = true,
    isOnBody: Boolean,
    isCharging: Boolean = false,
    hourlySyncEnabled: Boolean = true,
    lastCaptureTimeStr: String,
    onExportLatest: () -> Unit,
    onOpenDetails: () -> Unit
) {
    // Always show the last COMPLETED reading. Live packets during a 180 s reading are partial
    // (only a few beats in) and used to show e.g. 17 ms / 43% mid-measurement as if final.
    val liveInProgress = packet.isMeasuring180s
    val energy = when {
        lastSession != null -> if (useModel1) lastSession.energyWelltory else lastSession.energyAutonomic
        packet.heartRate > 0 && !liveInProgress -> if (useModel1) packet.energyWelltory else packet.energyAutonomic
        else -> 85
    }.coerceIn(0, 100)

    val stress = when {
        lastSession != null -> if (useModel1) lastSession.stressBaevsky else lastSession.stressVagal
        (packet.heartRate > 0 || packet.stressBaevsky > 0) && !liveInProgress -> if (useModel1) packet.stressBaevsky else packet.stressVagal
        else -> 20
    }.coerceIn(0, 100)

    val recoveryMs = when {
        lastSession != null -> if (useModel1) lastSession.rmssdStandard else lastSession.rmssdPeak
        (packet.heartRate > 0 || packet.rmssdStandard > 0f) && !liveInProgress -> if (useModel1) packet.rmssdStandard else packet.rmssdPeak
        else -> 89f
    }.toInt().coerceAtLeast(0)

    val baseSummary = when {
        stress < 35 && energy >= 65 -> "Your body is well-regulated and adapting comfortably to daily demands."
        stress < 60 -> "Autonomic systems are balanced and responding steadily to daily activity."
        stress < 75 -> "Moderate autonomic load detected. Pace yourself and take a short breathing break."
        else -> "Elevated autonomic strain detected. Prioritize rest and slow-paced recovery."
    }
    val summaryText = if (liveInProgress) {
        "Reading in progress (live, not final): ${packet.heartRate} BPM. Showing your last completed reading."
    } else baseSummary

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenDetails() }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent HRV Overview",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = HealthColors.titleColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isLive = lastCaptureTimeStr.equals("LIVE", ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (isLive) Color(0x33EF4444) else HealthColors.innerSurface)
                            .border(
                                1.dp,
                                if (isLive) HealthColors.strained else HealthColors.cardBorder,
                                RoundedCornerShape(50)
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (isLive) "● Reading Live" else lastCaptureTimeStr,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isLive) Color(0xFFFCA5A5) else HealthColors.subtitleColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    IconButton(
                        onClick = onExportLatest,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Download Session PDF",
                            tint = HealthColors.subtitleColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OverviewRingMetric(
                        label = "Energy",
                        valueText = "${energy}%",
                        progress = energy / 100f,
                        ringColor = HealthColors.teal
                    )
                    OverviewRingMetric(
                        label = "Stress",
                        valueText = "${stress}%",
                        progress = stress / 100f,
                        ringColor = HealthColors.moderate
                    )
                    OverviewRingMetric(
                        label = "Recovery",
                        valueText = "${recoveryMs}ms",
                        progress = (recoveryMs / 120f).coerceIn(0.08f, 1f),
                        ringColor = HealthColors.neutral
                    )
                }

                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    ),
                    color = HealthColors.onSurfaceMuted,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun OverviewRingMetric(
    label: String,
    valueText: String,
    progress: Float,
    ringColor: Color
) {
    Box(
        modifier = Modifier.size(66.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 5.dp.toPx()
            drawArc(
                color = ringColor.copy(alpha = 0.18f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = strokePx,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0.05f, 1f),
                useCenter = false,
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = strokePx,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                lineHeight = 10.sp,
                color = HealthColors.subtitleColor,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = valueText,
                fontSize = 12.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Bold,
                color = ringColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

// -------------------------------------------------------------------------------------------------
// SECTION 2: DAY'S OVERALL STATUS CARD (2x2 Grid + Baseline Comparison + Collapsible Drawers)
// -------------------------------------------------------------------------------------------------

@Composable
fun DayOverallStatusCard(
    todayMeasurements: List<MeasurementSession>,
    currentSession: MeasurementSession?,
    currentPacket: TelemetryPacket,
    useModel1: Boolean,
    lastCaptureTimeStr: String,
    onToggleModel: () -> Unit,
    onExportDayPdf: () -> Unit
) {
    // Low-quality sessions (quality gate) never feed the daily summary / trend charts.
    val sessions = remember(todayMeasurements) { todayMeasurements.filter { !it.isLowQuality }.sortedBy { it.timestamp } }
    var selectedFilter by remember { mutableIntStateOf(0) } // 0=All(4), 1=Pulse&RSA, 2=SDNN&RMSSD, 3=Stress&Batt, 4=pNN50&LF/HF
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { 4 })
    LaunchedEffect(pagerState.currentPage) { selectedFilter = pagerState.currentPage + 1 }
    val scope = rememberCoroutineScope()

    val filterLabels = listOf("All (4)", "Pulse & RSA", "SDNN & RMSSD", "Stress & Battery", "pNN50 & LF/HF")

    var showRecs by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }

    val latestRmssd = currentSession?.rmssdStandard ?: currentPacket.rmssdStandard
    val latestStress = currentSession?.stressBaevsky ?: currentPacket.stressBaevsky
    val latestHr = currentSession?.heartRateAvg ?: currentPacket.heartRate
    val vagalNarrative = remember(sessions.size, latestRmssd, latestStress, latestHr) {
        if (sessions.isEmpty()) {
            "No readings recorded yet today. Start a 3-minute reading to map your autonomic and vagal curve."
        } else {
            val avgRmssd = sessions.map { it.rmssdStandard }.average().toInt()
            val avgStress = sessions.map { it.stressBaevsky }.average().toInt()
            "Autonomic & vagal explanation: Across ${sessions.size} readings today, RMSSD averaged ${avgRmssd} ms with ${avgStress}% stress load, indicating ${if (avgRmssd >= 45 && avgStress < 50) "active parasympathetic regulation and balanced vagal tone." else "moderate sympathetic engagement; paced breathing can boost vagal recovery."}"
        }
    }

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
                        text = "Progressive Status",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = HealthColors.titleColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = if (useModel1) "Model 1: Baevsky SI & Standard HRV" else "Model 2: RSA & Autonomic Peak",
                        fontSize = 12.sp,
                        color = HealthColors.subtitleColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(HealthColors.innerSurface)
                            .border(1.dp, HealthColors.neutral.copy(alpha = 0.5f), RoundedCornerShape(50))
                            .clickable { onToggleModel() }
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "M1 ⇄ M2",
                            fontSize = 12.sp,
                            color = HealthColors.neutral,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(HealthColors.innerSurface)
                            .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "Today",
                            fontSize = 12.sp,
                            color = HealthColors.subtitleColor,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filterLabels.forEachIndexed { idx, label ->
                    val isSelected = selectedFilter == idx
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (isSelected) Color(0xFF1F6F5B) else HealthColors.innerSurface)
                            .border(
                                1.dp,
                                if (isSelected) HealthColors.teal else HealthColors.cardBorder,
                                RoundedCornerShape(50)
                            )
                            .clickable {
                                selectedFilter = idx
                                if (idx in 1..4) {
                                    scope.launch { pagerState.animateScrollToPage(idx - 1) }
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) Color.White else HealthColors.subtitleColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            androidx.compose.foundation.pager.HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(155.dp)
            ) { page ->
                ProgressiveChartPage(page = page, sessions = sessions)
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(4) { idx ->
                    val active = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(if (active) 7.dp else 5.dp)
                            .clip(CircleShape)
                            .background(if (active) HealthColors.teal else HealthColors.cardBorder)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${pagerState.currentPage + 1} / 4",
                    fontSize = 12.sp,
                    color = HealthColors.subtitleColor,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = vagalNarrative,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                ),
                color = HealthColors.onSurfaceMuted
            )

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = HealthColors.cardBorder, thickness = 1.dp)

            ExpandableGuidanceRow(
                title = "Recommendations & Next Steps",
                isExpanded = showRecs,
                onToggle = { showRecs = !showRecs }
            ) {
                Text(
                    text = if (latestStress >= 50) "Take 5 minutes of slow resonant breathing (6 breaths/min) and hydrate."
                    else "Maintain your current rhythm, stay hydrated, and keep Hourly Auto Sync enabled.",
                    style = MaterialTheme.typography.bodySmall,
                    color = HealthColors.subtitleColor
                )
            }

            HorizontalDivider(color = HealthColors.cardBorder, thickness = 1.dp)

            ExpandableGuidanceRow(
                title = "Guide to Parameters",
                isExpanded = showGuide,
                onToggle = { showGuide = !showGuide }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ParameterGuideBullet("SDNN (>50 ms)", "Overall heart elasticity & autonomic reserve.")
                    ParameterGuideBullet("RMSSD (>40 ms)", "Vagal calming brake & parasympathetic recovery.")
                    ParameterGuideBullet("Stress Load (<50%)", "Baevsky sympathetic strain index.")
                    ParameterGuideBullet("pNN50 (>15%)", "Beat-to-beat rhythm variety.")
                }
            }
        }
    }
}

@Composable
private fun ProgressiveChartPage(
    page: Int,
    sessions: List<MeasurementSession>
) {
    val (titleA, colorA, titleB, colorB) = when (page) {
        0 -> listOf("Pulse (BPM)", HealthColors.strained, "RSA (br/min)", HealthColors.neutral)
        1 -> listOf("SDNN (ms)", HealthColors.teal, "RMSSD (ms)", Color(0xFF818CF8))
        2 -> listOf("Stress (%)", HealthColors.moderate, "Battery (%)", HealthColors.optimal)
        else -> listOf("pNN50 (%)", HealthColors.neutral, "LF/HF", Color(0xFFF472B6))
    }

    val valsA = sessions.map {
        when (page) {
            0 -> it.heartRateAvg.toFloat()
            1 -> it.sdnnStandard
            2 -> it.stressBaevsky.toFloat()
            else -> it.pnn50Standard
        }
    }
    val valsB = sessions.map {
        when (page) {
            0 -> it.breathingRateAvg
            1 -> it.rmssdStandard
            2 -> it.energyWelltory.toFloat()
            else -> it.lfHfRatio
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0A0F14))
            .border(1.dp, Color(0xFF1F2833), RoundedCornerShape(12.dp))
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(colorA as Color))
                Spacer(modifier = Modifier.width(5.dp))
                Text(text = titleA as String, fontSize = 12.sp, color = HealthColors.subtitleColor, maxLines = 1, softWrap = false)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(colorB as Color))
                Spacer(modifier = Modifier.width(5.dp))
                Text(text = titleB as String, fontSize = 12.sp, color = HealthColors.subtitleColor, maxLines = 1, softWrap = false)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Canvas(modifier = Modifier.fillMaxWidth().weight(1f)) {
            val w = size.width
            val h = size.height
            for (i in 0..2) {
                val y = h * (i / 2f)
                drawLine(Color(0xFF1F2833), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            }
            if (valsA.size >= 2) {
                val drawSeries = { vals: List<Float>, col: Color ->
                    val minV = (vals.minOrNull() ?: 0f)
                    val maxV = (vals.maxOrNull() ?: 100f).coerceAtLeast(minV + 1f)
                    val path = Path()
                    vals.forEachIndexed { idx, v ->
                        val x = (idx.toFloat() / (vals.size - 1)) * w
                        val y = h - ((v - minV) / (maxV - minV)) * (h * 0.85f) - (h * 0.07f)
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, color = col, style = Stroke(width = 2.2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                }
                drawSeries(valsA, colorA as Color)
                drawSeries(valsB, colorB as Color)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("12 AM", "6 AM", "12 PM", "6 PM", "11:59 PM").forEach { t ->
                Text(text = t, fontSize = 12.sp, color = HealthColors.subtitleColor, maxLines = 1, softWrap = false)
            }
        }
    }
}
@Composable
private fun BaselineGridTile(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    subtext: String,
    valueColor: Color
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(HealthColors.innerSurface)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = HealthColors.subtitleColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 19.sp),
            color = valueColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtext,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
            color = HealthColors.captionColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ExpandableGuidanceRow(
    title: String,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggle() }
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = HealthColors.titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (isExpanded) "Collapse" else "Expand",
                tint = HealthColors.subtitleColor,
                modifier = Modifier.size(20.dp)
            )
        }
        AnimatedVisibility(visible = isExpanded) {
            Column(modifier = Modifier.padding(bottom = 10.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun ParameterGuideBullet(name: String, description: String) {
    Column {
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            color = HealthColors.neutral
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = HealthColors.bodyColor
        )
    }
}

// -------------------------------------------------------------------------------------------------
// SECTION 3: TODAY'S MEASUREMENT FEED CARD (No Wrapping, Single-Tap PDF Download, Modal Sheet)
// -------------------------------------------------------------------------------------------------
@Composable
fun TodayMeasurementFeedCard(
    session: MeasurementSession,
    onClick: () -> Unit,
    onExportPdf: () -> Unit,
    onDelete: () -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        TodayMeasurementFeedCardContent(
            session = session,
            onExportPdf = onExportPdf,
            onDelete = onDelete
        )
    }
}

@Composable
fun ReadingPeekingHeader(
    session: MeasurementSession,
    onExportPdf: () -> Unit,
    onDelete: () -> Unit
) {
    val timeFormat = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val formattedTime = timeFormat.format(Date(session.timestamp))
    val cleanActivity = session.getActivityDisplay()
        .replace(Regex("[\\p{So}\\p{Cn}]\\s*"), "")
        .trim()
    val sessionTitle = session.getTriggerLabel() + if (session.isLowQuality) " • Low quality" else ""

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = sessionTitle,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = HealthColors.titleColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formattedTime,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                color = HealthColors.subtitleColor,
                maxLines = 1,
                softWrap = false
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(HealthColors.innerSurface)
                    .border(1.dp, HealthColors.strained.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "${session.heartRateAvg} BPM",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = HealthColors.strained,
                    maxLines = 1,
                    softWrap = false
                )
            }

            ReadingHeaderActionButtons(onExportPdf = onExportPdf, onDelete = onDelete)
        }
    }
}

@Composable
fun ReadingHeaderActionButtons(
    onExportPdf: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(HealthColors.innerSurface)
                .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(8.dp))
                .clickable { onExportPdf() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.FileDownload,
                contentDescription = "Export reading PDF",
                tint = HealthColors.neutral,
                modifier = Modifier.size(16.dp)
            )
        }

        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(HealthColors.innerSurface)
                .border(1.dp, HealthColors.strained.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                .clickable { onDelete() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete reading",
                tint = HealthColors.strained,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun TodayMeasurementFeedCardContent(
    session: MeasurementSession,
    onExportPdf: () -> Unit,
    onDelete: () -> Unit
) = StoryReadingCardContent(session, onExportPdf, onDelete)

@Suppress("unused")
@Composable
private fun LegacyTodayMeasurementFeedCardContent(
    session: MeasurementSession,
    onExportPdf: () -> Unit,
    onDelete: () -> Unit
) {
    val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
    val formattedTime = timeFormat.format(Date(session.timestamp))

    val isElevated = session.stressBaevsky > 65
    val stressColor = if (isElevated) HealthColors.strained else if (session.stressBaevsky > 35) HealthColors.moderate else HealthColors.optimal

    val cleanActivity = session.getActivityDisplay()
        .replace(Regex("[\\p{So}\\p{Cn}]\\s*"), "")
        .trim()
    val sessionTitle = session.getTriggerLabel() + if (session.isLowQuality) " • Low quality" else ""

    val stageFormatted = session.getEffectiveStage()
        .replace('_', ' ')
        .lowercase(Locale.getDefault())
        .replaceFirstChar { it.titlecase(Locale.getDefault()) }

    val briefRelevance = when {
        session.stressBaevsky < 35 && session.rmssdStandard >= 40f ->
            "Restful recharge state with strong vagal recovery."
        session.stressBaevsky < 65 ->
            "Balanced autonomic regulation under routine daily load."
        else ->
            "Elevated sympathetic activation — recovery pause advised."
    }

    Column(modifier = Modifier.padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                if (session.triggerType.contains("HOURLY") || session.triggerType.contains("CONTINUOUS"))
                                    listOf(Color(0xFF0369A1), Color(0xFF0F766E))
                                else
                                    listOf(Color(0xFF991B1B), Color(0xFF7F1D1D))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sessionTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        color = HealthColors.titleColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$formattedTime • $stageFormatted",
                        style = MaterialTheme.typography.labelMedium,
                        color = HealthColors.subtitleColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(HealthColors.innerSurface)
                        .border(1.dp, HealthColors.strained.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${session.heartRateAvg} BPM",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = HealthColors.strained,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                ReadingHeaderActionButtons(onExportPdf = onExportPdf, onDelete = onDelete)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SessionMetricTile(
                modifier = Modifier.weight(1f),
                label = "Stress Load",
                value = "${session.stressBaevsky}%",
                status = when {
                    session.stressBaevsky < 35 -> "Light"
                    session.stressBaevsky < 65 -> "Moderate"
                    else -> "Strained"
                },
                accentColor = stressColor
            )

            SessionMetricTile(
                modifier = Modifier.weight(1f),
                label = "Body Battery",
                value = "${session.energyWelltory}%",
                status = when {
                    session.energyWelltory > 65 -> "High"
                    session.energyWelltory > 40 -> "Decent"
                    else -> "Low"
                },
                accentColor = HealthColors.neutral
            )

            SessionMetricTile(
                modifier = Modifier.weight(1f),
                label = "Recovery",
                value = "${session.rmssdStandard.toInt()} ms",
                status = if (session.rmssdStandard >= 40f) "Fast Calm" else "Fatigued",
                accentColor = HealthColors.optimal
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = briefRelevance,
            style = MaterialTheme.typography.bodySmall,
            color = HealthColors.subtitleColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SessionMetricTile(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    status: String,
    accentColor: Color
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(HealthColors.innerSurface)
            .padding(vertical = 8.dp, horizontal = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
            color = HealthColors.subtitleColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = accentColor,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = status,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
            color = accentColor,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// -------------------------------------------------------------------------------------------------
// TOP APP BAR HEADER (Single-Line Title, State Chip, Stop Pill, '+' Connect Button)
// -------------------------------------------------------------------------------------------------
@Composable
fun TopHeaderRow(
    isConnected: Boolean,
    blinkAlpha: Float,
    isMeasuring: Boolean,
    remainingSeconds: Int,
    isOnBody: Boolean,
    isCharging: Boolean = false,
    hourlySyncEnabled: Boolean = true,
    onStopMeasuring: () -> Unit,
    onPlusClicked: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF0284C7), Color(0xFF0D9488))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                !isConnected -> HealthColors.strained
                                isCharging -> HealthColors.neutral
                                !isOnBody -> HealthColors.moderate
                                else -> HealthColors.optimal
                            }
                        )
                        .border(2.dp, HealthColors.background, CircleShape)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PulseHRV",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = HealthColors.titleColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )

                val (chipBg, chipDotColor, chipText) = when {
                    !isConnected -> Triple(
                        HealthColors.strained.copy(alpha = 0.14f * blinkAlpha),
                        HealthColors.strained.copy(alpha = blinkAlpha),
                        "Watch Disconnected"
                    )
                    isCharging -> Triple(
                        HealthColors.neutral.copy(alpha = 0.16f),
                        HealthColors.neutral,
                        "Watch is Charging"
                    )
                    !isOnBody -> Triple(
                        HealthColors.moderate.copy(alpha = 0.16f),
                        HealthColors.moderate,
                        "Watch Off-Body"
                    )
                    isMeasuring -> Triple(
                        HealthColors.neutral.copy(alpha = 0.15f),
                        HealthColors.neutral,
                        "Measuring • ${remainingSeconds}s"
                    )
                    hourlySyncEnabled -> Triple(
                        HealthColors.optimal.copy(alpha = 0.14f),
                        HealthColors.optimal,
                        "Connected & Auto Readings On"
                    )
                    else -> Triple(
                        HealthColors.optimal.copy(alpha = 0.14f),
                        HealthColors.optimal,
                        "Connected"
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(chipBg)
                        .border(1.dp, chipDotColor.copy(alpha = 0.35f), RoundedCornerShape(50))
                        .then(if (!isConnected) Modifier.clickable { onPlusClicked() } else Modifier)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isConnected && isCharging) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = "Charging",
                            tint = chipDotColor,
                            modifier = Modifier.size(12.dp)
                        )
                    } else if (isConnected && !isOnBody) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Off-body",
                            tint = chipDotColor,
                            modifier = Modifier.size(11.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(chipDotColor)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = chipText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                        color = chipDotColor,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

        Spacer(modifier = Modifier.width(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isMeasuring) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(HealthColors.strained.copy(alpha = 0.18f))
                        .border(1.dp, HealthColors.strained.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                        .clickable { onStopMeasuring() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Stop",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        ),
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

@Composable
fun PhysiologicalParameterRow(
    name: String,
    score: String,
    explanation: String,
    status: String,
    statusColor: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(HealthColors.innerSurface)
            .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = HealthColors.titleColor,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = score,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = statusColor,
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = explanation,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.5.sp,
                lineHeight = 19.sp
            ),
            color = HealthColors.bodyColor
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(statusColor))
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = status, style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp), color = statusColor, fontWeight = FontWeight.Medium)
        }
    }
}

// -------------------------------------------------------------------------------------------------
// COMBINED WAVEFORM & RESPIRATION CANVAS (Superimposes IBI Pulse + RSA Breathing Wave)
// -------------------------------------------------------------------------------------------------
@Composable
fun CombinedWaveformAndBreathingCanvas(
    history: List<TelemetryPacket>,
    breathingRate: Float,
    wavePhase: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height

        // Background subtle grid
        val gridLines = 3
        for (i in 0..gridLines) {
            val y = height * (i.toFloat() / gridLines)
            drawLine(
                color = HealthColors.divider,
                start = Offset(0f, y),
                end = Offset(width, y),
                strokeWidth = 1f
            )
        }

        // 1. Synchronized Breathing Rate Wave (RSA Respiratory Sinus Wave)
        val breathWavePath = Path()
        val waveFreq = (breathingRate.coerceIn(4f, 20f) / 60f) * 4f // normalized visible cycles
        val breathMidY = height * 0.5f
        val breathAmp = height * 0.28f

        breathWavePath.moveTo(0f, breathMidY + sin(wavePhase.toDouble()).toFloat() * breathAmp)
        var bx = 0f
        while (bx <= width) {
            val by = breathMidY + sin((bx / width * waveFreq * 2 * Math.PI + wavePhase).toDouble()).toFloat() * breathAmp
            breathWavePath.lineTo(bx, by)
            bx += 8f
        }
        drawPath(
            path = breathWavePath,
            color = HealthColors.optimal.copy(alpha = 0.65f),
            style = Stroke(width = 2.dp.toPx())
        )

        // 2. IBI Pulse Waveform
        val values = history.map { it.lastIbiMs.toFloat() }.filter { it > 350f }
        if (values.size < 2) {
            // Draw placeholder rhythmic beat line
            val placeholderPath = Path()
            placeholderPath.moveTo(0f, height * 0.5f)
            placeholderPath.lineTo(width * 0.45f, height * 0.5f)
            placeholderPath.lineTo(width * 0.50f, height * 0.2f)
            placeholderPath.lineTo(width * 0.53f, height * 0.75f)
            placeholderPath.lineTo(width * 0.56f, height * 0.5f)
            placeholderPath.lineTo(width, height * 0.5f)

            drawPath(
                path = placeholderPath,
                color = HealthColors.neutral,
                style = Stroke(width = 2.dp.toPx())
            )
            return@Canvas
        }

        val minVal = (values.minOrNull() ?: 500f) - 30f
        val maxVal = (values.maxOrNull() ?: 1200f) + 30f
        val range = (maxVal - minVal).coerceAtLeast(80f)

        val path = Path()
        val fillPath = Path()
        val stepX = width / (values.size - 1)

        values.forEachIndexed { index, value ->
            val x = index * stepX
            val normalizedY = 1f - ((value - minVal) / range)
            val y = normalizedY * height

            if (index == 0) {
                path.moveTo(x, y)
                fillPath.moveTo(x, height)
                fillPath.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fillPath.lineTo(x, y)
            }

            if (index == values.size - 1) {
                fillPath.lineTo(x, height)
                fillPath.close()
            }
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    HealthColors.neutral.copy(alpha = 0.25f),
                    HealthColors.neutral.copy(alpha = 0.0f)
                )
            )
        )

        drawPath(
            path = path,
            color = HealthColors.neutral,
            style = Stroke(width = 2.dp.toPx())
        )
    }
}

// -------------------------------------------------------------------------------------------------
// ALL MEASURED PARAMETERS & DAILY RECORDS DIALOG (Opened by clicking arrow on Feed Liquid Card)
// -------------------------------------------------------------------------------------------------
@Composable
fun AllParametersAndDailyRecordsDialog(
    packet: TelemetryPacket,
    sessions: List<MeasurementSession>,
    useModel1: Boolean,
    initialSessionIndex: Int = 0,
    onDismiss: () -> Unit
) {
    var selectedSessionIndex by remember(initialSessionIndex) {
        mutableIntStateOf(initialSessionIndex.coerceIn(0, (sessions.size - 1).coerceAtLeast(0)))
    }
    val timeFormat = SimpleDateFormat("h:mm a • d MMM", Locale.getDefault())

    val selectedSession = if (sessions.isNotEmpty()) {
        sessions.getOrNull(selectedSessionIndex) ?: sessions.first()
    } else null

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .clip(RoundedCornerShape(26.dp))
                .background(HealthColors.cardBackground)
                .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(26.dp))
                .padding(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Dialog Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "All Measured Parameters",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = HealthColors.onSurface
                        )
                        Text(
                            text = "Galaxy Watch 7 BioActive • Dual Engine",
                            style = MaterialTheme.typography.bodySmall,
                            color = HealthColors.onSurfaceVariant
                        )
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = HealthColors.onSurface)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Scrollable Carousel of Today's Records (Sentence case)
                Text(
                    text = "Today's recorded sessions (${sessions.size} synced)",
                    style = MaterialTheme.typography.titleSmall,
                    color = HealthColors.neutral,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(modifier = Modifier.height(8.dp))

                if (sessions.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(HealthColors.innerSurface)
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No saved records yet today. Showing live real-time stream.",
                            style = MaterialTheme.typography.bodySmall,
                            color = HealthColors.onSurfaceVariant
                        )
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(sessions.indices.toList()) { index ->
                            val s = sessions[index]
                            val isSelected = (index == selectedSessionIndex)
                            val shortTime = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(s.timestamp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSelected) Color(0xFF1E3A5F) else HealthColors.innerSurface)
                                    .border(
                                        1.dp,
                                        if (isSelected) HealthColors.neutral else HealthColors.cardBorder,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .clickable { selectedSessionIndex = index }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = shortTime,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSelected) HealthColors.onSurface else HealthColors.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${s.heartRateAvg} BPM",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                        color = if (isSelected) HealthColors.neutral else HealthColors.onSurfaceMuted
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = HealthColors.divider)
                Spacer(modifier = Modifier.height(10.dp))

                // Full Physiological Parameters Grid for Selected Record
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        val sessionTitle = selectedSession?.let {
                            val timeStr = timeFormat.format(Date(it.timestamp))
                            "${if (it.triggerType.contains("HOURLY")) "Hourly Sync" else "180s Test"} • $timeStr"
                        } ?: "Live Telemetry"

                        Text(
                            text = "Selected Record: $sessionTitle",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = HealthColors.moderate
                        )
                    }

                    // Parameter 1: Heart Rate Stats
                    item {
                        val hrAvg = selectedSession?.heartRateAvg ?: packet.heartRate
                        val hrMin = selectedSession?.heartRateMin ?: packet.heartRate
                        val hrMax = selectedSession?.heartRateMax ?: packet.heartRate
                        ParameterCard("1. Heart Rate (BPM)", "$hrAvg BPM", "Min: $hrMin BPM  •  Max: $hrMax BPM", HealthColors.strained)
                    }

                    // Parameter 2: Inter-Beat Interval (IBI)
                    item {
                        val meanIbi = selectedSession?.meanIbiMs ?: packet.meanIbi
                        val lastIbi = packet.lastIbiMs
                        val samples = selectedSession?.sampleCount ?: packet.ibiCount
                        ParameterCard("2. Inter-Beat Interval (IBI)", "$meanIbi ms", "Last IBI: $lastIbi ms  •  Samples: $samples beats", HealthColors.neutral)
                    }

                    // Parameter 3: SDNN (Dual Model)
                    item {
                        val sdnnM1 = selectedSession?.sdnnStandard ?: packet.sdnnStandard
                        val sdnnM2 = selectedSession?.sdnnRsa ?: packet.sdnnRsa
                        ParameterCard("3. Heart Elasticity (SDNN)", "M1: ${sdnnM1.toInt()} ms  •  M2: ${sdnnM2.toInt()} ms", "Model 1: Standard Detrended  |  Model 2: RSA Total Swing", HealthColors.optimal)
                    }

                    // Parameter 4: RMSSD (Dual Model)
                    item {
                        val rmssdM1 = selectedSession?.rmssdStandard ?: packet.rmssdStandard
                        val rmssdM2 = selectedSession?.rmssdPeak ?: packet.rmssdPeak
                        ParameterCard("4. Calming Brake Power (RMSSD)", "M1: $rmssdM1 ms  •  M2: $rmssdM2 ms", "Model 1: Successive Differences  |  Model 2: RSA Peak Derivative", HealthColors.optimal)
                    }

                    // Parameter 5: pNN50 (Dual Model)
                    item {
                        val pnnM1 = selectedSession?.pnn50Standard ?: packet.pnn50Standard
                        val pnnM2 = selectedSession?.pnn50Rsa ?: packet.pnn50Rsa
                        ParameterCard("5. Rhythm Variety (pNN50)", "M1: $pnnM1%  •  M2: $pnnM2%", "Model 1: Standard Filtered  |  Model 2: RSA Cycle Transitions", HealthColors.moderate)
                    }

                    // Parameter 6: Stress Score (Dual Model)
                    item {
                        val strM1 = selectedSession?.stressBaevsky ?: packet.stressBaevsky
                        val strM2 = selectedSession?.stressVagal ?: packet.stressVagal
                        val si = selectedSession?.baevskySi ?: 20
                        ParameterCard("6. Stress Tension Score", "M1: $strM1%  •  M2: $strM2%", "M1: Baevsky SI: $si  |  M2: Parasympathetic Vagal Coherence", HealthColors.strained)
                    }

                    // Parameter 7: Energy Score (Dual Model)
                    item {
                        val engM1 = selectedSession?.energyWelltory ?: packet.energyWelltory
                        val engM2 = selectedSession?.energyAutonomic ?: packet.energyAutonomic
                        ParameterCard("7. Body Energy Battery", "M1: $engM1%  •  M2: $engM2%", "M1: Dynamic Circadian Reserve  |  M2: Autonomic Capacity", HealthColors.neutral)
                    }

                    // Parameter 8: Respiration & Coherence
                    item {
                        val resp = selectedSession?.breathingRateAvg ?: packet.breathingRate
                        val coh = selectedSession?.coherenceScore ?: packet.coherenceScore
                        ParameterCard("8. Respiration & Coherence", "${"%.1f".format(resp)} breaths/min", "Pranayama Coherence: $coh%  •  0.1 Hz Baroreflex", HealthColors.optimal)
                    }

                    // Parameter 9: Spectral Power
                    item {
                        val lfHf = selectedSession?.lfHfRatio ?: packet.lfHfRatio
                        val lf = packet.lfPower
                        val hf = packet.hfPower
                        ParameterCard("9. Spectral Frequency (LF/HF)", "Ratio: $lfHf", "LF Power: ${lf} ms²  •  HF Power: ${hf} ms²", HealthColors.accent)
                    }

                    // Parameter 10: Stillness & Motion
                    item {
                        val motion = packet.motionEnergy
                        val resting = packet.isResting
                        ParameterCard("10. Motion Magnitude", "${motion}g", if (resting) "Resting posture confirmed (Still)" else "Active physical motion detected", HealthColors.onSurfaceVariant)
                    }

                    // Export Full PDF Button
                    item {
                        val sheetContext = LocalContext.current
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = {
                                val target = selectedSession ?: MeasurementSession(
                                    timestamp = System.currentTimeMillis(),
                                    triggerType = "SPOT_CHECK",
                                    heartRateAvg = packet.heartRate,
                                    heartRateMin = (packet.heartRate - 5).coerceAtLeast(45),
                                    heartRateMax = (packet.heartRate + 15).coerceAtMost(160),
                                    meanIbiMs = packet.meanIbi,
                                    sampleCount = packet.ibiCount,
                                    rmssdStandard = packet.rmssdStandard,
                                    rmssdPeak = packet.rmssdPeak,
                                    sdnnStandard = packet.sdnnStandard,
                                    sdnnRsa = packet.sdnnRsa,
                                    pnn50Standard = packet.pnn50Standard,
                                    pnn50Rsa = packet.pnn50Rsa,
                                    baevskySi = (packet.stressBaevsky * 2.5f).coerceIn(30f, 350f),
                                    stressBaevsky = packet.stressBaevsky,
                                    stressVagal = packet.stressVagal,
                                    energyWelltory = packet.energyWelltory,
                                    energyAutonomic = packet.energyAutonomic,
                                    breathingRateAvg = packet.breathingRate,
                                    coherenceScore = packet.coherenceScore,
                                    lfHfRatio = packet.lfHfRatio
                                )
                                PdfReportGenerator.generateAndShareReport(sheetContext, target, emptyList())
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = HealthColors.innerSurface),
                            border = BorderStroke(1.dp, HealthColors.cardBorder)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                tint = HealthColors.neutral,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Export PulseHRV PDF Report",
                                color = HealthColors.subtitleColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ParameterCard(title: String, primaryVal: String, subtitle: String, accentColor: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(HealthColors.innerSurface)
            .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Column {
            Text(text = title, style = MaterialTheme.typography.labelSmall, color = HealthColors.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = primaryVal, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = accentColor)
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), color = HealthColors.onSurfaceMuted)
        }
    }
}

// -------------------------------------------------------------------------------------------------
// 4. DATA DEEP DIVE VIEW (Daytime vs Night Sub-tabs!)
// -------------------------------------------------------------------------------------------------
@Composable
fun DataDeepDiveView(
    modifier: Modifier = Modifier,
    packet: TelemetryPacket,
    history: List<TelemetryPacket>,
    sessions: List<MeasurementSession>,
    useModel1: Boolean,
    onToggleModel: () -> Unit,
    onOpenAllParameters: (Int) -> Unit = {},
    onDeleteSession: (MeasurementSession) -> Unit = {}
) {
    var selectedSubTab by remember { mutableStateOf("Daytime") } // "Daytime" vs "Night"

    // Daily summaries/archives use only sessions that passed the IBI quality gate.
    val sessions = sessions.filter { !it.isLowQuality }

    // Partition sessions into Daytime (6 AM to 10 PM) and Night (10 PM to 6 AM)
    val daytimeSessions = sessions.filter {
        val cal = Calendar.getInstance().apply { timeInMillis = it.timestamp }
        val hr = cal.get(Calendar.HOUR_OF_DAY)
        hr in 6..21
    }

    val nightSessions = sessions.filter {
        val cal = Calendar.getInstance().apply { timeInMillis = it.timestamp }
        val hr = cal.get(Calendar.HOUR_OF_DAY)
        hr < 6 || hr >= 22
    }

    val activeSessions = if (selectedSubTab == "Daytime") daytimeSessions else nightSessions
    val latestSession = activeSessions.firstOrNull() ?: sessions.firstOrNull()

    val context = LocalContext.current
    val dayKeyFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val dateTitleFmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
    val chipDateFmt = remember { SimpleDateFormat("d MMM", Locale.getDefault()) }
    val chipTimeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val todayKey = remember { dayKeyFmt.format(Date()) }
    val yesterdayKey = remember {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        dayKeyFmt.format(cal.time)
    }

    data class DateArchiveGroup(
        val dateKey: String,
        val displayTitle: String,
        val shortChip: String,
        val dateSessions: List<MeasurementSession>
    )

    val dateGroups = remember(activeSessions) {
        activeSessions
            .sortedByDescending { it.timestamp }
            .groupBy { dayKeyFmt.format(Date(it.timestamp)) }
            .map { (key, list) ->
                val firstTs = list.first().timestamp
                val formattedDate = dateTitleFmt.format(Date(firstTs))
                val title = when (key) {
                    todayKey -> "Today • $formattedDate"
                    yesterdayKey -> "Yesterday • $formattedDate"
                    else -> formattedDate
                }
                val chip = when (key) {
                    todayKey -> "Today"
                    yesterdayKey -> "Yesterday"
                    else -> chipDateFmt.format(Date(firstTs))
                }
                DateArchiveGroup(key, title, chip, list)
            }
            .sortedByDescending { it.dateKey }
    }

    var expandedDateKey by remember(selectedSubTab, dateGroups.size) {
        mutableStateOf(dateGroups.firstOrNull()?.dateKey)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 160.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {

        item {
            var selectedIds by remember { mutableStateOf(emptySet<String>()) }
            val allIds = remember(activeSessions) { activeSessions.map { it.id }.toSet() }
            val selectAllChecked = allIds.isNotEmpty() && selectedIds.containsAll(allIds)
            var showBulkDeleteDialog by remember { mutableStateOf(false) }

            if (showBulkDeleteDialog) {
                AlertDialog(
                    onDismissRequest = { showBulkDeleteDialog = false },
                    title = { Text("Delete ${selectedIds.size} Readings?") },
                    text = { Text("This will permanently remove the selected readings from your history.") },
                    confirmButton = {
                        TextButton(onClick = {
                            activeSessions.filter { it.id in selectedIds }.forEach { onDeleteSession(it) }
                            selectedIds = emptySet()
                            showBulkDeleteDialog = false
                        }) { Text("Delete", color = HealthColors.strained) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showBulkDeleteDialog = false }) { Text("Cancel") }
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Data Insights",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = HealthColors.onSurface,
                    maxLines = 1,
                    softWrap = false
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedIds.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(HealthColors.strained.copy(alpha = 0.18f))
                                .border(1.dp, HealthColors.strained, RoundedCornerShape(10.dp))
                                .clickable { showBulkDeleteDialog = true }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Delete (${selectedIds.size})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = HealthColors.strained,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(HealthColors.innerSurface)
                            .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(12.dp))
                            .clickable { onToggleModel() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (useModel1) "Active: M1" else "Active: M2",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = HealthColors.neutral,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                selectedIds = if (selectAllChecked) emptySet() else allIds
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = selectAllChecked,
                            onCheckedChange = { checked ->
                                selectedIds = if (checked) allIds else emptySet()
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Select All",
                            fontSize = 12.sp,
                            color = HealthColors.subtitleColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Parameter Filter Chips
        item {
            var selectedParam by remember { mutableIntStateOf(0) }
            val paramChips = listOf("All", "Pulse & RSA", "SDNN & RMSSD", "Stress & Battery", "pNN50 & LF/HF")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                paramChips.forEachIndexed { idx, label ->
                    val isSelected = selectedParam == idx
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (isSelected) HealthColors.teal else HealthColors.innerSurface)
                            .border(
                                1.dp,
                                if (isSelected) HealthColors.teal else HealthColors.cardBorder,
                                RoundedCornerShape(50)
                            )
                            .clickable { selectedParam = idx }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) HealthColors.onAccent else HealthColors.subtitleColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // DAILY EXECUTIVE SUMMARY Card (Text-Emphasized)
        item {
            val activeGroup = dateGroups.firstOrNull { it.dateKey == expandedDateKey } ?: dateGroups.firstOrNull()
            val summaryDateTitle = activeGroup?.displayTitle?.substringAfter("• ") ?: dateTitleFmt.format(Date())
            val groupSessions = activeGroup?.dateSessions ?: emptyList()
            val avgRmssd = if (groupSessions.isNotEmpty()) groupSessions.map { it.rmssdStandard }.average().toInt() else 89
            val avgStress = if (groupSessions.isNotEmpty()) groupSessions.map { it.stressBaevsky }.average().toInt() else 21
            val nightGroup = nightSessions.filter { s ->
                activeGroup == null || dayKeyFmt.format(Date(s.timestamp)) == activeGroup.dateKey
            }
            val nightSummary = if (nightGroup.isNotEmpty()) {
                val nHr = nightGroup.map { it.heartRateAvg }.average().toInt()
                val nRmssd = nightGroup.map { it.rmssdStandard }.average().toInt()
                "Restful sleep with deep vagal recharge (RMSSD $nRmssd ms) and low resting pulse ($nHr BPM)."
            } else {
                "Restful sleep with deep vagal recharge and low cardiac strain."
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = HealthColors.cardBackground,
                border = BorderStroke(1.dp, HealthColors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "DAILY EXECUTIVE SUMMARY",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = HealthColors.teal,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = summaryDateTitle,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = HealthColors.titleColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = run {
                            val morning = groupSessions.filter {
                                val h = Calendar.getInstance().apply { timeInMillis = it.timestamp }.get(Calendar.HOUR_OF_DAY)
                                h in 6..11
                            }
                            val afternoon = groupSessions.filter {
                                val h = Calendar.getInstance().apply { timeInMillis = it.timestamp }.get(Calendar.HOUR_OF_DAY)
                                h in 12..16
                            }
                            val evening = groupSessions.filter {
                                val h = Calendar.getInstance().apply { timeInMillis = it.timestamp }.get(Calendar.HOUR_OF_DAY)
                                h in 17..21
                            }
                            val parts = mutableListOf<String>()
                            if (morning.isNotEmpty()) {
                                val mHr = morning.map { it.heartRateAvg }.average().toInt()
                                val mRmssd = morning.map { it.rmssdStandard }.average().toInt()
                                parts.add("Morning vagal tone started at ${mRmssd} ms (avg ${mHr} BPM)")
                            }
                            if (afternoon.isNotEmpty()) {
                                val aStress = afternoon.map { it.stressBaevsky }.average().toInt()
                                parts.add("followed by ${aStress}% work stress in the afternoon")
                            }
                            if (evening.isNotEmpty()) {
                                val eRmssd = evening.map { it.rmssdStandard }.average().toInt()
                                parts.add("Evening parasympathetic recovery reached ${eRmssd} ms, allowing comfortable down-regulation")
                            }
                            if (parts.isEmpty()) "No daytime sessions logged for this date."
                            else parts.joinToString(", ") + "."
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp
                        ),
                        color = HealthColors.onSurface
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1B2342))
                            .border(1.dp, Color(0xFF2E3B6E), RoundedCornerShape(12.dp))
                            .padding(14.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Night Sleep Recovery",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = nightSummary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = HealthColors.bodyColor,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedButton(
                        onClick = {
                            if (groupSessions.isNotEmpty()) {
                                PdfReportGenerator.generateFullDaySummaryReport(
                                    context = context,
                                    todaySessions = groupSessions,
                                    currentPacket = packet
                                )
                            }
                        },
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.2.dp, HealthColors.teal),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Download Day PDF",
                            tint = HealthColors.teal,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Download Day PDF",
                            color = HealthColors.teal,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        item {
            Text(
                text = "${if (selectedSubTab == "Daytime") "Daytime" else "Night"} Synced Records (${activeSessions.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = HealthColors.onSurface
            )
        }

        if (activeSessions.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(HealthColors.innerSurface)
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (selectedSubTab == "Daytime")
                            "No daytime records yet today (6 AM - 10 PM)."
                        else
                            "No nocturnal records yet (10 PM - 6 AM). Hourly measurements sync starting at 12 AM.",
                        style = MaterialTheme.typography.bodySmall,
                        color = HealthColors.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            item {
                val activeDay = dateGroups.firstOrNull { it.dateKey == expandedDateKey } ?: dateGroups.firstOrNull()
                var showDeleteDayDialog by remember { mutableStateOf(false) }

                if (showDeleteDayDialog && activeDay != null) {
                    AlertDialog(
                        onDismissRequest = { showDeleteDayDialog = false },
                        title = { Text("Delete ${activeDay.displayTitle}?") },
                        text = { Text("This will permanently delete all ${activeDay.dateSessions.size} readings for this day.") },
                        confirmButton = {
                            TextButton(onClick = {
                                activeDay.dateSessions.forEach { onDeleteSession(it) }
                                showDeleteDayDialog = false
                            }) { Text("Delete All (${activeDay.dateSessions.size})", color = HealthColors.strained) }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDeleteDayDialog = false }) { Text("Cancel") }
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Date-Wise Archive",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = HealthColors.titleColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (activeDay != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(HealthColors.strained.copy(alpha = 0.16f))
                                .border(1.dp, HealthColors.strained.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                .clickable { showDeleteDayDialog = true }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Delete Day (${activeDay.dateSessions.size})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HealthColors.strained,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            item {
                CredCardDeck(
                    items = dateGroups,
                    itemKey = { it.dateKey },
                    chipLabel = { it.shortChip },
                    viewDetailsLabel = "Toggle readings",
                    onViewDetails = { group ->
                        expandedDateKey = if (expandedDateKey == group.dateKey) null else group.dateKey
                    },
                    featuredContent = { group ->
                        val grpAvgHr = group.dateSessions.map { it.heartRateAvg }.average().toInt()
                        val grpAvgSdnn = group.dateSessions.map { it.sdnnStandard }.average().toInt()
                        val grpAvgRmssd = group.dateSessions.map { it.rmssdStandard }.average().toInt()
                        val grpAvgStress = group.dateSessions.map { it.stressBaevsky }.average().toInt()

                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = group.displayTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                                    color = HealthColors.titleColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(HealthColors.innerSurface)
                                        .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "${group.dateSessions.size} readings",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HealthColors.neutral,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SessionMetricTile(
                                    modifier = Modifier.weight(1f),
                                    label = "Avg Pulse",
                                    value = "$grpAvgHr BPM",
                                    status = "Mean HR",
                                    accentColor = HealthColors.strained
                                )
                                SessionMetricTile(
                                    modifier = Modifier.weight(1f),
                                    label = "SDNN",
                                    value = "$grpAvgSdnn ms",
                                    status = "Elasticity",
                                    accentColor = HealthColors.optimal
                                )
                                SessionMetricTile(
                                    modifier = Modifier.weight(1f),
                                    label = "Stress",
                                    value = "$grpAvgStress%",
                                    status = "RMSSD $grpAvgRmssd",
                                    accentColor = HealthColors.moderate
                                )
                            }
                        }
                    },
                    peekingHeaderContent = { group ->
                        val grpAvgHr = group.dateSessions.map { it.heartRateAvg }.average().toInt()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = group.displayTitle,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = HealthColors.titleColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${group.dateSessions.size} • $grpAvgHr BPM",
                                style = MaterialTheme.typography.labelSmall,
                                color = HealthColors.neutral,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                )
            }

            val expandedGroup = dateGroups.firstOrNull { it.dateKey == expandedDateKey }
            if (expandedGroup != null) {
                item {
                    Text(
                        text = "${expandedGroup.displayTitle} • Readings",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = HealthColors.subtitleColor
                    )
                }
                item {
                    CredCardDeck(
                        items = expandedGroup.dateSessions,
                        itemKey = { it.id },
                        chipLabel = { chipTimeFmt.format(Date(it.timestamp)) },
                        viewDetailsLabel = "View details",
                        onViewDetails = { session ->
                            val idx = sessions.indexOf(session).coerceAtLeast(0)
                            onOpenAllParameters(idx)
                        },
                        featuredContent = { session ->
                            TodayMeasurementFeedCardContent(
                                session = session,
                                onExportPdf = {
                                    PdfReportGenerator.generateAndShareReport(context, session, emptyList())
                                },
                                onDelete = { onDeleteSession(session) }
                            )
                        },
                        peekingHeaderContent = { session ->
                            ReadingPeekingHeader(
                                session = session,
                                onExportPdf = {
                                    PdfReportGenerator.generateAndShareReport(context, session, emptyList())
                                },
                                onDelete = { onDeleteSession(session) }
                            )
                        }
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(80.dp)) }
    }
}

// -------------------------------------------------------------------------------------------------
// 5. PRANAYAMA DETAIL VIEW
// -------------------------------------------------------------------------------------------------
@Composable
fun PranayamaDetailView(
    modifier: Modifier = Modifier,
    packet: TelemetryPacket,
    history: List<TelemetryPacket>,
    breathPacer: Float
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { Spacer(modifier = Modifier.height(10.dp)) }

        item {
            Text(
                text = "Pranayama Resonance",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                color = HealthColors.onSurface
            )
            Text(
                text = "0.1 Hz Baroreflex & Vagal Stimulation",
                style = MaterialTheme.typography.bodySmall,
                color = HealthColors.onSurfaceVariant
            )
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(HealthColors.cardBackground)
                    .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size((100 + breathPacer * 120).dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(HealthColors.neutral.copy(alpha = 0.5f), HealthColors.neutral.copy(alpha = 0.08f))
                            )
                        )
                )

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (breathPacer > 0.5f) "Inhale (5s)" else "Exhale (5s)",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = HealthColors.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "6.0 breaths/min pacer",
                        style = MaterialTheme.typography.labelSmall,
                        color = HealthColors.onSurfaceVariant
                    )
                }
            }
        }

        item {
            CombinedWaveformAndBreathingCanvas(
                history = history,
                breathingRate = packet.breathingRate,
                wavePhase = breathPacer * 6.28f,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
            )
        }

        item { Spacer(modifier = Modifier.height(80.dp)) }
    }
}

// -------------------------------------------------------------------------------------------------
// PULSEHRV SESSION TIMELINE ITEM
// -------------------------------------------------------------------------------------------------
@Composable
fun PulseHrvSessionTimelineItem(session: MeasurementSession) {
    val dateFormat = SimpleDateFormat("d MMM", Locale.getDefault())
    val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
    val date = Date(session.timestamp)
    val formattedDate = dateFormat.format(date)
    val formattedTime = timeFormat.format(date)
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier.width(62.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = formattedDate,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                color = HealthColors.titleColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = formattedTime,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                color = HealthColors.captionColor,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(HealthColors.cardBackground)
                .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(18.dp))
                .padding(14.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        if (session.triggerType.contains("HOURLY"))
                                            listOf(Color(0xFF254B77), Color(0xFF1E3A5F))
                                        else
                                            listOf(Color(0xFF1E4620), Color(0xFF1B391E))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Favorite,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (session.triggerType.contains("HOURLY")) "Hourly HRV Sync" else "180s Spot Test",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = HealthColors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$formattedDate, $formattedTime",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                color = HealthColors.onSurfaceMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${session.heartRateAvg} BPM",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = HealthColors.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "SDNN ${session.sdnnStandard.toInt()} ms",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 12.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = HealthColors.optimal,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Stress: M1 ${session.stressBaevsky}% | M2 ${session.stressVagal}%",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                        color = HealthColors.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Energy: M1 ${session.energyWelltory}%",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                        color = HealthColors.neutral,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                if (expanded) {
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = HealthColors.divider)
                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Dual-model metrics (180s):",
                        style = MaterialTheme.typography.titleSmall,
                        color = HealthColors.neutral,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Calming Brake (RMSSD): M1 ${session.rmssdStandard} ms  •  M2 (Peak): ${session.rmssdPeak} ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = HealthColors.optimal
                    )
                    Text(
                        text = "Rhythm Variety (pNN50): M1 ${session.pnn50Standard}%  •  M2 (RSA): ${session.pnn50Rsa}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = HealthColors.moderate
                    )
                    Text(
                        text = "Stress Index (Baevsky SI): ${session.baevskySi} (AMo: ${session.amo50Pct}%, Mo: ${session.modaMs}ms, Range: ${session.mxdmnSec}s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = HealthColors.onSurfaceVariant
                    )
                    Text(
                        text = "Respiration: ${session.breathingRateAvg} /m  •  Coherence: ${session.coherenceScore}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = HealthColors.neutral
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    val timelineContext = LocalContext.current
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(HealthColors.innerSurface)
                            .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(8.dp))
                            .clickable {
                                PdfReportGenerator.generateAndShareReport(timelineContext, session, emptyList())
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Save PDF",
                            tint = HealthColors.neutral,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Save / Export PulseHRV PDF",
                            style = MaterialTheme.typography.labelSmall,
                            color = HealthColors.subtitleColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// 6. BOTTOM NAVIGATION (Feed, Center Heart Button, Data)
// -------------------------------------------------------------------------------------------------
@Composable
fun PulseHrvBottomNavigation(
    activeTab: PulseHrvNavTab,
    onTabSelected: (PulseHrvNavTab) -> Unit
) {
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = HealthColors.onSurface,
        selectedTextColor = HealthColors.onSurface,
        indicatorColor = HealthColors.teal.copy(alpha = 0.22f),
        unselectedIconColor = HealthColors.onSurfaceMuted,
        unselectedTextColor = HealthColors.onSurfaceMuted
    )
    Column {
        HorizontalDivider(color = HealthColors.cardBorder, thickness = 1.dp)
        NavigationBar(
            containerColor = HealthColors.cardBackground,
            tonalElevation = 0.dp
        ) {
            NavigationBarItem(
                selected = activeTab == PulseHrvNavTab.FEED,
                onClick = { onTabSelected(PulseHrvNavTab.FEED) },
                icon = { Icon(Icons.Default.Home, contentDescription = null) },
                label = { Text("Feed", maxLines = 1) },
                colors = itemColors
            )
            NavigationBarItem(
                selected = activeTab == PulseHrvNavTab.DATA,
                onClick = { onTabSelected(PulseHrvNavTab.DATA) },
                icon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                label = { Text("Data Insights", maxLines = 1) },
                colors = itemColors
            )
            NavigationBarItem(
                selected = activeTab == PulseHrvNavTab.SETTINGS,
                onClick = { onTabSelected(PulseHrvNavTab.SETTINGS) },
                icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                label = { Text("Settings", maxLines = 1) },
                colors = itemColors
            )
        }
    }
}

/** Manual 3-minute reading button. Sits above the navigation bar (Scaffold FAB slot), never inside it. */
@Composable
fun ManualMeasureFab(
    isMeasuring: Boolean,
    remainingSeconds: Int,
    isConnected: Boolean = true,
    isOnBody: Boolean = true,
    isCharging: Boolean = false,
    onMeasureClicked: () -> Unit
) {
    val running = isMeasuring && remainingSeconds > 0
    val canStart = isConnected && isOnBody && !isCharging
    val disabled = !canStart && !running
    val label = when {
        running -> "Stop • ${remainingSeconds / 60}:${(remainingSeconds % 60).toString().padStart(2, '0')}"
        disabled && isCharging -> "Watch charging"
        disabled && !isConnected -> "Watch offline"
        disabled -> "Wear watch"
        else -> "Manual reading"
    }
    val short = when {
        running -> "${remainingSeconds / 60}:${(remainingSeconds % 60).toString().padStart(2, '0')}"
        disabled && isCharging -> "Charging"
        disabled && !isConnected -> "Offline"
        disabled -> "Wear\nwatch"
        else -> "Take\nreading"
    }
    val heart = androidx.compose.foundation.shape.GenericShape { sz, _ ->
        val w = sz.width; val h = sz.height
        moveTo(w / 2f, h * 0.98f)
        cubicTo(w * 0.1f, h * 0.68f, -w * 0.02f, h * 0.38f, w * 0.12f, h * 0.16f)
        cubicTo(w * 0.26f, -h * 0.04f, w * 0.46f, h * 0.02f, w / 2f, h * 0.2f)
        cubicTo(w * 0.54f, h * 0.02f, w * 0.74f, -h * 0.04f, w * 0.88f, h * 0.16f)
        cubicTo(w * 1.02f, h * 0.38f, w * 0.9f, h * 0.68f, w / 2f, h * 0.98f)
        close()
    }
    Surface(
        onClick = onMeasureClicked,
        shape = heart,
        color = if (disabled) HealthColors.innerSurface else Color(0xFFDC2626),
        contentColor = if (disabled) HealthColors.subtitleColor else Color.White,
        shadowElevation = 6.dp,
        modifier = Modifier.size(width = 96.dp, height = 88.dp).semantics { contentDescription = label }
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(bottom = 14.dp)) {
            Text(
                short, fontWeight = FontWeight.Bold, fontSize = if (running) 16.sp else 13.sp, lineHeight = 15.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}

@Composable
fun NavButton(
    icon: ImageVector,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (isSelected) HealthColors.onSurface else HealthColors.onSurfaceMuted,
            modifier = Modifier.size(23.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
            color = if (isSelected) HealthColors.onSurface else HealthColors.onSurfaceMuted,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun DualMetricRow(name: String, model1Val: String, model2Val: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Text(text = name, style = MaterialTheme.typography.labelSmall, color = HealthColors.onSurfaceVariant, fontWeight = FontWeight.Medium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = "M1: $model1Val", style = MaterialTheme.typography.labelSmall, color = HealthColors.optimal)
            Text(text = "M2: $model2Val", style = MaterialTheme.typography.labelSmall, color = HealthColors.moderate)
        }
    }
}


