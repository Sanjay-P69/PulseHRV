package com.pulsehrv.app.mobile

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

/** One exercise-mode session rebuilt from its 30 s segments and cool-down. */
data class ExerciseSession(val segments: List<MeasurementSession>, val cooldown: MeasurementSession?) {
    val start: Long get() = segments.first().timestamp - segments.first().durationSeconds * 1000L
    val end: Long get() = segments.last().timestamp
    val durationMin: Int get() = (segments.sumOf { it.durationSeconds } / 60f).roundToInt()
    val avgHr: Int get() = (segments.sumOf { it.heartRateAvg * it.durationSeconds }.toFloat() / segments.sumOf { it.durationSeconds }.coerceAtLeast(1)).roundToInt()
    val peakHr: Int get() = segments.maxOf { it.heartRateMax }
    /** Heart-rate drop in the first minute after stopping: HR at stop minus the lowest HR in the cool-down. */
    val recoveryDrop: Int? get() = cooldown?.let { (segments.last().heartRateAvg - it.heartRateMin).coerceAtLeast(0) }
    val zoneMinutes: List<Pair<String, Float>> get() {
        val bands = listOf("Under 100" to (0 until 100), "100–129" to (100 until 130), "130–159" to (130 until 160), "160+" to (160 until 300))
        return bands.map { (label, r) -> label to segments.filter { it.heartRateAvg in r }.sumOf { it.durationSeconds } / 60f }
    }

    companion object {
        /** Groups exercise segments that are less than 5 minutes apart. */
        fun fromSessions(all: List<MeasurementSession>): List<ExerciseSession> {
            val ex = all.filter { it.isExercise }.sortedBy { it.timestamp }
            val groups = mutableListOf<MutableList<MeasurementSession>>()
            for (s in ex) {
                val last = groups.lastOrNull()?.lastOrNull()
                if (last == null || s.timestamp - last.timestamp > 5 * 60_000L) groups.add(mutableListOf(s)) else groups.last().add(s)
            }
            return groups.mapNotNull { g ->
                val cool = g.lastOrNull { it.stageTag == "EXERCISE_COOLDOWN" }
                val segs = g.filter { it.stageTag != "EXERCISE_COOLDOWN" }
                if (segs.isEmpty()) null else ExerciseSession(segs, cool)
            }.sortedByDescending { it.start }
        }
    }
}

/**
 * Feed's Exercise section: collapsed to one status line by default. Expanded, it holds the
 * Start/Stop control and today's exercise sessions. Running state comes from the watch's
 * telemetry, so starting or stopping on either device shows on both.
 */
