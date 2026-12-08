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
                            maxLines = 1,
                            softWrap = false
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
                        maxLines = 1,
                        softWrap = false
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
                            "${it.getTriggerLabel()} • $timeStr"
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




