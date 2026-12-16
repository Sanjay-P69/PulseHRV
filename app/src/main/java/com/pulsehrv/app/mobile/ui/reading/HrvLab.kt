package com.pulsehrv.app.mobile.ui.reading

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.HrvGeometry
import com.pulsehrv.app.mobile.ui.charts.*
import kotlin.math.roundToInt

/**
 * HRV Lab: the reading's beats as an RR histogram (Mode / AMo, the inputs of the stress index) and a
 * Poincaré plot (SD1 / SD2). Each card: chart + chips, a tap-to-read line, then "What this means".
 */
@Composable
fun HrvLab(beats: List<Pair<Int, Int>>, kept: Set<Int>) {
    val keptMs = remember(beats, kept) { beats.filter { it.first in kept }.map { it.second } }
    if (keptMs.size < 10) return
    val hist = remember(keptMs) { HrvGeometry.histogram(keptMs) }
    val poin = remember(beats, kept) { HrvGeometry.poincare(beats, kept) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("HRV Lab", color = HealthColors.titleColor, fontWeight = FontWeight.Bold, fontSize = TypeScale.body)
        LabCard("Beat-length histogram", listOf("Mode ${hist.modeMs} ms", "AMo ${hist.amoPct.roundToInt()}%"), HrvGeometry.histogramMeaning(hist)) {
            HistogramChart(hist)
        }
        if (poin.sd1 > 0f) LabCard(
            "Poincaré plot", listOf("SD1 ${poin.sd1.roundToInt()} ms", "SD2 ${poin.sd2.roundToInt()} ms", "SD1/SD2 ${"%.2f".format(poin.ratio)}"),
            HrvGeometry.poincareMeaning(poin) + " Each dot is one beat against the next; SD1 is the cloud's width (fast, rest-and-repair changes), SD2 its length (slower, overall changes)."
        ) { PoincareChart(poin) }
        SpectrumCard(beats, kept)
    }
}

@Composable
private fun LabCard(title: String, chips: List<String>, meaning: String, chart: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(12.dp), color = HealthColors.innerSurface, border = BorderStroke(1.dp, HealthColors.cardBorder)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold, fontSize = TypeScale.body)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                chips.forEach { c ->
                    Text(c, color = HealthColors.titleColor, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(HealthColors.cardBackground).padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
            chart()
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { open = !open }, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("What this means", color = HealthColors.teal, fontWeight = FontWeight.SemiBold, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
                Text(if (open) "Hide ▲" else "Show ▼", color = HealthColors.teal, fontSize = TypeScale.caption)
            }
            if (open) Text(meaning, color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 20.sp)
        }
    }
}

