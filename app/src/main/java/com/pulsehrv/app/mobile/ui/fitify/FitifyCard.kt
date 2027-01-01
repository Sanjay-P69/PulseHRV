package com.pulsehrv.app.mobile.ui.fitify

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.fitify.FitifyImportState
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.fitify.fitifyImportAvailable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Card at the end of Today: imported Fitify workouts with every exercise, and the Import button. */
@Composable
fun FitifyCard(viewModel: FitifyViewModel = viewModel()) {
    val data by viewModel.data.collectAsState()
    val importState by viewModel.importState.collectAsState()
    val context = LocalContext.current
    val canImport = remember { fitifyImportAvailable(context) }
    if (!canImport && data.workouts.isEmpty()) return
    var askPermission by remember { mutableStateOf(false) }

    var askAll by remember { mutableStateOf(false) }
    val record by viewModel.record.collectAsState()
    FitifyCardContent(data.workouts, importState, record = record, canImport = canImport, onImport = { if (!viewModel.startImport()) askPermission = true }, onImportAll = { askAll = true })
    fun all(minutes: Int?) { askAll = false; if (!viewModel.startFullImport(minutes)) askPermission = true }
    if (askAll) AlertDialog(
        onDismissRequest = { askAll = false },
        title = { Text("All workouts since 2023") },
        text = { Text("Keep the phone charging and unlocked, and don't touch it. Start with the 5-minute test. You can stop at any time; what has been read stays, and the next start goes on from there.") },
        confirmButton = { TextButton(onClick = { all(5) }) { Text("5-minute test") } },
        dismissButton = { TextButton(onClick = { all(null) }) { Text("Read everything") } }
    )

    if (askPermission) AlertDialog(
        onDismissRequest = { askPermission = false },
        title = { Text("Allow reading from Fitify") },
        text = {
            Text(
                "Fitify doesn't share its exercises, so PulseHRV opens Fitify and reads them from its screens. " +
                    "It reads only Fitify, and only after you tap Import.\n\n" +
                    "On the next screen, tap \"PulseHRV: import from Fitify\" and turn it on. You only do this once."
            )
        },
        confirmButton = {
            TextButton(onClick = { askPermission = false; context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("Open settings") }
        },
        dismissButton = { TextButton(onClick = { askPermission = false }) { Text("Not now") } }
    )
}

@Composable
internal fun FitifyCardContent(workouts: List<FitifyWorkout>, state: FitifyImportState, onImportAll: () -> Unit = {}, record: FitifyRecord = FitifyRecord(), showRuns: Boolean = false, canImport: Boolean = true, onImport: () -> Unit) {
    val dayFormat = remember { SimpleDateFormat("EEE d MMM", Locale.getDefault()) }
    val days = remember(workouts) { workouts.groupBy { dayFormat.format(Date(it.start)) }.toList() }
    var showEarlier by rememberSaveable { mutableStateOf(false) }

    Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Text("Fitify workouts", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium)
            if (days.isEmpty()) {
                Text("Bring in your latest Fitify workouts with every exercise, its sets and its time.", color = HealthColors.bodyColor, fontSize = TypeScale.body)
            } else {
                DayWorkouts(days.first(), canImport)
                if (days.size > 1) {
                    if (showEarlier) days.drop(1).take(MAX_EARLIER_DAYS).forEach { DayWorkouts(it, canImport) }
                    TextButton(onClick = { showEarlier = !showEarlier }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(if (showEarlier) "Hide earlier workouts" else "Show earlier workouts", color = HealthColors.teal, fontSize = TypeScale.body)
                    }
                }
            }
            if (!canImport) return@Column // the Play version only shows what a backup brought
            importMessage(state)?.let { (text, isProblem) ->
                Text(text, color = if (isProblem) HealthColors.strained else HealthColors.bodyColor, fontSize = TypeScale.body)
            }
            Button(
                onClick = onImport, enabled = state !is FitifyImportState.Running,
                colors = ButtonDefaults.buttonColors(containerColor = HealthColors.teal, contentColor = HealthColors.onAccent),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) { Text("Import from Fitify", fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold) }
            OutlinedButton(onClick = onImportAll, enabled = state !is FitifyImportState.Running, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("All workouts since 2023", color = HealthColors.teal, fontSize = TypeScale.body)
            }
            record.progress?.let { Text(it, color = HealthColors.bodyColor, fontSize = TypeScale.body) }
            if (record.runs.isNotEmpty()) PastImports(record.runs, showRuns)
        }
    }
}

private const val MAX_EARLIER_DAYS = 14

/** The line above the button, and whether it reports a problem. */
internal fun importMessage(state: FitifyImportState): Pair<String, Boolean>? = when (state) {
    FitifyImportState.Idle -> null
    is FitifyImportState.Running -> "Reading Fitify now. Leave the phone alone until it returns here." to false
    is FitifyImportState.Finished -> {
        val saved = when (state.saved) { 0 -> null; 1 -> "1 new workout imported."; else -> "${state.saved} new workouts imported." }
        if (state.note != null) state.note to false
        else if (state.problem != null) listOfNotNull(state.problem, saved).joinToString(" ") to true
        else (saved ?: "No new workouts in Fitify.") to false
    }
}

@Composable
private fun PastImports(runs: List<Pair<String, String>>, openAtFirst: Boolean) {
    var open by rememberSaveable { mutableStateOf(openAtFirst) }
    TextButton(onClick = { open = !open }, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(if (open) "Hide past imports" else "Show past imports", color = HealthColors.teal, fontSize = TypeScale.body)
    }
    if (open) runs.forEach { (title, detail) ->
        Column {
            Text(title, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
            Text(detail, color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
        }
    }
}

@Composable
private fun DayWorkouts(day: Pair<String, List<FitifyWorkout>>, canImport: Boolean) {
    val (label, workouts) = day
    Text("$label · ${workouts.sumOf { it.minutes }} min · ${workouts.sumOf { it.calories }} calories", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
    workouts.sortedBy { it.start }.forEach { w -> key(w.key) { WorkoutRow(w, canImport) } }
}

@Composable
private fun WorkoutRow(w: FitifyWorkout, canImport: Boolean) {
    var open by rememberSaveable(w.key) { mutableStateOf(false) }
    val time = remember(w.start) { SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(w.start)) }
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(w.name, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                Text("$time · ${w.minutes} min · ${w.exercises.size} exercises", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            }
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, if (open) "Hide exercises" else "Show exercises", tint = HealthColors.subtitleColor)
        }
        if (open) Column(Modifier.padding(bottom = Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            if (w.exercises.size < w.expectedExercises) {
                Text("Fitify counts ${w.expectedExercises} exercises; ${w.exercises.size} could be read." + if (canImport && w.readAgain) " Tap Import to read it again." else "", color = HealthColors.strained, fontSize = TypeScale.caption)
            }
            w.exercises.forEach { e ->
                Column {
                    Text(e.name, color = HealthColors.bodyColor, fontSize = TypeScale.body)
                    Text(e.summary, color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                }
            }
        }
    }
}
