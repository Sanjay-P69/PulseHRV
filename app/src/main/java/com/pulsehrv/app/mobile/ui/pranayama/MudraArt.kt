package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.pranayama.CueRoute
import com.pulsehrv.app.mobile.pranayama.Finger
import com.pulsehrv.app.mobile.pranayama.HandDiagram
import com.pulsehrv.app.mobile.pranayama.Mudra

/**
 * Simple line drawings of the hand positions. A schematic, like a sketch on a site drawing:
 * it shows which fingertips meet and which fold, the written steps carry the detail.
 */
@Composable
fun MudraIcon(mudra: Mudra, color: Color, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    // A drawn picture (res/drawable/mudra_<id>.webp in drawable-nodpi) wins when one is bundled; else the sketch below.
    val context = androidx.compose.ui.platform.LocalContext.current
    val resId = androidx.compose.runtime.remember(mudra.id) {
        context.resources.getIdentifier("mudra_${mudra.id}", "drawable", context.packageName)
    }
    if (resId != 0) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(resId), contentDescription = mudra.name,
            modifier = modifier.size(size).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
        )
        return
    }
    Canvas(modifier.size(size)) {
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (val d = mudra.diagram) {
            is HandDiagram.OneHand -> drawOneHand(d, color, stroke)
            is HandDiagram.TwoHands -> drawTwoHands(d, color, stroke)
        }
    }
}

private fun DrawScope.p(x: Float, y: Float) = Offset(x * size.width, y * size.height)

