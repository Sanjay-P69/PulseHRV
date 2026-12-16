package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.BreathTimeline
import com.pulsehrv.app.mobile.pranayama.PranayamaRecommender
import com.pulsehrv.app.mobile.pranayama.RecommendInput
import com.pulsehrv.app.mobile.pranayama.SessionConfig
import java.util.Calendar

/** Feed card: the breathing practice that fits now, its shape, and the top 3 mudras. */
@Composable
fun PranayamaFeedCard(
    sessions: List<MeasurementSession>,
    onStart: (practiceId: String) -> Unit,
    onBrowse: () -> Unit
) {
    val rec = remember(sessions) {
        val now = System.currentTimeMillis()
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        PranayamaRecommender.recommend(RecommendInput.from(sessions, now, hour))
    }
    val p = rec.practice
    val config = SessionConfig(p)
    val first = remember(p.id) { BreathTimeline.build(config.copy(cycles = 1)).firstOrNull()?.cycleSec ?: emptyList() }
    val total = remember(p.id) { BreathTimeline.totalSec(config) }

    Surface(shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground, border = BorderStroke(1.dp, HealthColors.cardBorder),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            Text("Breathing for you now", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            Text(p.name, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            Text("${p.subtitle}. ${rec.reason}.", color = HealthColors.bodyColor, fontSize = TypeScale.body)
            Text("${config.cycles} cycles · ${BreathTimeline.durationText(total)}" +
                if (p.isMultiStage) " · ${p.stages.size} stages" else " · Ratio ${BreathTimeline.ratioText(first)}",
                color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            if (!p.isMultiStage) {
                BreathShape(first, Modifier.fillMaxWidth().height(72.dp))
                PhaseValues(first)
            }
            Text("Suggested mudras (out of 30)", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
            rec.mudras.forEachIndexed { i, m ->
                Surface(shape = RoundedCornerShape(12.dp), color = HealthColors.innerSurface, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = Space.m, vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = CircleShape, color = if (i == 0) HealthColors.teal else HealthColors.cardBorder, modifier = Modifier.size(24.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("${i + 1}", color = if (i == 0) HealthColors.onAccent else HealthColors.titleColor, fontSize = TypeScale.caption, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.width(Space.s))
                        MudraIcon(m, HealthColors.bodyColor, size = 28.dp)
                        Spacer(Modifier.width(Space.s))
                        Column {
                            Text(m.name, color = HealthColors.titleColor, fontSize = TypeScale.body)
                            Text(m.focus, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, maxLines = 1)
                        }
                    }
                }
            }
            Button(onClick = { onStart(p.id) }, modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = HealthColors.teal, contentColor = HealthColors.onAccent)) {
                Icon(Icons.Filled.PlayArrow, null)
                Spacer(Modifier.width(Space.s))
                Text("Start session", fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            }
            TextButton(onClick = onBrowse, modifier = Modifier.fillMaxWidth()) {
                Text("Customise or browse all 24", fontSize = TypeScale.body)
                Spacer(Modifier.width(Space.xs))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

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
