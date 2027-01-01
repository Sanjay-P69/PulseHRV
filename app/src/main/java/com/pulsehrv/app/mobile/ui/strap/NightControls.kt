package com.pulsehrv.app.mobile.ui.strap

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.strap.*

/** The night recording: by itself at 10 pm, or started and stopped by hand. */
@Composable
internal fun NightControls() {
    val context = LocalContext.current
    val running by StrapNightService.on.collectAsState()
    var auto by remember { mutableStateOf(NightAlarm.isOn(context)) }
    var start by remember { mutableStateOf(NightAlarm.state(context)) }
    val owner = LocalLifecycleOwner.current
    // Back from Android's permission page: look again.
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) start = NightAlarm.state(context) }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    val askPermission = { runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", context.packageName, null))) }; Unit }
    if (savedStrap(context) == null) return
    Surface(color = HealthColors.cardBackground, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.l)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(auto, role = Role.Switch) { auto = it; NightAlarm.set(context, it); start = NightAlarm.state(context); if (start == NightStart.NEEDS_PERMISSION) askPermission() }, verticalAlignment = Alignment.CenterVertically) {
                Text("Record my night at 10 pm", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
                Switch(auto, null)
            }
            val until = NightAlarm.until(context)
            if (NightAlarm.trialOver(context)) Text("The two-week trial is over. Switch it on to keep recording nights.", color = HealthColors.titleColor, fontSize = TypeScale.body)
            else if (auto && until != Long.MAX_VALUE) Text("Trial until ${java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(java.util.Date(until))}. Then you decide.", color = HealthColors.titleColor, fontSize = TypeScale.body)
            Text("Wear the strap, keep the phone on charge nearby with Bluetooth on.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            if (start == NightStart.NEEDS_PERMISSION) {
                Text("Android may not let the recording start by itself. Allow it to start on time.", color = HealthColors.titleColor, fontSize = TypeScale.body)
                TextButton(onClick = askPermission, modifier = Modifier.heightIn(min = 48.dp)) { Text("Allow it to start on time", color = HealthColors.teal, fontSize = TypeScale.body) }
            }
            OutlinedButton(onClick = { if (running) StrapNightService.stop(context) else StrapNightService.start(context) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(if (running) "Stop night recording" else "Start it now", color = HealthColors.teal, fontSize = TypeScale.body)
            }
        }
    }
}