private fun DrawScope.drawOneHand(d: HandDiagram.OneHand, color: Color, stroke: Stroke) {
    val fingers = listOf(Finger.INDEX to 0.36f, Finger.MIDDLE to 0.48f, Finger.RING to 0.60f, Finger.LITTLE to 0.71f)
    val lengths = mapOf(Finger.INDEX to 0.36f, Finger.MIDDLE to 0.40f, Finger.RING to 0.36f, Finger.LITTLE to 0.28f)
    val baseY = 0.52f
    val meet = p(0.24f, 0.36f)            // where touching fingertips meet the thumb tip
    // Palm and wrist
    val palm = Path().apply {
        moveTo(p(0.30f, baseY).x, p(0.30f, baseY).y)
        lineTo(p(0.30f, 0.84f).x, p(0.30f, 0.84f).y)
        quadraticBezierTo(p(0.32f, 0.92f).x, p(0.32f, 0.92f).y, p(0.40f, 0.98f).x, p(0.40f, 0.98f).y)
        moveTo(p(0.77f, baseY).x, p(0.77f, baseY).y)
        lineTo(p(0.77f, 0.80f).x, p(0.77f, 0.80f).y)
        quadraticBezierTo(p(0.75f, 0.92f).x, p(0.75f, 0.92f).y, p(0.68f, 0.98f).x, p(0.68f, 0.98f).y)
    }
    drawPath(palm, color, style = stroke)
    val fw = 0.1f
    fingers.forEach { (f, x) ->
        val len = lengths.getValue(f)
        when (f) {
            in d.touchThumb -> {
                val path = Path().apply {
                    moveTo(p(x, baseY).x, p(x, baseY).y)
                    quadraticBezierTo(p(x - 0.02f, baseY - len * 0.9f).x, p(x, baseY - len * 0.9f).y, meet.x, meet.y)
                }
                drawPath(path, color, style = Stroke(width = stroke.width * 1.5f, cap = StrokeCap.Round))
            }
            in d.foldedUnderThumb, in d.foldedInPalm -> {
                // Knuckle bump: the finger bends down into the palm
                drawRoundRect(color, topLeft = p(x - fw / 2, baseY - 0.10f), size = Size(fw * size.width, 0.16f * size.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(fw * size.width / 2), style = stroke)
            }
            else -> drawRoundRect(color, topLeft = p(x - fw / 2, baseY - len), size = Size(fw * size.width, (len + 0.04f) * size.height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(fw * size.width / 2), style = stroke)
        }
    }
    // Thumb
    val thumbTip = when {
        d.thumbTucked -> p(0.66f, 0.62f)
        d.touchThumb.isNotEmpty() -> meet
        d.foldedUnderThumb.isNotEmpty() -> p(fingers.first { it.first in d.foldedUnderThumb }.second, baseY - 0.02f)
        else -> p(0.12f, 0.46f)
    }
    val thumb = Path().apply {
        moveTo(p(0.30f, 0.80f).x, p(0.30f, 0.80f).y)
        quadraticBezierTo(p(0.12f, 0.70f).x, p(0.12f, 0.70f).y, thumbTip.x, thumbTip.y)
    }
    drawPath(thumb, color, style = stroke)
    if (d.touchThumb.isNotEmpty()) drawCircle(color, radius = 0.045f * size.width, center = meet, style = stroke)
}

private fun DrawScope.drawTwoHands(d: HandDiagram.TwoHands, color: Color, stroke: Stroke) {
    fun path(vararg pts: Pair<Float, Float>) = Path().apply {
        pts.forEachIndexed { i, (x, y) -> val o = p(x, y); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
    }
    when (d) {
        HandDiagram.TwoHands.PALMS_TOGETHER -> {
            drawPath(path(0.22f to 0.98f, 0.40f to 0.55f, 0.50f to 0.06f, 0.60f to 0.55f, 0.78f to 0.98f), color, style = stroke)
            drawPath(path(0.50f to 0.06f, 0.50f to 0.80f), color, style = stroke)
            drawPath(path(0.36f to 0.66f, 0.50f to 0.80f, 0.64f to 0.66f), color, style = stroke)
        }
        HandDiagram.TwoHands.INTERLACED_STEEPLE, HandDiagram.TwoHands.INTERLACED_POINT_DOWN -> {
            val down = d == HandDiagram.TwoHands.INTERLACED_POINT_DOWN
            drawOval(color, topLeft = p(0.22f, 0.38f), size = Size(0.56f * size.width, 0.36f * size.height), style = stroke)
            for (i in 0..3) drawArc(color, 200f, 140f, false, topLeft = p(0.27f + i * 0.12f, 0.42f),
                size = Size(0.1f * size.width, 0.1f * size.height), style = stroke)
            if (down) drawPath(path(0.46f to 0.72f, 0.48f to 0.98f, 0.52f to 0.98f, 0.54f to 0.72f), color, style = stroke)
            else drawPath(path(0.46f to 0.40f, 0.48f to 0.06f, 0.52f to 0.06f, 0.54f to 0.40f), color, style = stroke)
        }
        HandDiagram.TwoHands.CUPPED -> {
            drawArc(color, 0f, 180f, false, topLeft = p(0.10f, 0.30f), size = Size(0.8f * size.width, 0.55f * size.height), style = stroke)
            drawArc(color, 0f, 180f, false, topLeft = p(0.18f, 0.38f), size = Size(0.64f * size.width, 0.40f * size.height), style = stroke)
            drawOval(color, topLeft = p(0.34f, 0.40f), size = Size(0.32f * size.width, 0.16f * size.height), style = stroke)
        }
        HandDiagram.TwoHands.CROSSED_WRISTS -> {
            drawPath(path(0.30f to 0.98f, 0.62f to 0.45f), color, style = stroke)
            drawPath(path(0.70f to 0.98f, 0.38f to 0.45f), color, style = stroke)
            for (k in 0..3) {
                drawPath(path(0.62f to 0.45f, 0.70f + k * 0.07f to 0.12f + k * 0.08f), color, style = stroke)
                drawPath(path(0.38f to 0.45f, 0.30f - k * 0.07f to 0.12f + k * 0.08f), color, style = stroke)
            }
        }
        HandDiagram.TwoHands.FINGERTIPS_TOUCH -> {
            drawArc(color, 90f, 180f, false, topLeft = p(0.12f, 0.20f), size = Size(0.76f * size.width, 0.6f * size.height), style = stroke)
            drawArc(color, 270f, 180f, false, topLeft = p(0.12f, 0.20f), size = Size(0.76f * size.width, 0.6f * size.height), style = stroke)
            for (k in 0..4) drawCircle(color, 0.03f * size.width, p(0.5f, 0.24f + k * 0.13f))
        }
        HandDiagram.TwoHands.THUMB_UP_CLASP, HandDiagram.TwoHands.THUMB_WRAPPED -> {
            drawRoundRect(color, topLeft = p(0.22f, 0.45f), size = Size(0.56f * size.width, 0.42f * size.height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(0.18f * size.width), style = stroke)
            for (i in 1..3) drawPath(path(0.22f + i * 0.14f to 0.45f, 0.22f + i * 0.14f to 0.60f), color, style = stroke)
            if (d == HandDiagram.TwoHands.THUMB_UP_CLASP)
                drawRoundRect(color, topLeft = p(0.44f, 0.08f), size = Size(0.12f * size.width, 0.40f * size.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(0.06f * size.width), style = stroke)
            else drawPath(path(0.22f to 0.62f, 0.06f to 0.50f), color, style = stroke)
        }
    }
}

/** Small line icon for a breath cue: nose, mouth, left/right nostril, hold (pause) or empty. */
@Composable
fun CueIcon(route: CueRoute, color: Color, modifier: Modifier = Modifier, iconSize: Dp = 18.dp) {
    Canvas(modifier.size(iconSize)) {
        val s = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(vararg pts: Pair<Float, Float>) = drawPath(Path().apply {
            pts.forEachIndexed { i, (x, y) -> val o = p(x, y); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
        }, color, style = s)
        when (route) {
            CueRoute.NOSE, CueRoute.LEFT_NOSTRIL, CueRoute.RIGHT_NOSTRIL -> {
                line(0.50f to 0.08f, 0.40f to 0.62f, 0.30f to 0.74f, 0.42f to 0.86f, 0.58f to 0.86f, 0.70f to 0.74f, 0.60f to 0.62f)
                if (route == CueRoute.LEFT_NOSTRIL) drawCircle(color, 0.08f * size.width, p(0.34f, 0.80f))
                if (route == CueRoute.RIGHT_NOSTRIL) drawCircle(color, 0.08f * size.width, p(0.66f, 0.80f))
            }
            CueRoute.MOUTH -> {
                drawOval(color, topLeft = p(0.12f, 0.34f), size = Size(0.76f * size.width, 0.34f * size.height), style = s)
                line(0.12f to 0.51f, 0.88f to 0.51f)
            }
            CueRoute.HOLD -> { line(0.36f to 0.22f, 0.36f to 0.78f); line(0.64f to 0.22f, 0.64f to 0.78f) }
            CueRoute.EMPTY -> drawCircle(color, 0.3f * size.width, p(0.5f, 0.5f), style = s)
        }
    }
}
