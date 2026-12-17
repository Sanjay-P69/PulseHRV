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
import com.pulsehrv.app.mobile.data.isWatchCharging
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsehrv.app.mobile.ui.reading.*

/**
 * Feed (home) tab: status header, score card, today's summary and today's readings.
 * Draws [FeedViewModel]'s state; watch state and the measuring countdown come from the main screen.
 */
@Composable
fun FeedScreen(
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    packet: TelemetryPacket,
    isConnected: Boolean,
    isMeasuring: Boolean,
    remainingSeconds: Int,
    onStopMeasuring: () -> Unit,
    onDeleteSession: (MeasurementSession) -> Unit = {},
    onConnectClicked: () -> Unit,
    onStartPractice: (String) -> Unit = {},
    onBrowsePractices: () -> Unit = {},
    viewModel: FeedViewModel = viewModel(factory = FeedViewModel.Factory)
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current // the PDF's Open / Share dialog needs the screen
    var selectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val lastSession = state.lastReading
    val todayMeasurements = state.todayReadings
    LaunchedEffect(Unit) { viewModel.onShown() }
    val isCharging = packet.isWatchCharging

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 168.dp),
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
                        color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }
        }
        // One score card replaces the old overview (waveform + rings) so the summary isn't repeated
        // Morning readiness (until 2 PM): last night in one sentence plus Activity / Daily load chips
        state.lastNight?.takeIf { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) < 14 }?.let { n ->
            item { MorningReadinessCard(n) }
        }
        item { ScoreHeroCard(lastSession = lastSession, baseline = state.baseline) }
        item { com.pulsehrv.app.mobile.ui.pranayama.PranayamaFeedCard(state.allSessions, onStartPractice, onBrowsePractices) }

        // SECTION 2: TODAY'S SUMMARY — one card: headline, night recovery (with Health Connect sleep),
        // daytime, recommendation, progress charts, then PulseHRV exercise (collapsed) at the bottom.
        item { SectionTitle("Today's Summary") }
        item {
            DailySummaryProgressCard(
                todayMeasurements = todayMeasurements,
                briefing = state.briefing,
                baseline = state.baseline,
                onExportDayPdf = { viewModel.shareDayPdf(context, packet) },
                week = remember(state.allSessions) { ReadingTrends.daily(state.allSessions, 7) },
                footer = {
                    ExerciseSection(
                        packet = packet,
                        canStart = isConnected && packet.isOnBody && !isCharging,
                        sessions = state.todayExercise,
                        allSessions = state.allSessions,
                        onStart = { viewModel.startExercise() },
                        onStop = { viewModel.stopExercise() },
                        workouts = state.workouts,
                        userProfile = state.userProfile,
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
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = TypeScale.title, fontWeight = FontWeight.Bold),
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
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = TypeScale.caption),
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
                        .clickable { viewModel.shareDayPdf(context, packet) }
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
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = TypeScale.caption),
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
                            viewModel.deleteReadings(selectedIds)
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
                    baseline = state.baseline,
                    history = state.allSessions,
                    onExportPdf = { session -> viewModel.shareReadingPdf(context, session) },
                    onDelete = { session -> onDeleteSession(session) },
                    selectMode = selectMode,
                    selectedIds = selectedIds,
                    onToggleSelect = { s -> selectedIds = if (s.id in selectedIds) selectedIds - s.id else selectedIds + s.id },
                    onLongPress = { s -> selectMode = true; selectedIds = setOf(s.id) }
                )
            }
        }
    }
}
