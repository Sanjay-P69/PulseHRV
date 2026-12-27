package com.pulsehrv.app.mobile.ui.today

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.Alignment
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.data.DayEntry

/**
 * Two one-tap answers for the day's record. Each question goes once answered; what is left is a small line with
 * the faces, and a tap on them opens both again to correct them.
 */
@Composable
internal fun DayCheckCard(entry: DayEntry, onFeel: (Int?) -> Unit, onEffort: (Int?) -> Unit) {
    var editing by remember(entry.date) { mutableStateOf(false) }
    val done = entry.feel != null && entry.effort != null
    Surface(Modifier.padding(horizontal = Space.l, vertical = Space.s).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = if (done && !editing) 4.dp else 20.dp)) {
            if (editing || entry.feel == null) {
                Question("How did you feel this morning?")
                Choices(listOf("\uD83D\uDE14 Low" to 1, "\uD83D\uDE10 Okay" to 2, "\uD83D\uDE0A Good" to 3), entry.feel, onFeel)
            }
            if (editing || entry.effort == null) {
                Question("How hard was today's exercise?", Modifier.padding(top = if (editing || entry.feel == null) Space.m else 0.dp))
                Choices((1..5).map { "$it" to it }, entry.effort, onEffort)
                Choices(listOf("Rest day" to 0), entry.effort, onEffort)
                Text("1 very easy, 5 very hard. Rate it the same day.", color = HealthColors.subtitleColor, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
            }
            // What was answered stays as faces only; a tap opens the questions again to put a wrong tap right.
            val faces = listOfNotNull(
                entry.feel?.let { listOf("\uD83D\uDE14", "\uD83D\uDE10", "\uD83D\uDE0A").getOrNull(it - 1) },
                entry.effort?.let { if (it == 0) "\uD83D\uDECC" else "\uD83C\uDFC3 $it" })
            val words = listOfNotNull(
                entry.feel?.let { listOf("low", "okay", "good").getOrNull(it - 1)?.let { w -> "Felt $w" } },
                entry.effort?.let { if (it == 0) "rest day" else "exercise $it of 5" }).joinToString(", ")
            if (editing) TextButton(onClick = { editing = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Close", color = HealthColors.teal, fontSize = TypeScale.body) }
            else if (faces.isNotEmpty()) Box(Modifier.fillMaxWidth().clickable(onClickLabel = "Change today's answers") { editing = true }.heightIn(min = 48.dp)
                .clearAndSetSemantics { contentDescription = "$words. Tap to change." }, contentAlignment = Alignment.CenterStart) {
                Text(faces.joinToString("    "), color = HealthColors.titleColor, fontSize = 24.sp)
            }
        }
    }
}

@Composable
private fun Question(text: String, modifier: Modifier = Modifier) =
    Text(text, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = modifier)

/** A row of equal buttons; tapping the chosen one again clears it. */
@Composable
private fun Choices(labels: List<Pair<String, Int>>, chosen: Int?, onChoose: (Int?) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEach { (label, value) ->
            val on = chosen == value
            val m = Modifier.weight(1f).heightIn(min = 48.dp).semantics { selected = on }
            val click = { onChoose(if (on) null else value) }
            if (on) Button(click, m, contentPadding = PaddingValues(2.dp)) { Text(label, fontSize = TypeScale.body, maxLines = 1) }
            else OutlinedButton(click, m, contentPadding = PaddingValues(2.dp)) { Text(label, color = HealthColors.titleColor, fontSize = TypeScale.body, maxLines = 1) }
        }
    }
}
