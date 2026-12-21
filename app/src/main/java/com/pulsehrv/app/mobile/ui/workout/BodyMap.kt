package com.pulsehrv.app.mobile.ui.workout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale

/** Box (x, y, width, height) on a 100 × 220 figure, mirrored for the other side when [pair]. */
internal class Part(val muscle: String?, val x: Float, val y: Float, val w: Float, val h: Float, val pair: Boolean = true, val round: Float = 6f)

// A simple standing figure, front and back. Parts without a muscle are drawn in the plain body colour.
internal val common = listOf(Part(null, 40f, 2f, 20f, 24f, pair = false, round = 10f), Part(null, 44f, 26f, 12f, 8f, pair = false, round = 3f),
    Part(null, 12f, 82f, 10f, 34f, round = 5f), Part(null, 30f, 194f, 14f, 10f, round = 5f))
internal val bodyFront = common + listOf(
    Part("Shoulders", 18f, 36f, 14f, 14f, round = 7f), Part("Chest", 33f, 38f, 16f, 18f), Part("Front of arms", 14f, 52f, 11f, 28f, round = 5f),
    Part("Abs", 41f, 58f, 18f, 40f, pair = false), Part("Side waist", 33f, 60f, 7f, 34f, round = 3f), Part(null, 33f, 98f, 34f, 12f, pair = false),
    Part("Front thighs", 32f, 112f, 16f, 44f, round = 7f), Part("Shins", 33f, 158f, 13f, 34f, round = 6f))
internal val bodyBack = common + listOf(
    Part("Shoulders", 18f, 36f, 14f, 14f, round = 7f), Part("Upper back", 33f, 36f, 34f, 16f, pair = false), Part("Back", 33f, 53f, 16f, 22f),
    Part("Back of arms", 14f, 52f, 11f, 28f, round = 5f), Part("Lower back", 37f, 76f, 26f, 18f, pair = false),
    Part("Glutes", 33f, 95f, 16f, 18f, round = 8f), Part("Hamstrings", 32f, 115f, 16f, 41f, round = 7f), Part("Calves", 33f, 158f, 13f, 34f, round = 6f))

/** Front and back figure, each muscle shaded by its level 1..5 (darker = worked harder). */
@Composable
fun BodyMap(levels: Map<String, Int>, modifier: Modifier = Modifier, figureWidth: androidx.compose.ui.unit.Dp = 110.dp, labels: Boolean = true) {
    val body = HealthColors.track
    val words = levels.entries.sortedByDescending { it.value }.joinToString { "${it.key} ${it.value} of 5" }
    Row(modifier.semantics { contentDescription = "Muscles worked: $words" }, horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf("Front" to bodyFront, "Back" to bodyBack).forEach { (label, parts) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.width(figureWidth).height(figureWidth * 2.2f)) { figure(parts, levels, body) }
                if (labels) Text(label, color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            }
        }
    }
}

private fun DrawScope.figure(parts: List<Part>, levels: Map<String, Int>, body: Color) {
    val k = size.width / 100f
    for (p in parts) {
        val c = p.muscle?.let { levels[it] }?.let { HealthColors.muscle(it.coerceIn(1, 5)) } ?: body
        val xs = if (p.pair) listOf(p.x, 100f - p.x - p.w) else listOf(p.x)
        xs.forEach { x -> drawRoundRect(c, Offset(x * k, p.y * k), Size(p.w * k, p.h * k), CornerRadius(p.round * k)) }
    }
}
