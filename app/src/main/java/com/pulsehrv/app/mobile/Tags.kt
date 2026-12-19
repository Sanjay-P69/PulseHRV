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

/** What each of the user's tags does to HRV, from tagged readings against untagged ones. */
@Composable
fun TagEffects(sessions: List<MeasurementSession>) {
    val effects = remember(sessions) { ReadingTags.effects(sessions) }
    if (effects.isEmpty()) {
        Text("Tag readings (coffee, alcohol, stress…) when you start one or on the reading's page. After 3 tagged and 3 untagged readings for a tag, its effect shows here.",
            color = HealthColors.subtitleColor, fontSize = TypeScale.body)
        return
    }
    effects.take(6).forEach { e ->
        Row(Modifier.padding(vertical = 4.dp)) {
            Text(e.tag.replaceFirstChar { it.uppercase() } + " (${e.tagged} readings)", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
            Text(if (e.pct >= 0) "raises ${e.pct}%" else "lowers ${abs(e.pct)}%", color = if (e.pct >= 0) HealthColors.optimal else HealthColors.moderate, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
        }
    }
    Text("Compares tagged readings with untagged ones. It shows a pattern, not proof of a cause.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
}
