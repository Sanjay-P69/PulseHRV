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
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.Text

private val time = TextStyle(fontSize = 30.sp, lineHeight = 33.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
private val line = TextStyle(fontSize = 15.sp, lineHeight = 18.sp, fontFeatureSettings = "tnum")

/** One screen while breathing: time left, heart rate, and the HRV lines of the strap (solid) and the watch (dashed). */
@Composable
internal fun PracticeLinesScreen(p: PracticeMirror.Practice, word: String?, left: Int, now: Long, watchBpm: Int?, lines: HrvLines.State, onPause: () -> Unit, onStop: () -> Unit) {
    val teal = WatchTheme.primary
    val white = WatchTheme.onSurface
    Column(Modifier.fillMaxSize().background(Color.Black).padding(horizontal = 16.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(mmss(left), style = time, color = white)
        Text("HRV, ms", style = line, color = WatchTheme.onSurfaceVariant)
        Text(listOfNotNull(if (p.paused) "Paused" else word, (lines.bpm(now) ?: watchBpm?.takeIf { it > 0 })?.let { "\u2661 $it" }).joinToString("  "),
            style = line, color = WatchTheme.onSurfaceVariant, maxLines = 1)
        Canvas(Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp)) {
            val all = lines.strap + lines.watch
            if (all.size < 2) return@Canvas
            val from = all.minOf { it.first }; val span = (all.maxOf { it.first } - from).coerceAtLeast(1L)
            val lo = all.minOf { it.second }; val range = (all.maxOf { it.second } - lo).coerceAtLeast(10)
            listOf(lines.strap to null, lines.watch to PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))).forEach { (points, dash) ->
                val path = Path()
                points.forEachIndexed { i, (t, v) ->
                    val o = Offset((t - from).toFloat() / span * size.width, size.height - (v - lo).toFloat() / range * size.height)
                    if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                }
                drawPath(path, if (dash == null) teal else white, style = Stroke((if (dash == null) 3 else 2).dp.toPx(), cap = StrokeCap.Round, pathEffect = dash))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            lines.strap.lastOrNull()?.takeIf { now - it.first < 20_000 }?.let { Text("\u2501 Strap ${it.second}", style = line, color = teal) }
            Text(lines.watch.lastOrNull()?.takeIf { now - it.first < 20_000 }?.let { "\u2505 Watch ${it.second}" } ?: "Watch \u2013", style = line, color = white)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 2.dp)) {
            Round(if (p.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (p.paused) "Resume" else "Pause", onPause)
            if (p.paused) Round(Icons.Rounded.Stop, "Stop", onStop)
        }
    }
}

@Composable
private fun Round(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) =
    Box(Modifier.size(52.dp).clip(CircleShape).background(WatchTheme.primaryContainer).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = WatchTheme.primary, modifier = Modifier.size(28.dp))
    }
