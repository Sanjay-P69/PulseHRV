package com.pulsehrv.app.mobile.ui.workout

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.StrapWorkout
import com.pulsehrv.app.mobile.ui.common.StrapStamp
import com.pulsehrv.app.mobile.ui.common.WatchBeside

/** The chest strap's account of the workout: the whole, then warm-up, main workout and stretching apart. */
@Composable
internal fun StrapCardContent(s: StrapWorkout) {
    StrapStamp("Strap · recorded ${s.heardMin} of ${s.totalMin} min")
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(Modifier.fillMaxWidth().padding(top = Space.m).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(Space.l)) {
        listOf("Average" to s.average, "Highest" to s.highest, "Lowest" to s.lowest).forEach { (name, v) ->
            Column {
                Text(name, color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                Text("$v bpm", color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    if (s.watchAverage != null) WatchBeside("Watch: average ${s.watchAverage}, highest ${s.watchHighest} bpm", Modifier.padding(top = Space.xs))
    s.parts.forEach { p ->
        Column(Modifier.fillMaxWidth().padding(top = Space.m).semantics(mergeDescendants = true) {}) {
            Text(p.name, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
            Text(
                if (p.average == null) "${p.minutes} min · the strap heard none of it"
                else "${p.minutes} min · average ${p.average} · highest ${p.highest} bpm" + if (p.heardMin < p.minutes) " · strap heard ${p.heardMin} min" else "",
                color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 22.sp
            )
        }
    }
    s.recovery?.let {
        Text(StrapWorkout.recoveryWords(it), color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(top = Space.m))
    }
}
