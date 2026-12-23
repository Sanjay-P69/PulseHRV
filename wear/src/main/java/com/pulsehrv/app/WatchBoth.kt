package com.pulsehrv.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Text
import kotlinx.coroutines.delay

/** Which of the two to show when a reading and a practice run together. */
enum class Both { READING, PRACTICE }

private val small = TextStyle(fontSize = 14.sp, lineHeight = 17.sp)
private val count = TextStyle(fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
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
internal fun RunningChooser(readingSub: String, p: PracticeMirror.Practice, onPick: (Both) -> Unit) {
    val now = ticking()
    WatchScaffold {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Body("Running now")
            Spacer(Modifier.height(6.dp))
            Big("Reading", readingSub, readingBg, readingInk) { onPick(Both.READING) }
            Spacer(Modifier.height(6.dp))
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

/** The reading part when HRV is measured by the practice itself: the HRV of the last minute and the heart rate. */
@Composable
internal fun PracticeReadingScreen(live: LiveHrv.Values?, onBreathe: () -> Unit) =
    WatchScaffold(edgeButton = { EdgeButton("Breathing", onBreathe, style = EdgeStyle.TONAL) }) {
        CenterContent(top = 24.dp) {
            Text("HRV, last minute", style = small, color = WatchTheme.onSurfaceVariant)
            Text(live?.rmssd?.toString() ?: "…", style = count, color = WatchTheme.onSurface)
            Text(if (live?.rmssd != null) "ms" else "keep arm still", style = small, color = WatchTheme.onSurfaceVariant)
            live?.bpm?.takeIf { it > 0 }?.let { Text("$it bpm", style = small, color = readingInk) }
        }
    }
/** A small button to the other one: "Reading 0:38" or "Breathe 6:10". */
@Composable
internal fun SwitchChip(to: Both, p: PracticeMirror.Practice, readingLeft: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val now = ticking()
    val (label, bg, ink) = if (to == Both.READING) Triple("Reading ${mmss(readingLeft)}", readingBg, readingInk) else Triple("Breathe ${mmss(PracticeMirror.leftSec(p, now))}", WatchTheme.primaryContainer, WatchTheme.primary)
    Box(modifier.clip(RoundedCornerShape(20.dp)).background(bg).clickable(role = Role.Button, onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
        Text(label, style = WatchTheme.labelMedium, color = ink)
    }
}
