package com.pulsehrv.app.mobile.ui.reading

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.HrvSpectrum
import com.pulsehrv.app.RawIbi
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.ui.charts.*
import kotlin.math.roundToInt

/**
 * Frequency view of a reading, drawn from the app's one spectrum calculation (HrvSpectrum: 4 Hz spline,
 * Welch / Hann), so the chart always matches the stored LF/HF and breathing numbers.
 * Shown only for readings of 2 minutes or more with at least 70 % clean beats.
 */
@Composable
fun SpectrumCard(beats: List<Pair<Int, Int>>, kept: Set<Int>) {
    val raw = remember(beats) { beats.map { RawIbi(it.first, it.second) } }
    val good = remember(beats, kept) { raw.filter { it.seq in kept } }
    val seconds = beats.sumOf { it.second } / 1000
    val cleanPct = if (beats.isEmpty()) 0 else good.size * 100 / beats.size
    val ok = seconds >= 120 && cleanPct >= 70
    val res = remember(good, raw) { if (ok) HrvSpectrum.analyze(good, raw) else null }
    val curve = remember(good, raw) { if (ok) HrvSpectrum.curve(good, raw) else null }
    var open by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(12.dp), color = HealthColors.innerSurface, border = BorderStroke(1.dp, HealthColors.cardBorder)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Breathing and balance (frequency view)", color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold, fontSize = TypeScale.body)
            if (res == null || curve == null || res.totalPower <= 0f) {
                Text(
                    "This view needs a reading of at least 2 minutes with 70% clean beats (this one: ${seconds} s, $cleanPct% clean). Take a 3-minute or 300-beat reading sitting still.",
                    color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 20.sp
                )
                return@Column
            }
            val lfNu = (res.lf / res.totalPower * 100).roundToInt()
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOfNotNull(
                    "LF ${res.lf.roundToInt()} ms² · $lfNu nu",
                    "HF ${res.hf.roundToInt()} ms² · ${100 - lfNu} nu",
                ).forEach { Chip2(it) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip2("LF/HF ${"%.2f".format(res.lfHf)}")
                if (res.breathingRate > 0f) Chip2("Breathing ${"%.1f".format(res.breathingRate)}/min")
            }
            SpectrumChart(curve)
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
                Text("What this means", color = HealthColors.teal, fontWeight = FontWeight.SemiBold, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
                Text(if (open) "Hide ▲" else "Show ▼", color = HealthColors.teal, fontSize = TypeScale.caption)
            }
            if (open) Text(
                "The teal HF band follows your breathing; a strong HF peak means the rest-and-repair side is active. " +
                    "The amber LF band mixes both sides and blood-pressure waves, so LF/HF is only a rough hint of balance, " +
                    "especially from a short wrist reading. Slow breathing (about 6 a minute) moves power into LF on purpose; that is fine. " +
                    "For day-to-day decisions, trust RMSSD and the Recovery pillar more than this chart.",
                color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 20.sp
            )
        }
    }
}

@Composable
private fun Chip2(text: String) {
    Text(text, color = HealthColors.titleColor, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(HealthColors.cardBackground).padding(horizontal = 10.dp, vertical = 4.dp))
}

private fun bandName(f: Double) = when {
    f < 0.04 -> "VLF (very slow, not reliable in short readings)"
    f < 0.15 -> "LF (mixed, blood-pressure waves)"
    else -> "HF (breathing, rest-and-repair)"
}

@Composable
private fun SpectrumChart(curve: List<Pair<Double, Double>>) {
    val line = HealthColors.titleColor
    val vlf = HealthColors.captionColor.copy(alpha = 0.18f)
    val lf = HealthColors.moderate.copy(alpha = 0.25f)
    val hf = HealthColors.teal.copy(alpha = 0.25f)
    val selC = HealthColors.titleColor
    val maxP = curve.maxOf { it.second }.coerceAtLeast(1e-6)
    var widthPx by remember { mutableIntStateOf(0) }
    val xs = remember(widthPx, curve) { curve.map { (it.first / 0.40 * widthPx).toFloat() } }
    val sel = rememberScrubIndex(curve)
    val i = sel.intValue
    val labelPx = with(LocalDensity.current) { TypeScale.caption.toPx() * 0.85f }
    val readout = curve.getOrNull(i)?.let { (f, p) ->
        listOf("%.3f Hz".format(f) + " · ${(f * 60).roundToInt()} per minute", "Power ${p.roundToInt()} ms²/Hz", bandName(f))
    } ?: emptyList()
    ScrubbedChart(xs.getOrNull(i), readout) {
        Canvas(Modifier.fillMaxWidth().height(150.dp).onSizeChanged { widthPx = it.width }.scrub({ xs }, { sel.intValue = it })
            .semantics { contentDescription = "Power spectrum from 0 to 0.4 hertz" }) {
            fun x(f: Double) = (f / 0.40 * size.width).toFloat()
            fun y(p: Float) = size.height - p / (maxP.toFloat() * 1.1f) * size.height
            drawRect(vlf, Offset(0f, 0f), Size(x(0.04), size.height))
            drawRect(lf, Offset(x(0.04), 0f), Size(x(0.15) - x(0.04), size.height))
            drawRect(hf, Offset(x(0.15), 0f), Size(x(0.40) - x(0.15), size.height))
            yGrid(niceTicks(0f, maxP.toFloat()), ::y, { "${it.roundToInt()}" }, labelPx)
            val path = Path()
            curve.forEachIndexed { k, (f, p) -> if (k == 0) path.moveTo(x(f), y(p.toFloat())) else path.lineTo(x(f), y(p.toFloat())) }
            drawPath(path, line, style = Stroke(2.dp.toPx()))
            curve.getOrNull(i)?.let { (f, _) -> drawLine(selC.copy(alpha = 0.6f), Offset(x(f), 0f), Offset(x(f), size.height), 1.5f) }
        }
    }
    Row(Modifier.fillMaxWidth()) {
        listOf("0 Hz", "VLF | LF 0.04", "LF | HF 0.15", "0.40 Hz").forEachIndexed { k, t ->
            Text(t, color = HealthColors.captionColor, fontSize = TypeScale.caption, modifier = Modifier.weight(1f),
                textAlign = when (k) { 0 -> TextAlign.Start; 3 -> TextAlign.End; else -> TextAlign.Center })
        }
    }
    Text("Y: power (ms²/Hz). Grey VLF, amber LF, teal HF.", color = HealthColors.captionColor, fontSize = TypeScale.caption)
}
