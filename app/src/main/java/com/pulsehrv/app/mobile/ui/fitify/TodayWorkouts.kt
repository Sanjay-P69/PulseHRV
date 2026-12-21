package com.pulsehrv.app.mobile.ui.fitify

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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

/** End of Today: only today's workouts. Earlier ones are in History; importing is in Settings. Nothing when there are none. */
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
    if (today.isNotEmpty()) WorkoutsCard("Today's workouts", today) { report = true }
    if (others.isNotEmpty()) {
        if (today.isEmpty()) Text("Today's workouts", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 20.dp, top = Space.xl, bottom = Space.s))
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

/** A day's workouts: one line of totals, a row for each, the whole card opens the report. */
@Composable
fun WorkoutsCard(title: String, workouts: List<FitifyWorkout>, modifier: Modifier = Modifier.padding(start = Space.l, end = Space.l, top = Space.xl), onOpen: () -> Unit) {
    val time = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val sorted = workouts.sortedBy { it.start }
    Text(title, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = modifier.padding(start = Space.xs, bottom = Space.s).semantics { heading() })
    Surface(onClick = onOpen, modifier = Modifier.padding(horizontal = Space.l).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${time.format(Date(sorted.first().start))} to ${time.format(Date(sorted.last().start + sorted.last().minutes * 60_000L))} · ${workouts.sumOf { it.minutes }} min · ${workouts.sumOf { it.calories }} cal",
                    color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Open the workout report", tint = HealthColors.subtitleColor)
            }
            sorted.forEach { w ->
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.Bottom) {
                    Text(w.name, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text("${w.minutes} min, ${w.exercises.size} exercises", color = HealthColors.subtitleColor, fontSize = 14.sp)
                }
            }
            Text("Tap for exercises, muscles and heart rate", color = HealthColors.teal, fontSize = 14.sp, modifier = Modifier.padding(top = Space.m))
        }
    }
}
