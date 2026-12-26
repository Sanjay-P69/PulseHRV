package com.pulsehrv.app.mobile.ui.today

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
import com.pulsehrv.app.mobile.insights.ExerciseQuestion

/** Face and word together: he asked for the faces back (26 Dec 2026), and a screen reader and older eyes need the word. */
private val feels = listOf("\uD83D\uDE14" to "Low", "\uD83D\uDE10" to "Okay", "\uD83D\uDE0A" to "Good")
private val efforts = listOf("Very easy", "Easy", "Medium", "Hard", "Very hard")

/**
 * Two one-tap answers for the day's record. Each question goes once answered; a tap on the
 * answer opens it again. The exercise one is there only as [ExerciseQuestion] says.
 */
@Composable
internal fun DayCheckCard(entry: DayEntry, exercise: ExerciseQuestion.Show, onFeel: (Int?) -> Unit, onEffort: (Int?) -> Unit,
                          /** Held by Today, which keeps the card where it is while an answer is being corrected. */ editing: Boolean = false, onEditing: (Boolean) -> Unit = {}) {
    val rated = exercise == ExerciseQuestion.Show.ANSWER
    val askFeel = editing || entry.feel == null
    val askEffort = exercise == ExerciseQuestion.Show.QUESTION || editing && rated
    Surface(Modifier.padding(horizontal = Space.l, vertical = Space.s).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = if (askFeel || askEffort) 20.dp else 8.dp)) {
            if (askFeel) {
                Question("How did you feel this morning?")
                Choices(feels.mapIndexed { i, (face, w) -> "$face $w" to i + 1 }, entry.feel, onFeel)
            }
            if (askEffort) {
                Question("How hard was today's exercise?", Modifier.padding(top = if (askFeel) Space.m else 0.dp))
                Choices(efforts.take(3).mapIndexed { i, w -> w to i + 1 }, entry.effort, onEffort)
                Choices(efforts.drop(3).mapIndexed { i, w -> w to i + 4 }, entry.effort, onEffort)
            }
            val answers = listOfNotNull(
                entry.feel?.let { feels.getOrNull(it - 1) }?.let { (face, w) -> "$face  This morning you felt ${w.lowercase()}" },
                entry.effort?.takeIf { rated }?.let { n -> efforts.getOrNull(n - 1)?.let { "Today's exercise: $n of 5, ${it.lowercase()}" } })
            if (editing) TextButton(onClick = { onEditing(false) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Close", color = HealthColors.teal, fontSize = TypeScale.body) }
            else if (answers.isNotEmpty()) Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Change today's answers") { onEditing(true) }.heightIn(min = 48.dp), verticalArrangement = Arrangement.Center) {
                answers.forEach { Text(it, color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 23.sp) }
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
