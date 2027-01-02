package com.pulsehrv.app.mobile.ui.strap

import com.pulsehrv.app.mobile.strap.StrapNightService
import com.pulsehrv.app.mobile.strap.NightLog
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextAlign
import com.pulsehrv.app.mobile.ui.common.AppIcons
import com.pulsehrv.app.mobile.ui.common.FoldLine
import com.pulsehrv.app.mobile.ui.insight.TopChoice
import com.pulsehrv.app.mobile.ui.sleep.Tiles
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

/** One recording with what is worked out from it. [title] says what it was; [figures] are the ones shown first. */
internal class PolarItem(val s: StrapSession, val f: StrapSession.Figures?, val title: String, val kind: String, val figures: List<Pair<String, String>>)

private const val HOUR = 3_600_000L

/** A night belongs to the morning it ends on. */
private fun dayOf(s: StrapSession) = com.pulsehrv.app.mobile.ReadingTrends.dayStart(if (s.kind == "Night") s.start + 4 * HOUR else s.start)

private fun describe(context: android.content.Context, s: StrapSession, age: Int?): PolarItem {
    val f = s.figures()
    val workouts = com.pulsehrv.app.mobile.fitify.FitifyStore(context).data.value.workouts.filter { it.start < s.end && it.start + it.minutes * 60_000L > s.start }
    // A recording that covers a workout is shown as exercise, however it was started.
    if (s.kind != "Night" && workouts.isNotEmpty()) {
        val from = workouts.minOf { it.start }; val to = workouts.maxOf { it.start + it.minutes * 60_000L }
        val heart = com.pulsehrv.app.mobile.strap.StrapHeart.series(s, from, to)?.times.orEmpty()
        if (heart.isNotEmpty()) {
            val zones = com.pulsehrv.app.mobile.workout.WorkoutDay.of(workouts, emptyMap(), heart, age).heart?.zones
            val effort = zones?.let { z -> com.pulsehrv.app.mobile.workout.Effort.Result(com.pulsehrv.app.mobile.workout.Effort.zoneMinutes(heart,
                com.pulsehrv.app.mobile.workout.Effort.merge(workouts.map { it.start to it.start + it.minutes * 60_000L }), z.map { it.fromBpm })).points }
            return PolarItem(s, f, "Exercise", "Exercise", listOf("Average bpm" to "${heart.map { it.second }.average().toInt()}",
                "Highest bpm" to "${heart.maxOf { it.second }}", "Effort" to (effort?.toString() ?: "-")))
        }
    }
    val kind = if (s.kind == "Memory" || s.kind == "Imported") "Other" else s.kind
    val title = when { s.kind == "Night" -> if (s.memory) "Night, strap memory" else "Night"; s.kind == "Memory" -> "From strap memory"; else -> s.kind }
    val hrv = if (s.kind == "Night") s.nightHrv() else f?.rmssd
    return PolarItem(s, f, title, kind, if (f == null) emptyList() else listOf("HRV ms" to (hrv?.toString() ?: "-"), "Average bpm" to "${f.average}", "Lowest bpm" to "${f.lowest}"))
}

/** Everything the strap recorded, laid out as History is: one day at a time, what to show chosen at the top. */
@Composable
fun PolarDataScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val changed by StrapBeats.changes.collectAsState()
    val items by produceState<List<PolarItem>?>(null, changed) {
        value = withContext(Dispatchers.IO) {
            val age = com.pulsehrv.app.mobile.UserProfile.load(context, com.pulsehrv.app.mobile.HealthConnectRepository.profile.value).ageYears
            StrapBeats.all(context).map { describe(context, it, age) }
        }
    }
    BackHandler(onBack = onClose)
    PolarContent(items, onClose, onShare = { share(context, it) }, tools = { MemoryControls(); NightControls() })
}

