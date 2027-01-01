package com.pulsehrv.app.mobile.ui.strap

import com.pulsehrv.app.mobile.strap.StrapNightService
import com.pulsehrv.app.mobile.strap.NightLog
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.strap.StrapBeats
import com.pulsehrv.app.mobile.strap.StrapMemory
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.pulsehrv.app.mobile.strap.StrapSession
import com.pulsehrv.app.mobile.ui.common.BackBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun day(t: Long) = SimpleDateFormat("EEE d MMM, h:mm a", Locale.getDefault()).format(Date(t))

/** Temporary page (owner, 27 Dec 2026): everything the strap recorded, with PulseHRV's figures and the raw beats. */
@Composable
fun PolarDataScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val sessions by produceState<List<Pair<StrapSession, StrapSession.Figures?>>?>(null, StrapBeats.changes.collectAsState().value) { value = withContext(Dispatchers.IO) { StrapBeats.all(context).map { it to it.figures() } } }
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        BackBar("Polar data", onClose, strong = true)
        val list = sessions
        if (list != null && list.isEmpty()) Text("Nothing yet. Readings, breathing and exercise with the strap appear here.",
            color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(24.dp))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            item(key = "night") { NightControls() }
            item(key = "memory") { MemoryControls() }
            item(key = "extras") { StrapExtras() }
            items(list.orEmpty(), key = { it.first.start }) { (s, f) -> SessionCard(s, f) { share(context, s) } }
        }
    }
}

@Composable
internal fun SessionCard(s: StrapSession, f: StrapSession.Figures?, onShare: () -> Unit) {
    Surface(color = HealthColors.cardBackground, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.l)) {
            Text("${if (s.kind == "Memory") "From strap memory" else s.kind} · ${maxOf(1, (s.end - s.start) / 60_000)} min", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            Text(day(s.start), color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            if (f == null) Text("Too few clear beats to work out figures.", color = HealthColors.titleColor, fontSize = TypeScale.body)
            else {
                Text("Heart: average ${f.average}, lowest ${f.lowest}, highest ${f.highest} bpm", color = HealthColors.titleColor, fontSize = TypeScale.body)
                Text("HRV (RMSSD) ${f.rmssd ?: "–"} ms · SDNN ${f.sdnn ?: "–"} ms", color = HealthColors.titleColor, fontSize = TypeScale.body)
                Text("${f.beats} beats, ${f.unusablePct}% unusable", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
                if (s.kind == "Exercise") Text("HRV during hard effort does not say much.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            }
            if (s.kind == "Night") NightReport(s)
            TextButton(onShare, modifier = Modifier.heightIn(min = 48.dp)) { Text("Share beats as a file", color = HealthColors.teal, fontSize = TypeScale.body) }
        }
    }
}

/** Start and collect a recording kept inside the H10 itself. */
@Composable
private fun MemoryControls() {
    val context = LocalContext.current.applicationContext
    val state by StrapMemory.state.collectAsState()
    val since = remember(state) { StrapMemory.since(context) }
    Surface(color = HealthColors.cardBackground, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Text("Record in the strap", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            Text("The strap keeps every beat itself, so you can leave the phone behind. Wear the strap when you start and when you collect.", color = HealthColors.titleColor, fontSize = TypeScale.body)
            if (since > 0L) Text("Recording in the strap since ${day(since)}.", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
            Button({ StrapMemory.startRecording(context) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !state.busy,
                colors = ButtonDefaults.buttonColors(containerColor = HealthColors.teal, contentColor = HealthColors.onAccent)) { Text("Start recording in strap", fontSize = TypeScale.body) }
            OutlinedButton({ StrapMemory.collect(context) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !state.busy) { Text("Stop and collect", color = HealthColors.teal, fontSize = TypeScale.body) }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = HealthColors.teal)
            if (state.says.isNotEmpty()) Text(state.says, color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Text("Uses the Polar BLE SDK, © Polar Electro Oy.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
        }
    }
}

/** How much of the night was captured, and what the holes were. */
@Composable
private fun NightReport(s: StrapSession) {
    val running by StrapNightService.on.collectAsState()
    val (got, all) = remember(s) { s.captured() }
    Text("Captured $got of $all minutes", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
    val breaks = s.breaks ?: return
    val time = SimpleDateFormat("h:mm a", Locale.getDefault())
    breaks.groupBy { it.why }.forEach { (why, list) ->
        Text("${NightLog.words(why).replaceFirstChar { it.uppercase() }}: ${list.size} ${if (list.size == 1) "break" else "breaks"}, ${list.sumOf { it.to - it.from } / 60_000} min",
            color = HealthColors.titleColor, fontSize = TypeScale.body)
    }
    breaks.sortedByDescending { it.to - it.from }.take(3).sortedBy { it.from }.forEach {
        Text("${time.format(Date(it.from))} to ${time.format(Date(it.to))}, ${NightLog.words(it.why)}", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
    }
    // Saved every five minutes while running, so an old save with no ending means the app was closed on it.
    // The running one is the only recording saved in the last few minutes while the service is on.
    Text(s.ended ?: if (running && System.currentTimeMillis() - s.end < 6 * 60_000L) "Still recording." else "Cut off: the app was closed or stopped by itself.",
        color = HealthColors.titleColor, fontSize = TypeScale.body)
}

private fun share(context: android.content.Context, s: StrapSession) {
    val file = File(File(context.cacheDir, "reports").apply { mkdirs() }, "polar-${s.start}.csv").apply { writeText(s.csv()) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share beats"))
}
