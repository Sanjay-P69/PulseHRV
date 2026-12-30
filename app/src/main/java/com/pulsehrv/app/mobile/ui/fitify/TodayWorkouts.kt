package com.pulsehrv.app.mobile.ui.fitify

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.ui.workout.WorkoutReportDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Today: only today's workouts. Earlier ones are in History; importing is in Settings. Nothing when there are none. */
@Composable
fun TodayWorkouts(viewModel: FitifyViewModel = viewModel(), now: Long = System.currentTimeMillis()) {
    val data by viewModel.data.collectAsState()
    val today = remember(data, ReadingTrends.dayStart(now)) { data.workouts.filter { ReadingTrends.dayStart(it.start) == ReadingTrends.dayStart(now) } }
    var report by remember { mutableStateOf(false) }
    // Workouts from other apps that share with Health Connect: name, time and minutes.
    val context = androidx.compose.ui.platform.LocalContext.current
    val setup by remember { com.pulsehrv.app.mobile.data.AppSetup.state(context) }.collectAsState()
    val hc by HealthConnectRepository.workouts.collectAsState()
    val others = remember(hc, setup, ReadingTrends.dayStart(now)) {
        val pk = setup.apps.associateBy { it.pkg }
        hc.filter { it.source in pk && ReadingTrends.dayStart(it.start) == ReadingTrends.dayStart(now) }.map { it to pk.getValue(it.source).name }
    }
    if (today.isEmpty() && others.isEmpty()) return
    if (today.isNotEmpty()) WorkoutsCard("Today's exercise", today, data.muscles) { report = true }
    if (others.isNotEmpty()) {
        if (today.isEmpty()) Text("Today's exercise", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 20.dp, top = Space.xl, bottom = Space.s))
        val time = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
        Surface(Modifier.padding(start = Space.l, end = Space.l, top = Space.s).fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = HealthColors.cardBackground) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                others.forEach { (w, app) ->
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(w.title ?: w.type, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text("${time.format(Date(w.start))} · ${w.durationMin} min", color = HealthColors.subtitleColor, fontSize = 14.sp)
                    }
                    Text("From $app", color = HealthColors.subtitleColor, fontSize = 14.sp)
                }
            }
        }
    }
    if (report) WorkoutReportDialog(today, data.muscles, backTo = "Today") { report = false }
}

/**
 * A day's workouts (option B, chosen 21 Dec): one line of totals with symbols, a bar of the workouts in time order with a
 * colour each. The whole card opens the workout report, which has the body figure and muscles (owner, 23 Dec).
 */
@Composable
fun WorkoutsCard(title: String, workouts: List<FitifyWorkout>, muscles: Map<String, com.pulsehrv.app.mobile.fitify.Muscles> = emptyMap(),
                 modifier: Modifier = Modifier.padding(start = Space.l, end = Space.l, top = Space.xl),
                 /** History: the body and muscles wait behind "Read more". */ compact: Boolean = false, onOpen: () -> Unit) {
    var more by androidx.compose.runtime.saveable.rememberSaveable(workouts.firstOrNull()?.start) { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val time = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val sorted = workouts.sortedBy { it.start }
    val from = sorted.first().start; val to = sorted.last().start + sorted.last().minutes * 60_000L
    val pulled by com.pulsehrv.app.mobile.data.Refresh.tick.collectAsState()
    val bpm by produceState<Int?>(null, from, to, pulled) { value = HealthConnectRepository.heartRate(context, from, to).takeIf { it.size > 2 }?.map { it.second }?.average()?.toInt() }
    val top = remember(workouts, muscles) { com.pulsehrv.app.mobile.workout.WorkoutDay.muscleLevels(workouts, muscles).take(3) }
    val shades = listOf(HealthColors.teal, HealthColors.muscle(2), HealthColors.zones[0], HealthColors.muscle(4), HealthColors.zones[1])
    if (!compact) Text(title, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = modifier.padding(start = Space.xs, bottom = Space.s).semantics { heading() })
    Surface(onClick = { if (compact) more = !more else onOpen() }, modifier = if (compact) modifier.fillMaxWidth() else Modifier.padding(horizontal = Space.l).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground,
        border = if (compact) androidx.compose.foundation.BorderStroke(1.dp, HealthColors.zones[3]) else null) {
        Column(Modifier.padding(18.dp)) {
            if (compact) Text(title, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = Space.s).semantics { heading() })
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(com.pulsehrv.app.mobile.ui.common.AppIcons.clock, null, tint = HealthColors.subtitleColor, modifier = Modifier.size(18.dp))
                Text("${workouts.sumOf { it.minutes }} min", color = HealthColors.titleColor, fontSize = TypeScale.body)
                Icon(com.pulsehrv.app.mobile.ui.common.AppIcons.fire, null, tint = HealthColors.zones[3], modifier = Modifier.padding(start = 8.dp).size(18.dp))
                Text("${workouts.sumOf { it.calories }} cal", color = HealthColors.titleColor, fontSize = TypeScale.body)
                bpm?.let {
                    Icon(com.pulsehrv.app.mobile.ui.common.AppIcons.heart, null, tint = HealthColors.strained, modifier = Modifier.padding(start = 8.dp).size(18.dp))
                    Text(if (compact) "$it bpm" else "avg $it bpm", color = HealthColors.titleColor, fontSize = TypeScale.body)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(14.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                sorted.forEachIndexed { i, w -> Box(Modifier.weight(w.minutes.coerceAtLeast(1).toFloat()).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(shades[i % shades.size])) }
            }
            sorted.forEachIndexed { i, w ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(shades[i % shades.size]))
                    Text(w.name, color = HealthColors.titleColor, fontSize = TypeScale.body, maxLines = 1, modifier = Modifier.padding(start = 8.dp).weight(1f))
                    Text("${time.format(Date(w.start))} · ${w.minutes} min", color = HealthColors.subtitleColor, fontSize = 14.sp)
                }
            }
            if (top.isNotEmpty() && compact && more) {
                HorizontalDivider(Modifier.padding(top = 14.dp, bottom = 12.dp), color = HealthColors.divider)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    com.pulsehrv.app.mobile.ui.workout.BodyMap(top.toMap(), Modifier.width(110.dp), figureWidth = 46.dp, labels = false)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Worked most", color = HealthColors.subtitleColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        top.forEach { (m, lv) ->
                            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(m, color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(5) { k -> Box(Modifier.size(width = 14.dp, height = 8.dp).clip(RoundedCornerShape(2.dp)).background(if (k < lv) HealthColors.teal else HealthColors.track)) } }
                            }
                        }
                    }
                }
            }
            if (!compact) Text("Open the workout report ›", color = HealthColors.teal, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp))
            else {
                if (more) TextButton(onClick = onOpen, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) { Text("Open the workout report ›", color = HealthColors.teal, fontSize = TypeScale.body) }
                Text(if (more) "Show less" else "Read more: muscles and report", color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp))
            }
        }
    }
}
