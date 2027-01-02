package com.pulsehrv.app.mobile.ui.insight

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.PersonalNormal
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.GraphNumbers
import kotlin.math.roundToInt

/** One dot: where it stands across (0..1), its value, and the words under it. */
internal data class Dot(val at: Float, val value: Float?, val label: String)

/**
 * A line with dots over the shaded normal range, with numbers on the dots ([GraphNumbers]: every dot up to 14, else the highest
 * and lowest). [big] makes it taller with dashed range edges.
 * [mark] is a place across (0..1) for a dashed upright line (a change in how readings are taken).
 */
@Composable
internal fun DotChart(dots: List<Dot>, band: PersonalNormal.Range?, name: String, modifier: Modifier = Modifier, big: Boolean = false, mark: Float? = null,
    /** The watch's figure beside each dot, where the strap leads; drawn hollow and left out of the line. */ beside: List<Float?> = emptyList()) {
    val line = HealthColors.teal; val shade = HealthColors.teal.copy(alpha = 0.18f); val ink = HealthColors.titleColor; val sub = HealthColors.subtitleColor
    val text = rememberTextMeasurer()
    val have = dots.filter { it.value != null }
    val words = name + ": " + have.joinToString { "${it.label} ${it.value!!.roundToInt()}" } + (band?.let { ". Normal ${it.low.roundToInt()} to ${it.high.roundToInt()}" } ?: "") +
        dots.indices.mapNotNull { i -> beside.getOrNull(i)?.let { ". Watch ${dots[i].label} ${it.roundToInt()}" } }.joinToString("")
    val numbered = GraphNumbers.which(have.map { it.value })
    val smooth = have.size >= 8
    Column(modifier) {
    Canvas(Modifier.fillMaxWidth().height(if (big) 212.dp else 150.dp).semantics { contentDescription = words }) {
        if (have.isEmpty()) return@Canvas
        val v = have.map { it.value!! }
        val others = beside.filterNotNull()
        val lo = minOf(v.min(), band?.low ?: v.min(), others.minOrNull() ?: v.min()); val hi = maxOf(v.max(), band?.high ?: v.max(), others.maxOrNull() ?: v.max())
        val gap = 4.dp.toPx(); val pad = 16.dp.toPx()
        fun wide(s: String) = text.measure(s, TextStyle(fontSize = TypeScale.caption), softWrap = false).size.width + gap
        // Week dates ("6–12 Dec") go on two lines when there is no room for them side by side.
        val twoLines = dots.size in 2..4 && dots.any { ' ' in it.label } && dots.sumOf { wide(it.label).toDouble() } > size.width * 0.8f
        val axis = size.height - (if (twoLines) 54.dp else 34.dp).toPx()
        val top = (if (big || numbered.isNotEmpty()) 30.dp else 14.dp).toPx(); val bottom = axis - (if (big) 18.dp else 0.dp).toPx()
        fun x(d: Dot) = pad + d.at * (size.width - 2 * pad)
        fun y(k: Float) = bottom - (k - lo) / (hi - lo).coerceAtLeast(1f) * (bottom - top)
        band?.let { b ->
            drawRect(shade, Offset(0f, y(b.high)), Size(size.width, (y(b.low) - y(b.high)).coerceAtLeast(2f)))
            if (big) listOf(b.low, b.high).forEach { drawLine(line, Offset(0f, y(it)), Offset(size.width, y(it)), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))) }
        }
        mark?.let { m -> val mx = pad + m * (size.width - 2 * pad); drawLine(sub, Offset(mx, 0f), Offset(mx, bottom), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx()))) }
        val trail = have.map { x(it) to it.value!! }.let { if (smooth) com.pulsehrv.app.mobile.insights.Trend.line(it) else it }
        drawPath(Path().apply { trail.forEachIndexed { i, (across, k) -> if (i == 0) moveTo(across, y(k)) else lineTo(across, y(k)) } }, line,
            style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        have.forEachIndexed { i, d -> drawCircle(line, (if (i == have.lastIndex && big) 6.5f else 4.5f).dp.toPx(), Offset(x(d), y(d.value!!))) }
        dots.forEachIndexed { i, d -> beside.getOrNull(i)?.let { drawCircle(ink, 5.dp.toPx(), Offset(x(d), y(it)), style = Stroke(2.dp.toPx())) } }
        fun write(s: String, cx: Float, yTop: Float, strong: Boolean, after: Float): Float {
            val t = text.measure(s, TextStyle(color = if (strong) ink else sub, fontSize = TypeScale.caption, fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal), softWrap = false)
            val left = (cx - t.size.width / 2).coerceIn(0f, (size.width - t.size.width).coerceAtLeast(0f))
            if (left < after) return after
            drawText(t, topLeft = Offset(left, yTop)); return left + t.size.width + 4.dp.toPx()
        }
        // The first and last words always show; the ones between give way when there is no room.
        val last = dots.last(); val lastLeft = minOf(x(last) - wide(last.label) / 2, size.width - wide(last.label))
        var free = 0f
        dots.forEachIndexed { i, d ->
            val words2 = if (twoLines) (if (d.label.count { it == ' ' } > 1) d.label.replace("–", "–\n") else d.label.replace(' ', '\n')) else d.label
            if (twoLines || i == dots.lastIndex || i == 0 || x(d) + wide(d.label) / 2 < lastLeft) free = write(words2, x(d), axis + 12.dp.toPx(), false, if (i == dots.lastIndex) 0f else free)
        }
        run {
            // A number sits above its dot, or under it at the bottom of a dip, so the line never crosses it.
            var above = 0f; var below = 0f
            have.forEachIndexed { i, d ->
                if (i !in numbered) return@forEachIndexed
                val k = d.value!!; val near = listOfNotNull(have.getOrNull(i - 1)?.value, have.getOrNull(i + 1)?.value)
                val dip = near.isNotEmpty() && near.all { it > k }; val strong = i == have.lastIndex
                val numH = text.measure("0", TextStyle(fontSize = TypeScale.caption)).size.height
                val under = y(k) + 7.dp.toPx()
                val crosses = big && band != null && listOf(band.low, band.high).any { e -> y(e) in (under - 4.dp.toPx())..(under + numH + 4.dp.toPx()) }
                if (dip && !crosses) below = write("${k.roundToInt()}", x(d), y(k) + 7.dp.toPx(), strong, below) else above = write("${k.roundToInt()}", x(d), y(k) - 28.dp.toPx(), strong, above)
            }
        }
    }
    if (smooth) Text("Line: the trend. Dots: your readings.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
    }
}

/** Under a graph that has hollow circles. */
@Composable
internal fun BesideNote(beside: List<Float?>) {
    if (beside.any { it != null }) Text("○ Watch at the same times", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
}

/** "Between the dashed lines: your normal, 38–46 ms". */
@Composable
internal fun BandNote(band: PersonalNormal.Range?, personal: Boolean) {
    if (band != null) Text("Between the dashed lines: ${if (personal) "your normal" else "the typical adult range"}, ${band.low.roundToInt()}–${band.high.roundToInt()}\u00A0ms",
        color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
}
