package com.pulsehrv.app.mobile.ui.settings

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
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

/** The grouped list of Settings. [onOpen] gets the number of the page in [Page] order: morning, watch, health, Drive, copy, profile, numbers, about. */
@Composable
internal fun SettingsList(
    s: WatchSettings, watchConnected: Boolean, healthConnected: Boolean, driveText: String, modifier: Modifier = Modifier,
    onInterval: (String) -> Unit = {}, onSilentNight: (Boolean) -> Unit = {}, onMorningCharts: (Boolean) -> Unit = {}, onOpen: (Int) -> Unit = {}, place: LazyListState = rememberLazyListState()
) = LazyColumn(modifier.fillMaxSize(), state = place, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 112.dp)) {
    item { BigTitle("Settings", Modifier.padding(start = 4.dp)) }
    item {
        GroupHead("Readings")
        val every = when (s.intervalMode) { "30M" -> "Every 30 minutes, day and night"; "2H" -> "Every 2 hours, day and night"; "NIGHT" -> "11 PM to 6 AM only"; else -> "Every hour, day and night" }
        ListRow("Automatic readings", every, 0, 4, icon = AppIcons.clock, below = {
            Segments(listOf("30M" to "30 min", "1H" to "1 hour", "2H" to "2 hours", "NIGHT" to "Night only"), s.intervalMode, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), onInterval)
        })
        SwitchRow("Silent night", "Readings continue with no sound, vibration or light", s.silentNight, 1, 4, icon = AppIcons.moon, onChange = onSilentNight)
        ListRow("Morning reading", if (s.morningEnabled) "A 3-minute reading when you first put the watch on" else "Off", 2, 4, icon = AppIcons.sun, onClick = { onOpen(0) })
        SwitchRow("Charts use morning readings only", "For Week and Month. Day shows every reading", s.chartsMorningOnly, 3, 4, icon = AppIcons.chart, onChange = onMorningCharts)
    }
    item { GroupHead("Breathing practice"); MusicChoice() }
    item { GroupHead("Watch"); ListRow("Galaxy Watch", if (watchConnected) "Connected, with watch face and tile" else "Not connected", 0, 1, icon = AppIcons.watch, onClick = { onOpen(1) }) }
    item { GroupHead("Health Connect"); ListRow("Sleep and workouts", if (healthConnected) "Connected to Samsung Health" else "Not connected", 0, 1, icon = AppIcons.heart, onClick = { onOpen(2) }) }
    item {
        GroupHead("Backup")
        ListRow("Google Drive", driveText, 0, 2, icon = AppIcons.cloud, onClick = { onOpen(3) })
        ListRow("A copy on this phone", "Save or restore a backup file", 1, 2, icon = AppIcons.phone, onClick = { onOpen(4) })
    }
    item { GroupHead("Profile"); ListRow("Age and sex", "Used for exercise calories", 0, 1, icon = AppIcons.person, onClick = { onOpen(5) }) }
    item { GroupHead("Advanced"); ListRow("How the numbers are calculated", "Beat finder, beat filter. Changes your numbers", 0, 1, icon = AppIcons.sliders, onClick = { onOpen(6) }) }
    item { GroupHead("About"); ListRow("PulseHRV", "Wellness guidance, not a medical device", 0, 1, icon = AppIcons.info, onClick = { onOpen(7) }) }
}

/** Four pieces of music; a tap chooses, the round button lets you listen first. */
@Composable
private fun MusicChoice() {
    val context = LocalContext.current
    var chosen by remember { mutableStateOf(BreathingTune.chosen(context)) }
    var playing by remember { mutableStateOf<BreathingTune?>(null) }
    val music = remember { BreathingMusic(context) }
    DisposableEffect(Unit) { onDispose { music.stop() } }
    ListRow("Music", chosen.label, 0, 1, icon = AppIcons.note, below = {
        Column(Modifier.selectableGroup().padding(bottom = 8.dp)) {
            BreathingTune.entries.forEach { t ->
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
    })
}

/** What the watch side offers, and Reconnect. */
@Composable
internal fun WatchPage(connected: Boolean, onReconnect: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(if (connected) "Your watch is connected." else "Your watch is not connected. Keep it near the phone with Bluetooth on.", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(horizontal = 4.dp))
    if (!connected) MainButton("Reconnect", onClick = onReconnect)
    Steps(listOf("App: open PulseHRV on the watch to take a reading there.", "Tile: press and hold the watch tiles, tap Add and choose PulseHRV.", "Watch face: press and hold the watch face and choose PulseHRV."))
}
