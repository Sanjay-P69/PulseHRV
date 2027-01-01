package com.pulsehrv.app.mobile.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.data.AppSetup
import com.pulsehrv.app.mobile.data.Setup
import com.pulsehrv.app.mobile.data.WatchModel
import com.pulsehrv.app.mobile.data.WorkoutApp
import com.pulsehrv.app.mobile.fitify.FitifyImportService
import com.pulsehrv.app.mobile.ui.common.*
import kotlinx.coroutines.launch

/** Which watch: only one with a sensor PulseHRV can read gets the watch features; the others use the phone camera. */
@Composable
internal fun MyWatchPage(s: Setup, connected: Boolean) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val context = LocalContext.current
    if (s.hasWatch) ListRow("Galaxy Watch", if (connected) "Connected" else "Not connected", 0, 1, icon = AppIcons.watch, color = HealthColors.cardBackground)
    Text("Which watch do you wear?", color = HealthColors.teal, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
    Column(Modifier.selectableGroup().clip(RoundedCornerShape(24.dp)).background(HealthColors.cardBackground)) {
        WatchModel.entries.forEach { m ->
            Row(Modifier.fillMaxWidth().selectable(m == s.watch, role = Role.RadioButton) { AppSetup.update(context) { it.copy(watch = m) } }.padding(16.dp), verticalAlignment = Alignment.Top) {
                RadioButton(selected = m == s.watch, onClick = null)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(m.label, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = if (m == s.watch) FontWeight.SemiBold else FontWeight.Normal)
                    Text(m.detail, color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp)
                }
                Text(if (m.supported) "Full" else "Camera", color = if (m.supported) HealthColors.teal else HealthColors.moderate, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
    Surface(shape = RoundedCornerShape(20.dp), color = HealthColors.innerSurface) {
        Text("HRV needs the exact time between heartbeats. Only some watches let an app read that. Camera readings are good for a still, one-minute check; use them for your trend, not as a medical value.",
            color = HealthColors.bodyColor, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(16.dp))
    }
}

/** The evening check: at this time, if the watch is below this level and not charging, a message on phone and watch. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BatteryPage(s: Setup) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    val context = LocalContext.current
    var pickTime by remember { mutableStateOf(false) }
    SwitchRow("Remind me to charge the watch", "Every evening", s.batteryOn, 0, 3, icon = AppIcons.bell) { on -> AppSetup.update(context) { it.copy(batteryOn = on) } }
    ListRow("Time to check", "%d:%02d %s".format((s.batteryMinute / 60 + 11) % 12 + 1, s.batteryMinute % 60, if (s.batteryMinute >= 12 * 60) "pm" else "am"), 1, 3, icon = AppIcons.clock, onClick = { pickTime = true })
    ListRow("Remind when the battery is below", "${s.batteryPercent}%", 2, 3, icon = AppIcons.battery, below = {
        SlimSlider(s.batteryPercent.toFloat(), 20f..60f, steps = 7, onChange = { v -> AppSetup.update(context) { it.copy(batteryPercent = (v / 5).toInt() * 5) } }, modifier = Modifier.padding(horizontal = 16.dp))
        Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) { Text("20%", color = HealthColors.subtitleColor, fontSize = 14.sp, modifier = Modifier.weight(1f)); Text("60%", color = HealthColors.subtitleColor, fontSize = 14.sp) }
    })
    Text("Below this the watch may not last the night, and the night and 7 am readings can be lost.", color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(start = 4.dp, top = 10.dp))
    if (pickTime) {
        val t = rememberTimePickerState(s.batteryMinute / 60, s.batteryMinute % 60, false)
        AlertDialog(onDismissRequest = { pickTime = false }, title = { Text("Time to check") }, text = { TimePicker(t) },
            confirmButton = { TextButton(onClick = { AppSetup.update(context) { it.copy(batteryMinute = t.hour * 60 + t.minute) }; pickTime = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Cancel") } })
    }
}

/** The workout apps: Fitify reads every exercise; apps that share with Health Connect bring their workouts; any other is said plainly. */
@Composable
internal fun WorkoutAppsPage(s: Setup, onAllowHealth: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val context = LocalContext.current
    val canImport = remember { com.pulsehrv.app.mobile.fitify.fitifyImportAvailable(context) }
    var adding by remember { mutableStateOf(false) }
    SwitchRow("Show my workouts", "Today's on Today, earlier ones in History", s.workouts, 0, 1, icon = AppIcons.run) { on -> AppSetup.update(context) { it.copy(workouts = on) } }
    if (s.workouts) {
        val stored = remember { com.pulsehrv.app.mobile.fitify.FitifyStore(context).data.value.workouts.isNotEmpty() }
        if (canImport || stored || s.apps.isNotEmpty()) Text("Connected", color = HealthColors.teal, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        com.pulsehrv.app.mobile.ui.fitify.FitifyCard()
        val rows = s.apps
        rows.forEachIndexed { i, a ->
            ListRow("Fetch from ${a.name}", if (a.shares) "Name, time, calories and heart rate, through Health Connect" else "Not shared yet; open it and turn on Health Connect", i, rows.size, icon = AppIcons.run,
                color = HealthColors.cardBackground, trailing = { TextButton(onClick = { AppSetup.update(context) { st -> st.copy(apps = st.apps - a) } }) { Text("Remove") } })
        }
        ListRow("Heart rate during workouts", "From Health Connect, for the workout report", 0, 1, icon = AppIcons.heart, color = HealthColors.cardBackground,
            trailing = { TextButton(onClick = onAllowHealth) { Text("Allow") } })
        ListRow("Add a workout app", "Paste its Play Store link", 0, 1, icon = AppIcons.plus, color = HealthColors.cardBackground, onClick = { adding = true })
        Surface(shape = RoundedCornerShape(20.dp), color = HealthColors.innerSurface) {
            Text((if (canImport) "Fitify: every exercise, its sets and time. " else "") + "Apps that share with Health Connect (most big fitness apps): each workout's name, time, calories and heart rate, not the single exercises. Other apps: not yet; PulseHRV says so when you add them.",
                color = HealthColors.bodyColor, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(16.dp))
        }
    }
    if (adding) AddAppDialog(onClose = { adding = false })
}

/** "com.sixpack.absworkout" from a Play Store link; null when it is not one. */
internal fun packageFromLink(link: String): String? = Regex("""[?&]id=([A-Za-z0-9_.]+)""").find(link.trim())?.groupValues?.get(1)
    ?: link.trim().takeIf { Regex("""[a-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+""").matches(it) }

/** A readable first guess of the name: "com.sixpack.absworkout" → "Absworkout". The user can change it. */
internal fun nameGuess(pkg: String) = pkg.substringAfterLast('.').replace('_', ' ').replaceFirstChar { it.uppercase() }

@Composable
private fun AddAppDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }
    var shares by remember { mutableStateOf<Boolean?>(null) }
    val pkg = packageFromLink(link)
    AlertDialog(onDismissRequest = onClose, title = { Text("Add a workout app") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("In the Play Store open the app, tap Share, Copy, and paste the link here.", fontSize = TypeScale.body)
                OutlinedTextField(link, { link = it; result = null; shares = null; packageFromLink(it)?.let { p -> if (name.isBlank()) name = nameGuess(p) } }, label = { Text("Play Store link") }, singleLine = true)
                if (pkg != null) OutlinedTextField(name, { name = it }, label = { Text("Its name") }, singleLine = true)
                result?.let { Text(it, color = if (shares == true) HealthColors.teal else HealthColors.moderate, fontSize = TypeScale.body) }
            }
        },
        confirmButton = {
            when {
                pkg == null -> TextButton(onClick = {}, enabled = false) { Text("Check") }
                shares == true -> TextButton(onClick = {
                    AppSetup.update(context) { s -> s.copy(apps = s.apps.filter { it.pkg != pkg } + WorkoutApp(pkg, name.ifBlank { nameGuess(pkg) }, true)) }; onClose()
                }) { Text("Add") }
                else -> TextButton(onClick = {
                    if (pkg == FitifyImportService.FITIFY_PACKAGE && com.pulsehrv.app.mobile.fitify.fitifyImportAvailable(context)) { result = "Fitify is already in, with every exercise."; return@TextButton }
                    scope.launch {
                        val r = HealthConnectRepository.sharesWorkouts(context, pkg)
                        shares = r
                        val n = name.ifBlank { nameGuess(pkg) }
                        result = when (r) {
                            true -> "$n can be added. It shares its workouts with Health Connect: name, time, calories and heart rate. Single exercises and sets: not available from this app."
                            false -> "$n doesn't share its workouts yet. In that app look for Settings, Health Connect, turn it on, then tap Check again. Some apps never share; then PulseHRV can't read them."
                            null -> "Connect Health Connect first (Settings, Health and profile, Sleep and workouts), then tap Check again."
                        }
                    }
                }) { Text(if (shares == false) "Check again" else "Check") }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Close") } })
}
