package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale

/** For comparing the instruments: the strap's HRV as a solid line, the watch's as a dashed one, on one scale. */
@Composable
internal fun TwoHrvCurves(strap: List<Pair<Int, Int>>, watch: List<Pair<Int, Int>>, modifier: Modifier, height: Int, lost: Boolean) {
    val solid = HealthColors.teal
    val dashed = HealthColors.titleColor
    fun now(p: List<Pair<Int, Int>>) = p.lastOrNull()?.let { "${it.second} ms" } ?: "…"
    Surface(shape = RoundedCornerShape(24.dp), color = HealthColors.cardBackground, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("HRV while breathing", color = HealthColors.subtitleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Strap ━ ${if (lost) "…" else now(strap)}", color = solid, fontSize = TypeScale.body, fontWeight = FontWeight.Bold)
                Text("Watch ┅ ${now(watch)}", color = dashed, fontSize = TypeScale.body, fontWeight = FontWeight.Bold)
            }
            val all = strap + watch
            if (all.size < 2) Text("The lines start after about a minute. Keep the watch arm still.", color = dashed, fontSize = TypeScale.body, modifier = Modifier.heightIn(min = height.dp).padding(top = 8.dp))
            else {
                val from = all.minOf { it.first }; val span = (all.maxOf { it.first } - from).coerceAtLeast(1)
                val lo = all.minOf { it.second }; val range = (all.maxOf { it.second } - lo).coerceAtLeast(10)
                Canvas(Modifier.fillMaxWidth().height(height.dp).padding(vertical = 6.dp).clearAndSetSemantics { }) {
                    listOf(strap to null, watch to PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))).forEach { (points, dash) ->
                        val path = Path()
                        points.forEachIndexed { i, (t, v) ->
                            val o = Offset((t - from).toFloat() / span * size.width, size.height - (v - lo).toFloat() / range * size.height)
                            if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                        }
                        drawPath(path, if (dash == null) solid else dashed, style = Stroke((if (dash == null) 3 else 2).dp.toPx(), cap = StrokeCap.Round, pathEffect = dash))
                    }
                }
            }
        }
    }
}
