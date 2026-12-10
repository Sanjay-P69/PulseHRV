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

// -------------------------------------------------------------------------------------------------
// ALL MEASURED PARAMETERS & DAILY RECORDS DIALOG (Opened by clicking arrow on Feed Liquid Card)
// -------------------------------------------------------------------------------------------------
@Composable
fun AllParametersAndDailyRecordsDialog(
    packet: TelemetryPacket,
    sessions: List<MeasurementSession>,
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
                            text = "From your watch",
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

                    // Parameter 3: SDNN
                    item {
                        val sdnnM1 = selectedSession?.sdnnStandard ?: packet.sdnnStandard
                        ParameterCard("3. Heart Elasticity (SDNN)", "${sdnnM1.toInt()} ms", "Overall variability of beat intervals", HealthColors.optimal)
                    }

                    // Parameter 4: RMSSD
                    item {
                        val rmssdM1 = selectedSession?.rmssdStandard ?: packet.rmssdStandard
                        ParameterCard("4. Calming Brake Power (RMSSD)", "$rmssdM1 ms", "Beat-to-beat recovery signal (successive differences)", HealthColors.optimal)
                    }

                    // Parameter 5: pNN50
                    item {
                        val pnnM1 = selectedSession?.pnn50Standard ?: packet.pnn50Standard
                        ParameterCard("5. Rhythm Variety (pNN50)", "$pnnM1%", "Share of beat changes over 50 ms", HealthColors.moderate)
                    }

                    // Parameter 6: Stress Score
                    item {
                        val strM1 = selectedSession?.stressBaevsky ?: packet.stressBaevsky
                        val si = selectedSession?.baevskySi ?: 20
                        ParameterCard("6. Stress Tension Score", "$strM1%", "From Baevsky stress index: $si", HealthColors.strained)
                    }

                    // Parameter 7: Energy Score
                    item {
                        val engM1 = selectedSession?.energyWelltory ?: packet.energyWelltory
                        ParameterCard("7. Body Energy Battery", "$engM1", "Energy score out of 100", HealthColors.neutral)
                    }

                    // Parameter 8: Respiration & Coherence
                    item {
                        val resp = selectedSession?.breathingRateAvg ?: packet.breathingRate
                        val coh = selectedSession?.coherenceScore ?: packet.coherenceScore
                        ParameterCard(
                            "8. Respiration & Coherence",
                            if (resp > 0f) "${"%.1f".format(resp)} breaths/min" else "Not measured",
                            // Coherence has its own availability: slow breathing hides the rate but raises coherence
                            listOfNotNull(
                                if (coh > 0) "Coherence: $coh%" else if (resp > 0f) "Coherence: n/a" else null,
                                if (resp > 0f) null else "Reading too short, or no clear breathing rhythm"
                            ).joinToString("  •  "),
                            HealthColors.optimal
                        )
                    }

                    // Parameter 9: Spectral Power
                    item {
                        val lfHf = selectedSession?.lfHfRatio ?: packet.lfHfRatio
                        // LF/HF powers exist only for the live reading; a saved reading has just the ratio
                        val live = selectedSession == null && packet.lfPower > 0f
                        ParameterCard(
                            "9. Spectral Frequency (LF/HF)",
                            if (lfHf > 0f) "Ratio: ${"%.2f".format(lfHf)}" else "Ratio: n/a",
                            if (live) "LF Power: ${"%.0f".format(packet.lfPower)} ms²  •  HF Power: ${"%.0f".format(packet.hfPower)} ms²"
                            else "Balance of stress and rest signals",
                            HealthColors.accent
                        )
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
                                    sdnnStandard = packet.sdnnStandard,
                                    pnn50Standard = packet.pnn50Standard,
                                    baevskySi = (packet.stressBaevsky * 2.5f).coerceIn(30f, 350f),
                                    stressBaevsky = packet.stressBaevsky,
                                    energyWelltory = packet.energyWelltory,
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




