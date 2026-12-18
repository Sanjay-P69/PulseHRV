package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors

/** One breath cycle as a rounded trapezoid: up (in), flat (hold), down (out), flat (empty). */
@Composable
fun BreathShape(secs: List<Double>, modifier: Modifier = Modifier) {
    val teal = HealthColors.teal; val blue = HealthColors.neutral; val coral = HealthColors.strained
    Canvas(modifier) {
        val total = secs.sum().takeIf { it > 0 } ?: return@Canvas
        val pad = 6.dp.toPx()
        val w = size.width - 2 * pad
        val top = pad; val bot = size.height - pad
        var x = pad
        val path = Path().apply {
            moveTo(x, bot)
            secs.forEachIndexed { i, s ->
                x += (s / total * w).toFloat()
                lineTo(x, if (i == 0 || i == 1) top else bot)
            }
        }
        drawPath(path, Brush.horizontalGradient(listOf(teal, blue, coral), startX = pad, endX = pad + w),
            style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.cornerPathEffect(16.dp.toPx())))
        drawCircle(teal, 3.dp.toPx(), Offset(pad, bot))
    }
}
