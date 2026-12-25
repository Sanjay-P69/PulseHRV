package com.pulsehrv.app.mobile.ui.today

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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

/** Two one-tap answers for the day's record. Tapping the chosen one again clears it. */
@Composable
internal fun DayCheckCard(entry: DayEntry, onFeel: (Int?) -> Unit, onEffort: (Int?) -> Unit) {
    Surface(Modifier.padding(horizontal = Space.l, vertical = Space.s).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground) {
        Column(Modifier.padding(20.dp)) {
            Text("How did you feel this morning?", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
            Choices(listOf("Low", "Okay", "Good"), entry.feel, onFeel)
            Text("How hard was today's exercise?", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = Space.m))
            Choices(listOf("1", "2", "3", "4", "5"), entry.effort, onEffort)
            Text("1 very easy, 5 very hard. Rate it the same day; leave it empty on a rest day.", color = HealthColors.subtitleColor, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** A row of equal buttons; values count from 1. */
@Composable
private fun Choices(labels: List<String>, chosen: Int?, onChoose: (Int?) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed { i, label ->
            val on = chosen == i + 1
            val m = Modifier.weight(1f).heightIn(min = 48.dp).semantics { selected = on }
            val click = { onChoose(if (on) null else i + 1) }
            if (on) Button(click, m, contentPadding = PaddingValues(4.dp)) { Text(label, fontSize = TypeScale.body) }
            else OutlinedButton(click, m, contentPadding = PaddingValues(4.dp)) { Text(label, color = HealthColors.titleColor, fontSize = TypeScale.body) }
        }
    }
}
