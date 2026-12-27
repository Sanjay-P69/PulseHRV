package com.pulsehrv.app.mobile.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.insights.TodaySummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private fun fmt(pattern: String, t: Long): String = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(t))
private val tabular = TextStyle(fontFeatureSettings = "tnum")

/** What the watch symbol says, in words for the screen reader and the menu. */
internal fun watchWords(w: WatchStatus): String = when {
    w.measuringSecondsLeft != null -> "Watch: reading now, ${w.measuringSecondsLeft / 60}:${"%02d".format(w.measuringSecondsLeft % 60)} left"
    !w.connected -> "Watch not connected"
    w.charging -> "Watch is charging"
    !w.onWrist -> "Watch is not on your wrist"
    else -> "Watch connected"
}

/** Date on the left; the watch symbol and Settings on the right. A line appears only while a reading runs. */
@Composable
internal fun TodayHeader(now: Long, watch: WatchStatus, onStop: () -> Unit, onReconnect: () -> Unit, onSettings: () -> Unit, showWatch: Boolean = true, strap: StrapShown? = null, onStrapSetUp: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = Space.s, top = Space.l, bottom = Space.s)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Text(fmt("EEEE, d MMM", now), color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            strap?.let { StrapSymbol(it, onStrapSetUp) }
            if (showWatch) WatchSymbol(watch, onReconnect)
            FilledIconButton(onClick = onSettings, modifier = Modifier.size(48.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = HealthColors.innerSurface, contentColor = HealthColors.subtitleColor)) {
                Icon(Icons.Outlined.Settings, contentDescription = "Settings")
            }
        }
        watch.measuringSecondsLeft?.let { left ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Reading now, ${left / 60}:${"%02d".format(left % 60)} left", color = HealthColors.subtitleColor, fontSize = TypeScale.body, style = tabular, modifier = Modifier.weight(1f))
                TextButton(onClick = onStop, modifier = Modifier.heightIn(min = 48.dp)) { Text("Stop", color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium) }
            }
        }
    }
}

/** Green when connected and worn, amber while charging or off the wrist, red with a slash when not connected. Tap: what it means. */
@Composable
private fun WatchSymbol(w: WatchStatus, onReconnect: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val (bg, fg) = when {
        !w.connected -> HealthColors.strained.copy(alpha = 0.16f) to HealthColors.strained
        w.charging || !w.onWrist -> HealthColors.moderate.copy(alpha = 0.18f) to HealthColors.moderate
        else -> HealthColors.optimal.copy(alpha = 0.18f) to HealthColors.optimal
    }
    val words = watchWords(w)
    Box {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(bg).clickable(onClickLabel = "Watch status") { open = true }.semantics { contentDescription = words },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.Watch, contentDescription = null, tint = fg, modifier = Modifier.size(26.dp).drawWithContent {
                drawContent()
                if (!w.connected) drawLine(fg, Offset(2.dp.toPx(), 2.dp.toPx()), Offset(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()), 2.5.dp.toPx())
            })
        }
        DropdownMenu(open, onDismissRequest = { open = false }, containerColor = HealthColors.cardBackground) {
            Text(words, color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(horizontal = Space.l, vertical = Space.s))
            if (!w.connected) DropdownMenuItem(text = { Text("Reconnect", color = HealthColors.teal, fontSize = TypeScale.body) }, onClick = { open = false; onReconnect() })
        }
    }
}

/** "This morning, 7:03 am   ◆ Busy, 31 ms"; when that one was missed, the stand-in and why. */
@Composable
internal fun MorningLine(m: TodaySummary.Morning, b: ReadingInsights.Baseline, onOpen: (MeasurementSession) -> Unit) {
    val st = ReadingInsights.state(m.reading, b)
    Column(Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(16.dp)).background(HealthColors.innerSurface)
        .clickable { onOpen(m.reading) }.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("This morning, ${fmt("h:mm a", m.reading.timestamp)}", color = HealthColors.titleColor, fontSize = TypeScale.body, style = tabular, modifier = Modifier.weight(1f))
            Text("${toneSymbol(st.tone)} ${st.title}, ${m.reading.rmssdStandard.roundToInt()} ms", color = stateColor(st), fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
        }
        if (m.late) Text(
            "The morning reading was missed" + (m.missed?.let { ": $it" } ?: "") + ". The next clear reading is used.",
            color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 4.dp)
        )
    }
}

/** One row under today's readings: how many could not be used. Tap: each with its time and reason. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotTakenRow(list: List<TodaySummary.NotTaken>) {
    if (list.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    val counts = list.groupingBy { it.why }.eachCount().entries.joinToString { (w, n) -> "$n ${w.word.lowercase()}" }
    Row(
        Modifier.padding(start = Space.l, end = Space.l, top = Space.m).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(HealthColors.innerSurface)
            .clickable(onClickLabel = "See them") { open = true }.heightIn(min = 64.dp).padding(horizontal = Space.l, vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)
    ) {
        Icon(Icons.Outlined.ErrorOutline, null, tint = HealthColors.subtitleColor)
        Column(Modifier.weight(1f)) {
            Text("${list.size} ${if (list.size == 1) "reading" else "readings"} not taken", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
            Text(counts, color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 18.sp)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = HealthColors.subtitleColor)
    }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }, containerColor = HealthColors.background) {
        Column(Modifier.padding(start = Space.l, end = Space.l, bottom = Space.xl)) {
            Text("${list.size} ${if (list.size == 1) "reading" else "readings"} not taken", color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = Space.s))
            Text("They are not in the graphs or your normal range.", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(start = Space.s, top = 4.dp, bottom = Space.m))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                list.forEachIndexed { i, n ->
                    Row(Modifier.fillMaxWidth().clip(listShape(i, list.size)).background(HealthColors.row).padding(Space.l), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                        Text(fmt("h:mm a", n.timestamp), color = HealthColors.titleColor, fontSize = TypeScale.body, style = tabular, modifier = Modifier.widthIn(min = 72.dp))
                        Column(Modifier.weight(1f)) {
                            Text(n.why.word, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                            Text(n.detail, color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp)
                        }
                    }
                }
            }
            if (list.any { it.why == TodaySummary.Why.POOR || it.why == TodaySummary.Why.OFF_WRIST })
                Surface(Modifier.fillMaxWidth().padding(top = Space.m), shape = RoundedCornerShape(20.dp), color = HealthColors.innerSurface) {
                    Text("Tip: wear the watch a finger above the wrist bone, snug, and sit still for the reading.", color = HealthColors.bodyColor, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(Space.l))
                }
        }
    }
}

/** Evening: the watch is low. Stays until it is on the charger. */
@Composable
internal fun BatteryCard(level: Int) = Surface(Modifier.padding(start = Space.l, end = Space.l, bottom = Space.s).fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = HealthColors.moderate.copy(alpha = 0.18f)) {
    Row(Modifier.padding(Space.l), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        Icon(com.pulsehrv.app.mobile.ui.common.AppIcons.battery, null, tint = HealthColors.moderate)
        Column(Modifier.weight(1f)) {
            Text("Watch battery $level%", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
            Text("Put it on the charger for the night readings.", color = HealthColors.bodyColor, fontSize = 14.sp, lineHeight = 19.sp)
        }
    }
}
