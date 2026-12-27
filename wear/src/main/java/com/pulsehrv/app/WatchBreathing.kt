package com.pulsehrv.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.Text
import kotlinx.coroutines.delay

private val soft = TextStyle(fontSize = 14.sp, lineHeight = 17.sp, fontFeatureSettings = "tnum")
private val word = TextStyle(fontSize = 19.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
private val big = TextStyle(fontSize = 30.sp, lineHeight = 33.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")

/**
 * The practice on the phone, as the phone draws it but smaller: time left, the word, its seconds, the breath line with
 * its dot, heart rate, and Pause. The ring round the edge is how much of the practice is done. Stop shows while paused.
 */
@Composable
internal fun PracticeMirrorScreen(p: PracticeMirror.Practice, live: LiveHrv.Values?, onPause: () -> Unit, onStop: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(p.paused) { while (!p.paused) { delay(50); now = System.currentTimeMillis() } }
    val phase by PracticeMirror.phase.collectAsState()
    val left = PracticeMirror.leftSec(p, now)
    val seconds = phase?.let { ((it.endMs - now + 999) / 1000).toInt() }?.takeIf { it > 0 }
    val done = if (p.totalSec > 0) (1f - left / p.totalSec.toFloat()).coerceIn(0f, 1f) else 0f
    // Paused: the dot stays where it was.
    val along = phase?.let { (1f - (it.endMs - now).toFloat() / it.durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f) } ?: 0f
    var held by remember { mutableFloatStateOf(0f) }
    if (!p.paused) held = along

    val lines by HrvLines.now.collectAsState()
    if (live != null || lines.strapAt > 0L) {
        PracticeLinesScreen(p, phase?.word, left, now, live?.bpm, lines, onPause, onStop)
        return
    }

    val teal = WatchTheme.primary; val grey = WatchTheme.surfaceContainer
    BoxWithConstraints(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
        val h = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val edge = 5.dp.toPx(); val inset = edge / 2 + 1.dp.toPx()
            val box = Size(size.width - 2 * inset, size.height - 2 * inset)
            drawArc(grey, -90f, 360f, false, Offset(inset, inset), box, style = Stroke(edge))
            drawArc(teal, -90f, 360f * done, false, Offset(inset, inset), box, style = Stroke(edge, cap = StrokeCap.Round))
            phase?.let { now ->
                val clear = 10.dp.toPx()
                clipPath(Path().apply { addOval(Rect(clear, clear, size.width - clear, size.height - clear)) }) { breathLine(now, held, teal, grey) }
            }
        }
        Column(Modifier.fillMaxWidth().padding(top = h * 0.06f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(mmss(left), style = soft, color = WatchTheme.onSurfaceVariant)
            Text(if (p.paused) "Paused" else phase?.word ?: p.name, style = word, color = teal, maxLines = 1)
            if (p.paused) Text("Stop", style = soft.copy(fontSize = 16.sp), color = WatchTheme.onSurface, modifier = Modifier.padding(top = 4.dp)
                .clip(RoundedCornerShape(26.dp)).background(grey).clickable(role = Role.Button, onClick = onStop).heightIn(min = 52.dp).wrapContentHeight().padding(horizontal = 26.dp))
            else Text(seconds?.toString() ?: "–", style = big, color = WatchTheme.onSurface)
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                live?.bpm?.takeIf { it > 0 }?.let { Text("\u2661 $it", style = soft, color = WatchTheme.onSurfaceVariant) }
                live?.rmssd?.let { Text("HRV $it", style = soft, color = teal) }
            }
            Box(Modifier.padding(top = 2.dp).size(52.dp).clip(CircleShape).background(WatchTheme.primaryContainer).clickable(role = Role.Button, onClick = onPause),
                contentAlignment = Alignment.Center) {
                Icon(if (p.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (p.paused) "Resume" else "Pause", tint = teal, modifier = Modifier.size(28.dp))
            }
        }
    }
}

/** The line scrolls past a dot that stays in the middle: the part before, this one and the next. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.breathLine(
    phase: PracticeMirror.Phase, along: Float, teal: androidx.compose.ui.graphics.Color, grey: androidx.compose.ui.graphics.Color
) {
    val w = size.width
    fun y(level: Float) = size.height * (0.56f - 0.085f * level)
    val dotX = w * 0.5f; val seg = w * 0.42f; val flat = w * 0.14f
    val start = dotX - along * seg
    // Each breath part is a slope or a level stretch, with a short shoulder between them.
    val points = listOf(
        Offset(start - seg - flat, y(phase.before)), Offset(start - flat, y(phase.from)), Offset(start, y(phase.from)),
        Offset(start + seg, y(phase.to)), Offset(start + seg + flat, y(phase.to)), Offset(start + 2 * seg + flat, y(phase.after))
    )
    val at = Offset(dotX, y(phase.from + (phase.to - phase.from) * along))
    fun path(list: List<Offset>) = Path().apply { list.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
    val stroke = Stroke(4.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(path(listOf(at) + points.filter { it.x > at.x }), grey, style = stroke)
    drawPath(path(points.filter { it.x <= at.x } + at), teal, style = stroke)
    drawCircle(androidx.compose.ui.graphics.Color.Black, 7.dp.toPx(), at)
    drawCircle(teal, 7.dp.toPx(), at, style = Stroke(3.5.dp.toPx()))
}
