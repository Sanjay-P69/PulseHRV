package com.pulsehrv.app.mobile.ui.feed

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
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.ui.reading.*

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
    wavePhase: Float,
    isMeasuring: Boolean,
    remainingSeconds: Int,
    onStopMeasuring: () -> Unit,
    onOpenAllParameters: (Int) -> Unit,
    onDeleteSession: (MeasurementSession) -> Unit = {},
    onConnectClicked: () -> Unit
) {
    var selectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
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

        // SECTION 2: TODAY'S SUMMARY — one card: headline, night recovery (with Health Connect sleep),
        // daytime, recommendation, progress charts, then PulseHRV exercise (collapsed) at the bottom.
        item { SectionTitle("Today's Summary") }
        item {
            DailySummaryProgressCard(
                todayMeasurements = todayMeasurements,
                onExportDayPdf = {
                    PdfReportGenerator.generateFullDaySummaryReport(context, todayMeasurements, packet)
                },
                footer = {
                    ExerciseSection(
                        packet = packet,
                        canStart = isConnected && packet.isOnBody && !isCharging,
                        sessions = todayExercise,
                        allSessions = sessions,
                        onStart = { TelemetryRepository.triggerWatchExercise(context, true) },
                        onStop = { TelemetryRepository.triggerWatchExercise(context, false) },
                        embedded = true
                    )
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
                        text = if (selectMode) "${selectedIds.size} selected" else "Today's Readings",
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
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                if (selectMode) {
                    val allSel = todayMeasurements.isNotEmpty() && todayMeasurements.all { it.id in selectedIds }
                    TextButton(onClick = { selectedIds = if (allSel) emptySet() else todayMeasurements.map { it.id }.toSet() }) {
                        Text(if (allSel) "Clear" else "Select all", color = HealthColors.teal)
                    }
                    TextButton(onClick = { confirmDelete = true }, enabled = selectedIds.isNotEmpty()) {
                        Text("Delete", color = if (selectedIds.isNotEmpty()) HealthColors.strained else HealthColors.captionColor)
                    }
                    TextButton(onClick = { selectMode = false; selectedIds = emptySet() }) {
                        Text("Done", color = HealthColors.subtitleColor)
                    }
                } else {
                if (todayMeasurements.isNotEmpty()) {
                    TextButton(onClick = { selectMode = true }) { Text("Select", color = HealthColors.teal) }
                }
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
                        maxLines = 1
                    )
                }
                }
            }
            if (confirmDelete) {
                AlertDialog(
                    onDismissRequest = { confirmDelete = false },
                    title = { Text("Delete ${selectedIds.size} ${if (selectedIds.size == 1) "reading" else "readings"}?") },
                    text = { Text("This permanently removes them from your history.") },
                    confirmButton = {
                        TextButton(onClick = {
                            todayMeasurements.filter { it.id in selectedIds }.forEach { MeasurementHistoryRepository.deleteSession(it.id) }
                            selectedIds = emptySet(); selectMode = false; confirmDelete = false
                        }) { Text("Delete", color = HealthColors.strained) }
                    },
                    dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
                )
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
                            text = "Wear your watch snugly and tap the heart button below to record a 3-minute reading.",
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
                    onDelete = { session -> onDeleteSession(session) },
                    selectMode = selectMode,
                    selectedIds = selectedIds,
                    onToggleSelect = { s -> selectedIds = if (s.id in selectedIds) selectedIds - s.id else selectedIds + s.id }
                )
            }
        }
    }
}




// -------------------------------------------------------------------------------------------------
// SECTION 2: DAY'S OVERALL STATUS CARD (2x2 Grid + Baseline Comparison + Collapsible Drawers)
// -------------------------------------------------------------------------------------------------








@Composable
fun TodayMeasurementFeedCardContent(
    session: MeasurementSession,
    onExportPdf: () -> Unit,
    onDelete: () -> Unit
) = StoryReadingCardContent(session, onExportPdf, onDelete)





