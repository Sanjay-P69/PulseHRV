package com.pulsehrv.app.mobile.ui.settings

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.BreathingMusic
import com.pulsehrv.app.mobile.BreathingTune
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.data.WatchSettings
import com.pulsehrv.app.mobile.ui.common.*

/**
 * Settings: seven rows with no headings. [group] null shows them; a number shows that row's own page. [onOpen] gets the number of the page in [Page] order: morning, watch, health, Drive, copy, profile, numbers, about. */
@Composable
internal fun SettingsList(
    setup: com.pulsehrv.app.mobile.data.Setup,
    s: WatchSettings, watchConnected: Boolean, healthConnected: Boolean, driveText: String, modifier: Modifier = Modifier,
    onInterval: (String) -> Unit = {}, onSilentNight: (Boolean) -> Unit = {}, onMorningCharts: (Boolean) -> Unit = {}, onOpen: (Int) -> Unit = {}, place: LazyListState = rememberLazyListState(),
    group: Int? = null, onGroup: (Int) -> Unit = {}
) = LazyColumn(modifier.fillMaxSize(), state = place, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 112.dp)) {
    item { BigTitle(if (group == null) "Settings" else GROUPS[group], Modifier.padding(start = 4.dp, bottom = 12.dp)) }
    if (group == null) item {
        val ctx = LocalContext.current
        val strap = com.pulsehrv.app.mobile.strap.savedStrap(ctx) != null
        val canImport = com.pulsehrv.app.mobile.fitify.fitifyImportAvailable(ctx)
        val every = when (s.intervalMode) { "30M" -> "Every 30 minutes"; "2H" -> "Every 2 hours"; "NIGHT" -> "At night only"; "OFF" -> "Automatic readings off"; else -> "Every hour" }
        val lines = listOf(
            if (setup.hasWatch) every + (if (s.silentNight && s.intervalMode != "OFF") " · silent night" else "") else "Beat settings",
            listOfNotNull(if (!setup.hasWatch) setup.watch.label else if (watchConnected) "Watch connected" else "Watch not connected", "strap paired".takeIf { strap }).joinToString(" · "),
            listOfNotNull(if (healthConnected) "Health Connect" else "Health Connect not connected", "Fitify".takeIf { setup.workouts && canImport }, "age and sex").joinToString(" · "),
            "Light or dark · Today · graphs · bottom bar",
            BreathingTune.chosen(ctx).label + " · bell and taps",
            driveText,
            "How it works · feedback · version"
        )
        val icons = listOf(AppIcons.clock, AppIcons.watch, AppIcons.heart, AppIcons.sliders, AppIcons.note, AppIcons.cloud, AppIcons.info)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            GROUPS.forEachIndexed { i, name -> ListRow(name, lines[i], i, GROUPS.size, icon = icons[i], onClick = { onGroup(i) }) }
        }
    }
    if (group == 0 && setup.hasWatch) item {
        val every = when (s.intervalMode) { "30M" -> "Every 30 minutes, day and night"; "2H" -> "Every 2 hours, day and night"; "NIGHT" -> "11 PM to 6 AM only"; "OFF" -> "Off. The morning reading has its own switch"; else -> "Every hour, day and night" }
        ListRow("Automatic readings", every, 0, 4, icon = AppIcons.clock, below = {
            Segments(listOf("30M" to "30 min", "1H" to "1 h", "2H" to "2 h", "NIGHT" to "Night", "OFF" to "Off"), s.intervalMode, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), onInterval)
        })
        SwitchRow("Silent night", if (s.intervalMode == "OFF") "Applies when automatic readings are on" else "Readings continue with no sound, vibration or light", s.silentNight, 1, 4, icon = AppIcons.moon, onChange = onSilentNight)
        ListRow("Morning reading", if (s.morningEnabled) "A 3-minute reading when you first put the watch on" else "Off", 2, 4, icon = AppIcons.sun, onClick = { onOpen(0) })
        SwitchRow("Charts use morning readings only", "For Week and Month. Day shows every reading", s.chartsMorningOnly, 3, 4, icon = AppIcons.chart, onChange = onMorningCharts)
    }
    if (group == 3) item {
        val look = LocalContext.current
        val theme = com.pulsehrv.app.mobile.ThemeChoice.read(look)
        ListRow("Light or dark", when (theme) { "LIGHT" -> "Always light"; "DARK" -> "Always dark"; else -> "The same as your phone" }, 0, 4, icon = AppIcons.sun, below = {
            Segments(listOf("PHONE" to "As phone", "LIGHT" to "Light", "DARK" to "Dark"), theme, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) { com.pulsehrv.app.mobile.ThemeChoice.save(look, it) }
        })
        ListRow("Customise Today", "Which cards show at each time, and their order", 1, 4, icon = AppIcons.sliders, onClick = { onOpen(11) })
        ListRow("Average lines", "3, 7 and 30-day figures and lines on Today and History", 2, 4, icon = AppIcons.chart, onClick = { onOpen(12) })
        val ctx = LocalContext.current
        val bar = BarChoice.read(ctx)
        val does = when (bar) { BarChoice.HIDE -> "Hides while you scroll down"; BarChoice.STAY -> "Always stays as it is"; else -> "Shrinks while you scroll down" }
        ListRow("Bottom bar", does, 3, 4, icon = AppIcons.home, below = {
            Segments(listOf(BarChoice.SHRINK to "Shrink", BarChoice.HIDE to "Hide", BarChoice.STAY to "Stay"), bar, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) { BarChoice.save(ctx, it) }
        })
    }
    if (group == 4) item {
        MusicChoice()
        val ctx = LocalContext.current
        var bell by remember { mutableStateOf(com.pulsehrv.app.mobile.PracticeEndFeedback.bellOn(ctx)) }
        var taps by remember { mutableStateOf(com.pulsehrv.app.mobile.PracticeEndFeedback.tapsOn(ctx)) }
        Spacer(Modifier.height(2.dp))
        SwitchRow("Bell when a practice ends", "Soft bell, about 2 seconds", bell, 0, 2, icon = AppIcons.note) { bell = it; com.pulsehrv.app.mobile.PracticeEndFeedback.set(ctx, com.pulsehrv.app.mobile.PracticeEndFeedback.KEY_BELL, it) }
        SwitchRow("Taps when a practice ends", "Two light taps on phone and watch", taps, 1, 2, icon = AppIcons.vibrate) { taps = it; com.pulsehrv.app.mobile.PracticeEndFeedback.set(ctx, com.pulsehrv.app.mobile.PracticeEndFeedback.KEY_TAPS, it) }
    }
    if (group == 1) item {
        val n = if (setup.hasWatch) 3 else 1
        ListRow("My watch", setup.watch.label, 0, n, icon = AppIcons.watch, onClick = { onOpen(8) })
        if (setup.hasWatch) {
            ListRow("Galaxy Watch", if (watchConnected) "Connected, with watch face and tile" else "Not connected", 1, n, icon = AppIcons.watch, onClick = { onOpen(1) })
            ListRow("Watch battery", if (setup.batteryOn) "Reminder at %d:%02d %s below ${setup.batteryPercent}%%".format((setup.batteryMinute / 60 + 11) % 12 + 1, setup.batteryMinute % 60, if (setup.batteryMinute >= 720) "pm" else "am") else "Off", 2, n, icon = AppIcons.battery, onClick = { onOpen(9) })
        }
    }
    if (group == 1) item {
        Spacer(Modifier.height(12.dp))
        var polar by rememberSaveable { mutableStateOf(false) }
        ListRow("Polar data", "Recordings and figures from the strap", 0, 1, icon = AppIcons.pulse, onClick = { polar = true })
        if (polar) androidx.compose.ui.window.Dialog(onDismissRequest = { polar = false }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        com.pulsehrv.app.mobile.MatchBars()
            androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = HealthColors.background) { com.pulsehrv.app.mobile.ui.strap.PolarDataScreen { polar = false } }
        }
    }
    if (group == 2) item {
        val canImport = com.pulsehrv.app.mobile.fitify.fitifyImportAvailable(LocalContext.current)
        ListRow("Workout apps", if (!setup.workouts) "Off" else (listOfNotNull("Fitify".takeIf { canImport }) + setup.apps.map { it.name }).joinToString().ifEmpty { "On" }, 0, 2, icon = AppIcons.run, onClick = { onOpen(10) })
        ListRow("Sleep and workouts", if (healthConnected) "Connected to Health Connect" else "Not connected", 1, 2, icon = AppIcons.heart, onClick = { onOpen(2) })
    }
    if (group == 5) item {
        ListRow("Google Drive", driveText, 0, 2, icon = AppIcons.cloud, onClick = { onOpen(3) })
        ListRow("A copy on this phone", "Save or restore a backup file", 1, 2, icon = AppIcons.phone, onClick = { onOpen(4) })
    }
    if (group == 2) item { Spacer(Modifier.height(12.dp)); ListRow("Age and sex", "Used for exercise calories", 0, 1, icon = AppIcons.person, onClick = { onOpen(5) }) }
    if (group == 0) item { GroupHead("Advanced"); ListRow("Beat settings", "Beat finder, beat filter. Changes your numbers", 0, 1, icon = AppIcons.sliders, onClick = { onOpen(6) }) }
    if (group == 6) item {
        var intro by rememberSaveable { mutableStateOf(false) }
        var works by rememberSaveable { mutableStateOf(false) }
        ListRow("How PulseHRV works", "Every rule behind the advice, with its source", 0, 5, icon = AppIcons.note, onClick = { works = true })
        if (works) com.pulsehrv.app.mobile.ui.guide.HowItWorksDialog(null) { works = false }
        ListRow("How to use PulseHRV", "Five short cards", 1, 5, icon = AppIcons.info, onClick = { intro = true })
        if (intro) androidx.compose.ui.window.Dialog(onDismissRequest = { intro = false }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        com.pulsehrv.app.mobile.MatchBars()
            com.pulsehrv.app.mobile.ui.main.HowToUse { intro = false }
        }
        ListRow("PulseHRV", "Wellness guidance, not a medical device", 2, 5, icon = AppIcons.info, onClick = { onOpen(7) })
        val ctx = LocalContext.current
        ListRow("Send feedback", "A short message to the people who make PulseHRV", 3, 5, icon = AppIcons.feedback, onClick = { sendFeedback(ctx) })
        ListRow("Privacy policy", "What the app reads and where it stays", 4, 5, icon = AppIcons.note, onClick = { ctx.startActivity(android.content.Intent(ctx, com.pulsehrv.app.mobile.PrivacyPolicyActivity::class.java)) })
    }
}

