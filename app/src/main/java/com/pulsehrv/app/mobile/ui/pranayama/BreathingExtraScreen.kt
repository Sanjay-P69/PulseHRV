package com.pulsehrv.app.mobile.ui.pranayama

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.ActivePlan
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import kotlinx.coroutines.delay

/** One plan day: which practice to do. Plans repeat a simple calm-to-balance progression. */
private data class Plan(val id: String, val title: String, val days: List<String>)

private val PLANS = listOf(
    Plan("calm7", "7 days: calmer evenings", listOf("calm_six", "long_out", "calm_six", "bhramari", "four_seven_eight", "long_out", "before_sleep")),
    Plan("balance14", "14 days: steady and balanced",
        List(14) { listOf("calm_six", "anulom_vilom", "box", "long_out", "nadi_shodhana", "bhramari", "ujjayi")[it % 7] })
)

@Composable
fun BreathingExtraScreen(kind: BreathingExtra, onBack: () -> Unit, onStartPractice: (String) -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val store = remember { PracticeStore(context.applicationContext) }
    val data by store.data.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.m)) {
        Row {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = HealthColors.titleColor) }
            Text(when (kind) { BreathingExtra.BEST_PACE -> "Find my best pace"; BreathingExtra.PLANS -> "Plans"; BreathingExtra.HOLD_CHECK -> "Breath-hold check"; BreathingExtra.REMINDERS -> "Reminders" },
                color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
        }
        when (kind) {
            BreathingExtra.REMINDERS -> RemindersPanel(store, data.reminderMinuteOfDay, data.lowReadingPrompts)
            BreathingExtra.BEST_PACE -> {
                Body("Breathe at each pace for 2 minutes while taking a reading. The pace with the highest RMSSD is your best pace. " +
                    "Most people land between 5 and 6.5 breaths a minute.")
                listOf(6.5, 6.0, 5.5, 5.0).forEach { bpm ->
                    OutlinedButton(onClick = { store.update { it.copy(bestPaceBpm = bpm) } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(if (data.bestPaceBpm == bpm) "$bpm a minute (your best pace)" else "Mark $bpm a minute as my best pace")
                    }
                }
                Button(onClick = { onStartPractice("calm_six") }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Start paced breathing") }
            }
            BreathingExtra.PLANS -> PLANS.forEach { plan ->
                val active = data.activePlan?.planId == plan.id
                val day = data.activePlan?.let { ((System.currentTimeMillis() - it.startedAt) / 86_400_000L).toInt() }
                Surface(shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                        Text(plan.title, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                        if (active && day != null && day < plan.days.size) {
                            Body("Day ${day + 1} of ${plan.days.size}")
                            Button(onClick = { onStartPractice(plan.days[day]) }) { Text("Do today's practice") }
                            TextButton(onClick = { store.update { it.copy(activePlan = null) } }) { Text("Stop plan") }
                        } else {
                            Button(onClick = { store.update { it.copy(activePlan = ActivePlan(plan.id, System.currentTimeMillis())) } }) { Text("Start plan") }
                        }
                    }
                }
            }
            BreathingExtra.HOLD_CHECK -> {
                Body("Breathe normally, breathe out gently, then hold with empty lungs. Tap Stop at the first clear urge to breathe. Do not push past it. " +
                    "Skip this check if you are pregnant or have heart or blood-pressure problems.")
                var running by remember { mutableStateOf(false) }
                var seconds by remember { mutableIntStateOf(0) }
                LaunchedEffect(running) { while (running) { delay(1000); seconds++ } }
                Text("$seconds s", color = HealthColors.titleColor, fontSize = TypeScale.display, fontWeight = FontWeight.Bold)
                Button(onClick = {
                    if (running) store.update { it.copy(holdChecks = it.holdChecks + (System.currentTimeMillis() to seconds)) } else seconds = 0
                    running = !running
                }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(if (running) "Stop" else "Start hold") }
                data.holdChecks.takeLast(5).reversed().forEach { (ts, s) ->
                    Body("${java.text.DateFormat.getDateInstance().format(java.util.Date(ts))}: $s s")
                }
            }
        }
    }
}

@Composable
private fun Body(text: String) = Text(text, color = HealthColors.subtitleColor, fontSize = TypeScale.body)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RemindersPanel(store: PracticeStore, minuteOfDay: Int?, prompts: Boolean) {
    val context = LocalContext.current
    var picking by remember { mutableStateOf(false) }
    fun setReminder(m: Int?) {
        store.update { it.copy(reminderMinuteOfDay = m) }
        com.pulsehrv.app.mobile.BreathingNotices.scheduleReminder(context, m)
    }
    SettingRow("Daily reminder", minuteOfDay?.let { "Every day at %02d:%02d".format(it / 60, it % 60) } ?: "Off", minuteOfDay != null) { on ->
        if (on) picking = true else setReminder(null)
    }
    if (minuteOfDay != null) TextButton(onClick = { picking = true }) { Text("Change time") }
    SettingRow("Suggest a practice after a low reading",
        "When HRV is below your normal or stress is high. At most once every 3 hours.", prompts) { on ->
        store.update { it.copy(lowReadingPrompts = on) }
    }
    if (picking) {
        val tp = rememberTimePickerState(initialHour = (minuteOfDay ?: 420) / 60, initialMinute = (minuteOfDay ?: 420) % 60)
        AlertDialog(onDismissRequest = { picking = false },
            confirmButton = { TextButton(onClick = { setReminder(tp.hour * 60 + tp.minute); picking = false }) { Text("Set") } },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
            text = { TimePicker(tp) })
    }
}

@Composable
private fun SettingRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(Space.m), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                Body(sub)
            }
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}
