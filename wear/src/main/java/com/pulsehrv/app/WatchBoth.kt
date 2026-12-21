package com.pulsehrv.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Text
import kotlinx.coroutines.delay

/** Which of the two to show when a reading and a practice run together. */
enum class Both { READING, PRACTICE }

private val readingBg = Color(0xFF3B1F1D)
private val readingInk = Color(0xFFFF8A80)

@Composable
private fun ticking(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    return now
}

/** "Running now": the reading and the practice, each a large button. */
@Composable
internal fun RunningChooser(readingLeft: Int, bpm: Int, p: PracticeMirror.Practice, onPick: (Both) -> Unit) {
    val now = ticking()
    WatchScaffold {
        CenterContent(top = 34.dp) {
            Body("Running now")
            Spacer(Modifier.height(8.dp))
            Big("Reading", "${mmss(readingLeft)} left" + if (bpm > 0) " · $bpm bpm" else "", readingBg, readingInk) { onPick(Both.READING) }
            Spacer(Modifier.height(8.dp))
            Big(p.name, "${mmss(PracticeMirror.leftSec(p, now))} left" + if (p.paused) " · paused" else "", WatchTheme.primaryContainer, WatchTheme.primary) { onPick(Both.PRACTICE) }
        }
    }
}

@Composable
private fun Big(title: String, sub: String, bg: Color, ink: Color, onClick: () -> Unit) = Column(
    Modifier.widthIn(max = 180.dp).fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(bg).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp)
) {
    Text(title, style = WatchTheme.labelLarge, color = ink, maxLines = 1)
    Text(sub, style = WatchTheme.bodyMedium, color = WatchTheme.onSurfaceVariant, maxLines = 1)
}

/** The practice on the phone, seen on the watch: time left, Pause and Stop, and a button back to the reading. */
@Composable
internal fun PracticeMirrorScreen(p: PracticeMirror.Practice, readingLeft: Int, onReading: () -> Unit, onPause: () -> Unit, onStop: () -> Unit) {
    val now = ticking()
    WatchScaffold(edgeButton = { EdgeButton(if (p.paused) "Resume" else "Pause", onPause, style = EdgeStyle.TONAL) }) {
        CenterContent(top = 30.dp) {
            Text(p.name, style = WatchTheme.titleMedium, color = WatchTheme.primary, maxLines = 1)
            Text(mmss(PracticeMirror.leftSec(p, now)), style = WatchTheme.numeralLarge, color = WatchTheme.onSurface)
            Body(if (p.paused) "Paused on the phone" else "left · on the phone")
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SwitchChip(Both.READING, p, readingLeft, Modifier, onReading)
                Text("Stop", style = TextStyle(fontSize = 15.sp), color = WatchTheme.onSurfaceVariant, modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(WatchTheme.surfaceContainer)
                    .clickable(role = Role.Button, onClick = onStop).heightIn(min = 40.dp).padding(horizontal = 14.dp, vertical = 10.dp))
            }
        }
    }
}

/** A small button to the other one: "Reading 0:38" or "Breathe 6:10". */
@Composable
internal fun SwitchChip(to: Both, p: PracticeMirror.Practice, readingLeft: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val now = ticking()
    val (label, bg, ink) = if (to == Both.READING) Triple("Reading ${mmss(readingLeft)}", readingBg, readingInk) else Triple("Breathe ${mmss(PracticeMirror.leftSec(p, now))}", WatchTheme.primaryContainer, WatchTheme.primary)
    Box(modifier.clip(RoundedCornerShape(20.dp)).background(bg).clickable(role = Role.Button, onClick = onClick).heightIn(min = 40.dp).padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(label, style = WatchTheme.labelMedium, color = ink)
    }
}