internal val GROUPS = listOf("Readings", "Watch and strap", "Health and profile", "Screens and graphs", "Breathing sounds", "Backup", "Help and about")

/** Four pieces of music; a tap chooses, the round button lets you listen first. */
@Composable
private fun MusicChoice() {
    val context = LocalContext.current
    var chosen by remember { mutableStateOf(BreathingTune.chosen(context)) }
    var playing by remember { mutableStateOf<BreathingTune?>(null) }
    val music = remember { BreathingMusic(context) }
    DisposableEffect(Unit) { onDispose { music.stop() } }
    var open by rememberSaveable { mutableStateOf(false) }
    ListRow("Background sound", chosen.label, 0, 1, icon = AppIcons.note, onClick = { open = !open; if (!open) { music.stop(); playing = null } }, arrow = if (open) AppIcons.down else AppIcons.next, below = if (!open) null else { {
        Column(Modifier.selectableGroup().padding(bottom = 8.dp)) {
            BreathingTune.entries.forEach { t ->
                if (t.ordinal == 0 || t.ordinal == 6) Text(if (t.ordinal == 0) "Water sounds" else "Music", color = HealthColors.teal, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp))
                HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = HealthColors.divider.copy(alpha = 0.6f))
                Row(Modifier.fillMaxWidth().selectable(t == chosen, role = Role.RadioButton) { chosen = t; BreathingTune.choose(context, t); if (playing != null && playing != t) { playing = t; music.start(t) } }
                    .heightIn(min = 68.dp).padding(start = 20.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = t == chosen, onClick = null)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(t.label + if (t == BreathingTune.OCEAN) " (default)" else "", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = if (t == chosen) FontWeight.SemiBold else FontWeight.Normal)
                        Text(t.about, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, lineHeight = 18.sp)
                    }
                    val on = playing == t
                    FilledIconButton(onClick = { if (on) { music.stop(); playing = null } else { music.start(t); playing = t } }, modifier = Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = if (on) HealthColors.teal else HealthColors.tile, contentColor = if (on) HealthColors.onAccent else HealthColors.onTile)) {
                        Icon(if (on) AppIcons.pause else AppIcons.play, if (on) "Stop ${t.label}" else "Listen to ${t.label}", Modifier.size(20.dp))
                    }
                }
            }
        }
    } })
}

/** What the watch side offers, and Reconnect. */
@Composable
internal fun WatchPage(connected: Boolean, onReconnect: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(if (connected) "Your watch is connected." else "Your watch is not connected. Keep it near the phone with Bluetooth on.", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(horizontal = 4.dp))
    if (!connected) MainButton("Reconnect", onClick = onReconnect)
    Steps(listOf("App: open PulseHRV on the watch to take a reading there.", "Tile: press and hold the watch tiles, tap Add and choose PulseHRV.", "Watch face: press and hold the watch face and choose PulseHRV."))
}

/** Opens the share sheet with a short note: app version, phone and Android version. No readings are ever included. */
internal fun sendFeedback(context: android.content.Context) {
    val v = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
    val text = "PulseHRV $v on ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE}.\n\nWhat happened, or what would help:\n"
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_SUBJECT, "PulseHRV feedback").putExtra(android.content.Intent.EXTRA_TEXT, text)
    context.startActivity(android.content.Intent.createChooser(send, "Send feedback").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
}
