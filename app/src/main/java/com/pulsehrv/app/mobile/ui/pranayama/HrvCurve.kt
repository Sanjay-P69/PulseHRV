package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale

/** HRV (RMSSD) through a practice: [points] are seconds from the start and ms. */
@Composable
internal fun HrvCurve(points: List<Pair<Int, Int>>, modifier: Modifier = Modifier, height: Int = 64, lost: Boolean = false, watch: List<Pair<Int, Int>>? = null) =
    if (watch != null) TwoHrvCurves(points, watch, modifier, height, lost) else
    Surface(shape = RoundedCornerShape(24.dp), color = HealthColors.cardBackground, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row {
                Text("HRV while breathing", color = HealthColors.subtitleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(points.lastOrNull()?.takeIf { !lost }?.let { "${it.second} ms" } ?: "…", color = HealthColors.teal, fontSize = TypeScale.title, fontWeight = FontWeight.Bold)
            }
            if (lost || points.size < 2) {
                Text(if (lost) "No signal from the watch. Check it is on and close by." else "The curve starts after about a minute. Keep the watch arm still.", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.heightIn(min = height.dp).padding(top = 8.dp))
            } else {
                val lo = points.minOf { it.second }; val hi = points.maxOf { it.second }
                val line = HealthColors.teal
                val said = "HRV from $lo to $hi milliseconds, now ${points.last().second}"
                Canvas(Modifier.fillMaxWidth().height(height.dp).padding(vertical = 6.dp).clearAndSetSemantics { contentDescription = said }) {
                    val from = points.first().first; val span = (points.last().first - from).coerceAtLeast(1)
                    val range = (hi - lo).coerceAtLeast(10)
                    val path = Path()
                    points.forEachIndexed { i, (t, v) ->
                        val o = Offset((t - from).toFloat() / span * size.width, size.height - (v - lo).toFloat() / range * size.height)
                        if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                    }
                    drawPath(path, line, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                }
                Text("From $lo to $hi ms. Not your resting HRV.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            }
        }
    }