@Composable
private fun HistogramChart(h: HrvGeometry.Histogram) {
    val bar = HealthColors.teal.copy(alpha = 0.55f)
    val mode = HealthColors.teal
    val selC = HealthColors.titleColor
    var widthPx by remember { mutableIntStateOf(0) }
    val n = h.bins.size
    val xs = remember(widthPx, n) { List(n) { (it + 0.5f) * widthPx / n } }
    val sel = rememberScrubIndex(h)
    val i = sel.intValue
    val maxC = h.bins.maxOf { it.count }.coerceAtLeast(1)
    val labelPx = with(LocalDensity.current) { TypeScale.caption.toPx() * 0.85f }
    val readout = h.bins.getOrNull(i)?.let { b ->
        listOf("${b.fromMs}–${b.toMs} ms" + if (i == h.modeIndex) " · Mode" else "",
            "${b.count} beats", "${(b.count * 100f / h.total).roundToInt()}% of all beats")
    } ?: emptyList()
    ScrubbedChart(xs.getOrNull(i), readout) {
        Canvas(Modifier.fillMaxWidth().height(140.dp).onSizeChanged { widthPx = it.width }.scrub({ xs }, { sel.intValue = it })
            .semantics { contentDescription = "Histogram of beat lengths, mode ${h.modeMs} ms" }) {
            val bw = size.width / n
            fun y(c: Float) = size.height - c / (maxC * 1.15f) * size.height
            yGrid(niceTicks(0f, maxC.toFloat()), ::y, { "${it.roundToInt()} beats" }, labelPx)
            h.bins.forEachIndexed { k, b ->
                val c = if (k == i) selC else if (k == h.modeIndex) mode else bar
                drawRect(c, Offset(k * bw + bw * 0.1f, y(b.count.toFloat())), Size(bw * 0.8f, size.height - y(b.count.toFloat())))
            }
        }
    }
    Row(Modifier.fillMaxWidth()) {
        Text("${h.bins.first().fromMs} ms", color = HealthColors.captionColor, fontSize = TypeScale.caption, modifier = Modifier.weight(1f))
        Text("beat length", color = HealthColors.captionColor, fontSize = TypeScale.caption, modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text("${h.bins.last().toMs} ms", color = HealthColors.captionColor, fontSize = TypeScale.caption, modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
private fun PoincareChart(p: HrvGeometry.Poincare) {
    val keptC = HealthColors.teal
    val grey = HealthColors.captionColor
    val selC = HealthColors.titleColor
    val ell = HealthColors.optimal
    val all = p.pairs.flatMap { listOf(it.rrN, it.rrN1) }
    val pad = ((all.max() - all.min()) * 0.08f).coerceAtLeast(10f)
    val lo = all.min() - pad; val hi = all.max() + pad
    var sidePx by remember { mutableIntStateOf(0) }
    fun px(v: Float) = (v - lo) / (hi - lo) * sidePx
    val pts = remember(sidePx, p) { p.pairs.map { Offset(px(it.rrN.toFloat()), sidePx - px(it.rrN1.toFloat())) } }
    val sel = rememberScrubIndex(p)
    val i = sel.intValue
    fun pick(o: Offset) { if (pts.isNotEmpty()) sel.intValue = pts.indices.minBy { (pts[it] - o).getDistanceSquared() } }
    val labelPx = with(LocalDensity.current) { TypeScale.caption.toPx() * 0.85f }
    val readout = p.pairs.getOrNull(i)?.let { q ->
        listOf("Beat pair ${i + 1}", "This beat ${q.rrN} ms → next ${q.rrN1} ms",
            "Change ${q.rrN1 - q.rrN} ms", if (q.kept) "Both beats kept" else "Includes a removed beat (grey)")
    } ?: emptyList()
    ScrubbedChart(pts.getOrNull(i)?.x, readout) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(1f).onSizeChanged { sidePx = it.width }
            .pointerInput(pts) { detectTapGestures { pick(it) } }
            .pointerInput(pts) { detectHorizontalDragGestures { change, _ -> change.consume(); pick(change.position) } }
            .semantics { contentDescription = "Poincaré plot, SD1 ${p.sd1.roundToInt()} ms, SD2 ${p.sd2.roundToInt()} ms" }) {
            fun x(v: Float) = (v - lo) / (hi - lo) * size.width
            fun y(v: Float) = size.height - (v - lo) / (hi - lo) * size.height
            yGrid(niceTicks(lo, hi), ::y, { "${it.roundToInt()} ms" }, labelPx)
            drawLine(grey.copy(alpha = 0.5f), Offset(x(lo), y(lo)), Offset(x(hi), y(hi)), 1.5f)   // identity line y = x
            // Fitted ellipse: centred on the mean beat, SD2 along the identity line, SD1 across it (±2 SD).
            val cx = x(p.centre); val cy = y(p.centre)
            val scale = size.width / (hi - lo)
            val a = 2 * p.sd2 * scale; val b = 2 * p.sd1 * scale
            rotate(-45f, Offset(cx, cy)) {
                drawOval(ell, Offset(cx - a, cy - b), Size(2 * a, 2 * b), style = Stroke(2.dp.toPx()))
            }
            p.pairs.forEachIndexed { k, q ->
                drawCircle(if (q.kept) keptC.copy(alpha = 0.7f) else grey, if (q.kept) 2.5.dp.toPx() else 3.dp.toPx(), Offset(x(q.rrN.toFloat()), y(q.rrN1.toFloat())))
                if (k == i) drawCircle(selC, 6.dp.toPx(), Offset(x(q.rrN.toFloat()), y(q.rrN1.toFloat())), style = Stroke(2f))
            }
        }
    }
    Text("Across: this beat (ms) · Up: next beat (ms) · Diagonal: no change", color = HealthColors.captionColor, fontSize = TypeScale.caption)
}