@Composable
internal fun PolarContent(items: List<PolarItem>?, onClose: () -> Unit, onShare: (StrapSession) -> Unit, tools: @Composable () -> Unit = {}, extras: @Composable () -> Unit = { StrapExtras() }) {
    var kind by rememberSaveable { mutableStateOf("All") }
    var chosen by rememberSaveable { mutableStateOf(0L) }
    var fold by rememberSaveable { mutableStateOf("") }
    fun toggle(name: String) { fold = if (fold == name) "" else name }
    val shown = items.orEmpty().filter { kind == "All" || it.kind == kind }
    val days = shown.map { dayOf(it.s) }.distinct().sorted()
    val day = chosen.takeIf { it in days } ?: days.lastOrNull()
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        BackBar("Polar data", onClose, strong = true) {
            TopChoice(listOf("All", "Night", "Exercise", "Breathing", "Reading", "Other").map { it to it }, kind, { kind = it }, "Polar data shows", filled = true)
        }
        if (day != null) Row(Modifier.fillMaxWidth().padding(horizontal = Space.s), verticalAlignment = Alignment.CenterVertically) {
            val i = days.indexOf(day)
            IconButton(onClick = { chosen = days[i - 1] }, enabled = i > 0, modifier = Modifier.size(48.dp)) { Icon(AppIcons.next, "Earlier day", Modifier.scale(-1f, 1f)) }
            Text(if (day == com.pulsehrv.app.mobile.ReadingTrends.dayStart(System.currentTimeMillis())) "Today, ${stamp("d MMM", day)}" else stamp("EEEE, d MMM", day),
                color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            IconButton(onClick = { chosen = days[i + 1] }, enabled = i < days.lastIndex, modifier = Modifier.size(48.dp)) { Icon(AppIcons.next, "Later day") }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            if (items == null) item(key = "wait") { Text("Reading strap recordings…", color = HealthColors.subtitleColor, fontSize = TypeScale.body) }
            if (items != null && day == null) item(key = "none") {
                Text(if (items.isEmpty()) "Nothing yet. Readings, breathing and exercise with the strap appear here." else "No recordings of this kind.", color = HealthColors.titleColor, fontSize = TypeScale.body)
            }
            items(shown.filter { dayOf(it.s) == day }.sortedBy { it.s.start }, key = { it.s.start }) { item -> PolarCard(item) { onShare(item.s) } }
            item(key = "record") { FoldLine("Record and collect", "", fold == "record", { toggle("record") }) { Column(verticalArrangement = Arrangement.spacedBy(Space.m)) { tools() } } }
            item(key = "tools") { FoldLine("Other strap tools", "", fold == "tools", { toggle("tools") }) { extras() } }
        }
    }
}

private fun stamp(pattern: String, t: Long) = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(t))

@Composable
private fun PolarCard(item: PolarItem, onShare: () -> Unit) {
    val s = item.s
    var open by rememberSaveable(s.start) { mutableStateOf(false) }
    Surface(color = HealthColors.cardBackground, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.l)) {
            Text(item.title, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium)
            Text("${stamp("h:mm a", s.start)} to ${stamp("h:mm a", s.end)}, ${maxOf(1, (s.end - s.start) / 60_000)} min", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            if (item.figures.isEmpty()) Text("Too few clear beats to work out figures.", color = HealthColors.titleColor, fontSize = TypeScale.body)
            else Tiles(item.figures)
            if (open) {
                item.f?.let { f ->
                    Text("Highest ${f.highest} bpm, HRV (RMSSD) ${f.rmssd ?: "-"} ms, SDNN ${f.sdnn ?: "-"} ms", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(top = Space.s))
                    Text("${f.beats} beats, ${f.unusablePct}% unusable", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
                }
                if (item.kind == "Exercise") Text("HRV during hard effort does not say much.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
                if (s.kind == "Night") NightReport(s)
                TextButton(onShare, modifier = Modifier.heightIn(min = 48.dp)) { Text("Share beats as a file", color = HealthColors.teal, fontSize = TypeScale.body) }
            }
            TextButton({ open = !open }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(if (open) "Show less" else "Details", color = HealthColors.teal, fontSize = TypeScale.body) }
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
