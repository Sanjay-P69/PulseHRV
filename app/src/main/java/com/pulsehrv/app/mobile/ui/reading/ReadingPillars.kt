package com.pulsehrv.app.mobile.ui.reading

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.ReadingScores
import kotlin.math.roundToInt

/**
 * The three pillars at the top of a reading: Recovery (RMSSD vs your normal), Stress load and
 * Rest/alert balance. Each shows one number, one plain word and a 7-reading sparkline with
 * the normal band shaded, so a number never appears without its recent history.
 */
@Composable
fun ReadingPillars(s: MeasurementSession, b: ReadingInsights.Baseline, history: List<MeasurementSession>) {
    val recent = remember(s.id, history) {
        history.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f && it.timestamp <= s.timestamp }
            .sortedBy { it.timestamp }.takeLast(7)
            .let { if (it.none { r -> r.id == s.id }) (it + s).takeLast(7) else it }
    }
    val pct = ReadingInsights.pct(s.rmssdStandard, b.rmssd)
    val rest = ReadingScores.restSharePct(s.rmssdStandard, s.heartRateAvg.toFloat(), s.baevskySi, b.rmssd, b.hr, b.si)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pillar(
            "Recovery", "${s.rmssdStandard.roundToInt()} ms",
            // Same reference as the "your normal" band below when it exists, so the two never disagree.
            b.normal?.rmssd?.let { r ->
                when (r.place(s.rmssdStandard)) {
                    com.pulsehrv.app.mobile.PersonalNormal.Place.BELOW -> "Below normal"
                    com.pulsehrv.app.mobile.PersonalNormal.Place.WITHIN -> "Normal"
                    com.pulsehrv.app.mobile.PersonalNormal.Place.ABOVE -> "Above normal"
                }
            } ?: (if (pct >= 0) "↑ $pct%" else "↓ ${-pct}%"),
            if (b.normal?.rmssd?.place(s.rmssdStandard) == com.pulsehrv.app.mobile.PersonalNormal.Place.BELOW || (b.normal == null && pct < -10))
                HealthColors.moderate else HealthColors.optimal,
            recent.map { it.rmssdStandard }, b.rmssd, Modifier.weight(1f)
        )
        Pillar(
            "Stress", "${s.stressBaevsky}%",
            when { s.stressBaevsky >= 65 -> "High"; s.stressBaevsky >= 45 -> "Raised"; else -> "Low" },
            if (s.stressBaevsky >= 65) HealthColors.strained else if (s.stressBaevsky >= 45) HealthColors.moderate else HealthColors.optimal,
            recent.map { it.stressBaevsky.toFloat() }, b.stress, Modifier.weight(1f)
        )
        Pillar(
            "Balance", rest?.let { "$it% rest" } ?: "–",
            rest?.let { if (it >= 60) "Rest side" else if (it <= 40) "Alert side" else "Even" } ?: "needs your normal",
            HealthColors.teal,
            recent.mapNotNull { r -> ReadingScores.restSharePct(r.rmssdStandard, r.heartRateAvg.toFloat(), r.baevskySi, b.rmssd, b.hr, b.si)?.toFloat() },
            50f, Modifier.weight(1f)
        )
    }
}

@Composable
private fun Pillar(label: String, value: String, word: String, wordColor: Color, spark: List<Float>, normal: Float, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(HealthColors.innerSurface).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, color = HealthColors.captionColor, fontSize = TypeScale.caption, maxLines = 1)
        Text(value, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(word, color = wordColor, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Sparkline(spark, normal, "$label, last ${spark.size} readings")
    }
}

/** Last readings as a small line; the shaded strip is ±15 % around your normal. The last dot is this reading. */
@Composable
internal fun Sparkline(values: List<Float>, normal: Float, description: String) {
    if (values.size < 2) { Spacer(Modifier.height(24.dp)); return }
    val line = HealthColors.teal
    val band = HealthColors.optimal.copy(alpha = 0.16f)
    val all = values + if (normal > 0f) listOf(normal * 1.15f, normal * 0.85f) else emptyList()
    val lo = all.min(); val hi = all.max()
    com.pulsehrv.app.mobile.ui.charts.TapToReadChart(
        key = values,
        points = { sz ->
            values.mapIndexed { i, v ->
                Offset(i * sz.width / (values.size - 1), sz.height - (v - lo) / (hi - lo).coerceAtLeast(0.001f) * sz.height)
            }
        },
        lines = { i -> listOf(com.pulsehrv.app.mobile.ui.charts.fmtValue(values[i])) }
    ) {
    Canvas(Modifier.fillMaxWidth().height(24.dp).semantics { contentDescription = description }) {
        fun x(i: Int) = i * size.width / (values.size - 1)
        fun y(v: Float) = size.height - (v - lo) / (hi - lo).coerceAtLeast(0.001f) * size.height
        if (normal > 0f) drawRect(band, Offset(0f, y(normal * 1.15f)), Size(size.width, y(normal * 0.85f) - y(normal * 1.15f)))
        for (i in 1 until values.size) drawLine(line, Offset(x(i - 1), y(values[i - 1])), Offset(x(i), y(values[i])), 3f)
        drawCircle(line, 5f, Offset(x(values.size - 1), y(values.last())))
    }
    }
}