@Composable
fun ExerciseSection(
    packet: TelemetryPacket,
    canStart: Boolean,
    sessions: List<ExerciseSession>,
    allSessions: List<MeasurementSession>,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val workouts by HealthConnectRepository.workouts.collectAsState()
    val profile by HealthConnectRepository.profile.collectAsState()
    val baseline = remember(allSessions) { ReadingInsights.baseline(allSessions) }
    val dayStart = remember {
        Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    }
    val todayWorkouts = remember(workouts) { workouts.filter { it.start >= dayStart }.sortedBy { it.start } }
    val context = androidx.compose.ui.platform.LocalContext.current
    val userProfile = remember(profile) { UserProfile.load(context, profile) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // A packet older than 20 s means the watch went quiet, so don't keep showing "running".
    val fresh = now - packet.timestamp < 20_000L
    val watchRunning = packet.isExercising && fresh
    val coolDown = watchRunning && packet.exerciseCoolDown
    var pending by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(watchRunning, coolDown) { pending = null }
    LaunchedEffect(pending) { if (pending != null) { kotlinx.coroutines.delay(10_000L); pending = null } }
    val running = pending ?: watchRunning
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000L) } }
    val elapsed = if (watchRunning) packet.exerciseElapsedSec + ((now - packet.timestamp) / 1000).toInt().coerceAtLeast(0) else 0
    val status = when {
        coolDown -> "cooling down"
        running && watchRunning -> "running ${elapsed / 60}:${(elapsed % 60).toString().padStart(2, '0')}"
        running -> "starting…"
        sessions.isNotEmpty() -> "${sessions.size} today · not running"
        else -> "not running"
    }
    Surface(
        shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, if (running) HealthColors.strained else HealthColors.cardBorder), modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.animateContentSize()) {
            Row(
                Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Exercise", color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text(" · $status", color = if (running) HealthColors.strained else HealthColors.subtitleColor, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1)
                Icon(
                    if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse exercise" else "Expand exercise",
                    tint = HealthColors.subtitleColor
                )
            }
            if (expanded) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            when {
                                coolDown -> "Stay still: measuring 1-minute heart-rate recovery."
                                running -> "Readings every 30 s on the watch. Tap Stop, then stay still for 1 minute."
                                canStart -> "Measure continuously on the watch during a workout."
                                else -> "Needs the watch connected, on your wrist and off the charger."
                            },
                            color = HealthColors.subtitleColor, fontSize = 13.sp, modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { if (running) { pending = false; onStop() } else { pending = true; onStart() } },
                            enabled = !coolDown && (running || canStart),
                            colors = ButtonDefaults.buttonColors(containerColor = if (running) HealthColors.strained else HealthColors.teal, contentColor = HealthColors.onAccent),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text(if (running) "Stop" else "Start", fontWeight = FontWeight.SemiBold) }
                    }
                    if (todayWorkouts.isNotEmpty()) {
                        val tf = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
                        Text("Health Connect workouts today", color = HealthColors.titleColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        todayWorkouts.forEach { w ->
                            Row {
                                Text(w.title ?: w.type, color = HealthColors.bodyColor, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                Text("${tf.format(Date(w.start))} · ${w.durationMin} min", color = HealthColors.subtitleColor, fontSize = 13.sp)
                            }
                        }
                        HorizontalDivider(color = HealthColors.divider)
                    }
                    if (sessions.isEmpty()) {
                        Text("No exercise measured with the watch today.", color = HealthColors.bodyColor, fontSize = 14.sp)
                    } else {
                        sessions.forEachIndexed { i, e ->
                            if (i > 0) HorizontalDivider(color = HealthColors.divider)
                            val hc = todayWorkouts.firstOrNull { it.start < e.end && it.end > e.start }
                            val pre = allSessions.filter { !it.isExercise && !it.isLowQuality && it.rmssdStandard > 0f && it.timestamp < e.start && e.start - it.timestamp < 3 * 3600_000L }
                                .maxByOrNull { it.timestamp }
                            ExerciseSessionDetails(e, hc?.let { it.title ?: it.type } ?: "Exercise", pre?.rmssdStandard, baseline.rmssd, userProfile.caloriesKeytel(e.avgHr, e.durationMin))
                        }
                        Text("HRV during exercise is less precise than at rest, so these readings are left out of your daily averages.", color = HealthColors.captionColor, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseSessionDetails(e: ExerciseSession, type: String, preRmssd: Float?, baselineRmssd: Float, calories: Int?) {
    val fmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(type, color = HealthColors.titleColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text("${fmt.format(Date(e.start))}–${fmt.format(Date(e.end))} · ${e.segments.size} segments" + (calories?.let { " · about $it kcal" } ?: ""), color = HealthColors.subtitleColor, fontSize = 13.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExStat("Duration", "${e.durationMin} min", Modifier.weight(1f))
            ExStat("Avg HR", "${e.avgHr}", Modifier.weight(1f))
            ExStat("Peak HR", "${e.peakHr}", Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExStat("1‑min drop", e.recoveryDrop?.let { "$it bpm" } ?: "–", Modifier.weight(1f))
            ExStat("Cool-down RMSSD", e.cooldown?.rmssdStandard?.takeIf { it > 0f }?.let { "${it.roundToInt()} ms" } ?: "–", Modifier.weight(1f))
            ExStat("Cool-down HR", e.cooldown?.heartRateAvg?.takeIf { it > 0 }?.let { "$it" } ?: "–", Modifier.weight(1f))
        }
        Text("Time by heart rate", color = HealthColors.titleColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        val total = e.zoneMinutes.sumOf { it.second.toDouble() }.toFloat().coerceAtLeast(0.01f)
        e.zoneMinutes.forEach { (label, min) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$label bpm", color = HealthColors.subtitleColor, fontSize = 13.sp, modifier = Modifier.width(96.dp))
                Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(HealthColors.innerSurface)) {
                    Box(Modifier.fillMaxWidth(min / total).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(HealthColors.teal))
                }
                Text(" ${min.roundToInt()} min", color = HealthColors.bodyColor, fontSize = 13.sp, modifier = Modifier.width(56.dp))
            }
        }
        val coolRmssd = e.cooldown?.rmssdStandard?.takeIf { it > 0f }
        if (coolRmssd != null) {
            val ref = preRmssd ?: baselineRmssd
            val refName = if (preRmssd != null) "your reading before exercise" else "your normal"
            val pct = if (ref > 0f) ((coolRmssd - ref) / ref * 100).roundToInt() else 0
            Text(
                "HRV recovery: cool-down RMSSD ${coolRmssd.roundToInt()} ms, ${if (pct >= 0) "+" else ""}$pct% vs $refName (${ref.roundToInt()} ms). " +
                    if (pct >= -30) "Your nervous system is bouncing back well." else "Still suppressed, as expected right after hard effort; check again in an hour.",
                color = HealthColors.bodyColor, fontSize = 14.sp, lineHeight = 20.sp
            )
        }
        val drop = e.recoveryDrop
        Text(
            when {
                drop == null -> "Stay still for a minute after tapping Stop to measure heart-rate recovery."
                drop >= 20 -> "Heart rate fell $drop bpm in the first minute: quick recovery."
                drop >= 12 -> "Heart rate fell $drop bpm in the first minute: normal recovery."
                else -> "Heart rate fell only $drop bpm in the first minute. Slow recovery can follow fatigue, heat or dehydration; ease off if it stays low."
            },
            color = HealthColors.bodyColor, fontSize = 14.sp, lineHeight = 20.sp
        )
    }
}
@Composable
private fun ExStat(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(HealthColors.innerSurface).padding(8.dp)) {
        Text(label, color = HealthColors.captionColor, fontSize = 12.sp, maxLines = 1)
        Text(value, color = HealthColors.titleColor, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Health Connect data for today: last night's sleep (with stages) and today's workouts. */
@Composable
fun HealthConnectDayCard() {
    val sleeps by HealthConnectRepository.sleep.collectAsState()
    val workouts by HealthConnectRepository.workouts.collectAsState()
    val connected by HealthConnectRepository.connected.collectAsState()
    val dayStart = remember {
        Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    }
    val night = remember(sleeps) { HealthConnectRepository.lastNight(dayStart) }
    val today = remember(workouts) { workouts.filter { it.start >= dayStart }.sortedBy { it.start } }
    val tf = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    fun hm(min: Long) = if (min >= 60) "${min / 60} h ${min % 60} min" else "$min min"
    Surface(
        shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder), modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Sleep & exercise · Health Connect", color = HealthColors.subtitleColor, fontSize = 13.sp)
            if (!connected) {
                Text("Connect Health Connect in Settings to see last night's sleep and today's workouts here.", color = HealthColors.bodyColor, fontSize = 14.sp)
                return@Column
            }
            if (night != null) {
                Text("Sleep  ${hm(night.durationMin)}", color = HealthColors.titleColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("${tf.format(Date(night.start))} – ${tf.format(Date(night.end))}", color = HealthColors.subtitleColor, fontSize = 13.sp)
                if (night.stages.isNotEmpty()) {
                    Text(night.stages.entries.sortedByDescending { it.value }.joinToString("  ·  ") { "${it.key} ${hm(it.value)}" },
                        color = HealthColors.bodyColor, fontSize = 13.sp)
                }
            } else {
                Text("No sleep recorded for last night.", color = HealthColors.bodyColor, fontSize = 14.sp)
            }
            HorizontalDivider(color = HealthColors.divider)
            if (today.isEmpty()) {
                Text("No workouts recorded today.", color = HealthColors.bodyColor, fontSize = 14.sp)
            } else {
                today.forEach { w ->
                    Row {
                        Text(w.title ?: w.type, color = HealthColors.titleColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("${tf.format(Date(w.start))} · ${hm(w.durationMin)}", color = HealthColors.subtitleColor, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
