package com.pulsehrv.app.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

/** Reading tags and what they do to RMSSD. */
object ReadingTags {
    val presets = listOf(
        "breakfast", "lunch", "dinner", "nap", "sleep", "pranayam",
        "coffee", "alcohol", "stress", "meditation", "exercise", "poor sleep"
    )

    fun join(tags: Collection<String>): String = tags.map { it.trim().lowercase().replace(",", " ") }.filter { it.isNotEmpty() }.distinct().joinToString(",")

    data class Effect(val tag: String, val pct: Int, val tagged: Int)

    /**
     * For each tag with at least [minEach] clean tagged readings (and as many untagged ones),
     * the median RMSSD of tagged readings against untagged ones, in percent. Biggest effects first.
     */
    fun effects(sessions: List<MeasurementSession>, minEach: Int = 3): List<Effect> {
        val clean = sessions.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }
        fun med(l: List<Float>) = l.sorted().let { it[it.size / 2] }
        return clean.flatMap { it.tagList }.distinct().mapNotNull { tag ->
            val (with, without) = clean.partition { tag in it.tagList }
            if (with.size < minEach || without.size < minEach) return@mapNotNull null
            val base = med(without.map { it.rmssdStandard })
            if (base <= 0f) return@mapNotNull null
            Effect(tag, ((med(with.map { it.rmssdStandard }) - base) / base * 100).roundToInt(), with.size)
        }.sortedByDescending { abs(it.pct) }
    }
}

/** Tag chips (presets + custom). A tick marks selected chips, so the state does not rely on colour. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagPicker(selected: Set<String>, onChange: (Set<String>) -> Unit) {
    var custom by remember { mutableStateOf("") }
    val all = (ReadingTags.presets + selected).distinct()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            all.forEach { t ->
                val sel = t in selected
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(if (sel) HealthColors.teal else HealthColors.innerSurface)
                        .clickable { onChange(if (sel) selected - t else selected + t) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text((if (sel) "✓ " else "") + t, color = if (sel) HealthColors.onAccent else HealthColors.subtitleColor,
                        fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = custom, onValueChange = { custom = it.take(24) }, singleLine = true,
                placeholder = { Text("Custom tag") }, modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    val t = custom.trim().lowercase(); if (t.isNotEmpty()) onChange(selected + t); custom = ""
                })
            )
            TextButton(onClick = {
                val t = custom.trim().lowercase(); if (t.isNotEmpty()) onChange(selected + t); custom = ""
            }) { Text("Add", color = HealthColors.teal) }
        }
    }
}

/** "What raises / lowers your HRV", once tags have enough readings. */
@Composable
fun TagEffectsCard(sessions: List<MeasurementSession>) {
    val effects = remember(sessions) { ReadingTags.effects(sessions) }
    Surface(shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground,
        border = androidx.compose.foundation.BorderStroke(1.dp, HealthColors.cardBorder), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("What raises or lowers your HRV", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            if (effects.isEmpty()) {
                Text("Tag readings (coffee, alcohol, stress…) when you start one or from Read more. After 3 tagged and 3 untagged readings for a tag, its effect shows here.",
                    color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            } else {
                effects.take(6).forEach { e ->
                    val up = e.pct >= 0
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (up) "▲" else "▼", color = if (up) HealthColors.optimal else HealthColors.strained, fontSize = TypeScale.body)
                        Spacer(Modifier.width(8.dp))
                        Text("${e.tag}: RMSSD ${if (up) "+" else "−"}${abs(e.pct)}% (${if (up) "raises" else "lowers"}, ${e.tagged} readings)",
                            color = HealthColors.bodyColor, fontSize = TypeScale.body)
                    }
                }
                Text("Compared with your untagged readings. A pattern, not proof of cause.", color = HealthColors.captionColor, fontSize = TypeScale.caption)
            }
        }
    }
}
