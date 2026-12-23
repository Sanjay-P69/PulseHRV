package com.pulsehrv.app.mobile.ui.reading

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.ui.charts.*
import kotlin.math.roundToInt

/** The reading's real beat-to-beat intervals, then HRV Lab. Older readings, taken before beats were stored, show a short note. */
@Composable
fun BeatDetailSection(beats: BeatsState) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Beat-to-beat intervals", color = HealthColors.titleColor, fontWeight = FontWeight.Bold, fontSize = TypeScale.body)
        when (beats) {
            BeatsState.Loading -> Unit
            BeatsState.NotStored -> Text("This reading is from before beats were stored, so they can't be drawn or recalculated.", color = HealthColors.captionColor, fontSize = TypeScale.caption)
            is BeatsState.Loaded -> {
                Tachogram(beats.beats, beats.kept)
                Text("${beats.kept.size} of ${beats.beats.size} beats kept by the filter (grey dots were removed).", color = HealthColors.captionColor, fontSize = TypeScale.caption)
                HrvLab(beats.beats, beats.kept)
            }
        }
    }
}

/**
 * Beat intervals over the reading: kept beats as a line, removed beats as grey dots.
 * X = time since the start (0 s, 60 s, 120 s…), Y = interval in ms. Tap or slide to read one beat.
 */
@Composable
fun Tachogram(beats: List<Pair<Int, Int>>, kept: Set<Int>) {
    if (beats.size < 2) return
    val line = HealthColors.teal
    val grey = HealthColors.captionColor
    val selC = HealthColors.titleColor
    val lo0 = beats.minOf { it.second }.toFloat()
    val hi0 = beats.maxOf { it.second }.toFloat().coerceAtLeast(lo0 + 1f)
    val pad = (hi0 - lo0) * 0.08f
    val lo = lo0 - pad; val hi = hi0 + pad
    // Elapsed time at each beat (seconds), from the beat intervals themselves.
    val tSec = remember(beats) { beats.runningFold(0f) { acc, b -> acc + b.second / 1000f }.drop(1) }
    val total = tSec.last().coerceAtLeast(1f)
    val mean = remember(beats, kept) { beats.filter { it.first in kept }.map { it.second }.average().takeIf { !it.isNaN() } }
    var widthPx by remember { mutableIntStateOf(0) }
    val xs = remember(widthPx, tSec) { tSec.map { it / total * widthPx } }
    val sel = rememberScrubIndex(beats)
    val i = sel.intValue
    val labelPx = with(LocalDensity.current) { TypeScale.caption.toPx() * 0.85f }
    val readout = if (i in beats.indices) {
        val (seq, ms) = beats[i]
        listOfNotNull(
            "Beat ${i + 1} · at ${tSec[i].roundToInt()} s",
            "Interval: $ms ms (${(60000f / ms).roundToInt()} bpm)",
            mean?.let { val d = (ms - it).roundToInt(); "${if (d >= 0) "+$d" else "$d"} ms vs this reading's average" },
            if (seq in kept) "Kept by the filter" else "Removed by the filter (likely a missed or extra beat)"
        )
    } else emptyList()
    ScrubbedChart(xs.getOrNull(i), readout) {
        Canvas(Modifier.fillMaxWidth().height(140.dp).onSizeChanged { widthPx = it.width }.scrub({ xs }, { sel.intValue = it })
            .semantics { contentDescription = "Beat intervals from ${lo0.roundToInt()} to ${hi0.roundToInt()} ms over ${total.roundToInt()} seconds" }) {
            fun x(k: Int) = tSec[k] / total * size.width
            fun y(v: Float) = size.height - (v - lo) / (hi - lo) * size.height
            yGrid(niceTicks(lo, hi), ::y, { "${it.roundToInt()} ms" }, labelPx)
            val path = Path()
            var started = false
            var prevSeq = Int.MIN_VALUE
            beats.forEachIndexed { k, (seq, ms) ->
                if (seq in kept) {
                    // A gap in sequence numbers (beat dropped by the sensor) breaks the line, as it breaks RMSSD pairs.
                    if (!started || seq != prevSeq + 1) {
                        path.moveTo(x(k), y(ms.toFloat())); started = true
                        drawCircle(line, 1.5.dp.toPx(), Offset(x(k), y(ms.toFloat())))
                    } else path.lineTo(x(k), y(ms.toFloat()))
                    prevSeq = seq
                } else {
                    drawCircle(grey, 3.dp.toPx(), Offset(x(k), y(ms.toFloat())))
                    started = false
                }
            }
            drawPath(path, line, style = Stroke(1.5.dp.toPx()))
            if (i in beats.indices) {
                drawLine(selC.copy(alpha = 0.6f), Offset(x(i), 0f), Offset(x(i), size.height), 1.5f)
                drawCircle(selC, 4.dp.toPx(), Offset(x(i), y(beats[i].second.toFloat())), style = Stroke(2f))
            }
        }
    }
    // X-axis: elapsed time every 60 s.
    Box(Modifier.fillMaxWidth().height(18.dp)) {
        val ticks = generateSequence(0) { it + 60 }.takeWhile { it <= total }.toList()
        ticks.forEach { t ->
            val frac = t / total
            Text("${t}s", color = HealthColors.captionColor, fontSize = TypeScale.caption,
                modifier = Modifier.fillMaxWidth(frac.coerceAtLeast(0.0001f)).wrapContentWidth(Alignment.End))
        }
    }
}
