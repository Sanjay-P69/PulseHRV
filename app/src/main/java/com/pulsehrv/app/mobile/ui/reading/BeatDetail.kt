package com.pulsehrv.app.mobile.ui.reading

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.pulsehrv.app.mobile.*

/**
 * Read more: the reading's real beat-to-beat intervals (tachogram) and a button to recalculate it
 * with the current Beat filter setting. Readings taken before beats were stored show a short note.
 */
@Composable
fun BeatDetailSection(session: MeasurementSession) {
    val context = LocalContext.current
    var ibis by remember(session.id) { mutableStateOf<SessionIbiEntity?>(null) }
    var loaded by remember(session.id) { mutableStateOf(false) }
    LaunchedEffect(session.id) {
        ibis = MeasurementHistoryRepository.loadIbis(session.id); loaded = true
        // A reading that just arrived may have its beats written a moment later: look again briefly.
        var tries = 0
        while (ibis == null && tries < 10 && System.currentTimeMillis() - session.timestamp < 5 * 60_000L) {
            kotlinx.coroutines.delay(1000L); tries++
            ibis = MeasurementHistoryRepository.loadIbis(session.id)
        }
    }
    var preview by remember(session.id) { mutableStateOf<MeasurementSession?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Beat-to-beat intervals", color = HealthColors.titleColor, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        val data = ibis
        if (!loaded) return@Column
        if (data == null) {
            Text("Beat intervals are stored for readings taken after this update, so this one can't be drawn or recalculated.",
                color = HealthColors.captionColor, fontSize = 13.sp)
            return@Column
        }
        val (tol, cap) = remember(data) { ReadingRecalc.currentSetting(context) }
        val raw = remember(data) { ReadingRecalc.parse(data.raw) }
        val kept = remember(data, tol) { ReadingRecalc.filter(data, tol).cleaned.map { it.seq }.toSet() }
        Tachogram(raw.map { it.seq to it.ibiMs }, kept)
        Text("${kept.size} of ${raw.size} beats kept by the filter (grey dots were removed).",
            color = HealthColors.captionColor, fontSize = 12.sp)
        val p = preview
        if (p == null) {
            OutlinedButton(onClick = { preview = ReadingRecalc.recalc(session, data, tol, cap) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Recalculate with current filter (${(tol * 100).roundToInt()}%, cap ${if (cap == Double.MAX_VALUE) "off" else "${cap.roundToInt()} ms"})",
                    color = HealthColors.teal)
            }
        } else {
            Text(
                "RMSSD ${session.rmssdStandard.roundToInt()} → ${p.rmssdStandard.roundToInt()} ms · SDNN ${session.sdnnStandard.roundToInt()} → ${p.sdnnStandard.roundToInt()} ms · " +
                    "pNN50 ${session.pnn50Standard.roundToInt()} → ${p.pnn50Standard.roundToInt()}% · Energy ${session.energyWelltory} → ${p.energyWelltory}",
                color = HealthColors.bodyColor, fontSize = 14.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { MeasurementHistoryRepository.applyRecalc(session.id, p); preview = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Save new values")
                }
                TextButton(onClick = { preview = null }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            }
        }
    }
}

/** Beat intervals over the reading: kept beats as a line, removed beats as grey dots. */
@Composable
fun Tachogram(beats: List<Pair<Int, Int>>, kept: Set<Int>) {
    if (beats.size < 2) return
    val line = HealthColors.teal
    val grey = HealthColors.captionColor
    val lo = beats.minOf { it.second }.toFloat()
    val hi = beats.maxOf { it.second }.toFloat().coerceAtLeast(lo + 1f)
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val n = beats.size
        fun x(i: Int) = i * size.width / (n - 1)
        fun y(v: Int) = size.height - (v - lo) / (hi - lo) * size.height
        val path = Path()
        var started = false
        var prevSeq = Int.MIN_VALUE
        beats.forEachIndexed { i, (seq, ms) ->
            if (seq in kept) {
                // A gap in sequence numbers (beat dropped by the sensor) breaks the line, as it breaks RMSSD pairs.
                if (!started || seq != prevSeq + 1) {
                    path.moveTo(x(i), y(ms)); started = true
                    drawCircle(line, 1.5.dp.toPx(), Offset(x(i), y(ms)))
                } else path.lineTo(x(i), y(ms))
                prevSeq = seq
            } else {
                drawCircle(grey, 3.dp.toPx(), Offset(x(i), y(ms)))
                started = false
            }
        }
        drawPath(path, line, style = Stroke(1.5.dp.toPx()))
    }
    Text("${lo.roundToInt()}–${hi.roundToInt()} ms between beats", color = HealthColors.captionColor, fontSize = 12.sp)
}
