package com.pulsehrv.app.mobile.ui.common

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space

/** The averages' line styles, the same in the ticks, the key and on the graphs. */
internal class Average(val name: String, val short: String, val color: @Composable () -> Color, val dash: List<Float>)
internal val averages = listOf(
    Average("3 days", "3d", { HealthColors.moderate }, listOf(12f, 4f, 3f, 4f)),
    Average("7 days", "7d", { HealthColors.zones[0] }, listOf(8f, 5f)),
    Average("30 days", "30d", { HealthColors.subtitleColor }, listOf(2f, 4f))
)

private const val PREFS = "graph_lines"
private const val KEY = "shown"
private var chosen by mutableStateOf<Set<String>?>(null)

/** The average lines ticked by the user, one choice for every graph. Only the week until they choose. */
@Composable
internal fun shownAverages(): Set<String> {
    val context = LocalContext.current
    return chosen ?: context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY, null)?.toSet() ?: setOf("7d")
}

/** A tick box for each average, with its figure. [values]: 3, 7 and 30 days; null where there is none. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AverageTicks(values: List<String?>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val shown = shownAverages()
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        averages.forEachIndexed { i, a ->
            val on = a.short in shown
            val color = a.color()
            Row(
                Modifier.weight(1f)
                    .border(1.dp, HealthColors.divider, RoundedCornerShape(12.dp))
                    .toggleable(value = on, role = Role.Checkbox) { now ->
                        val next = if (now) shown + a.short else shown - a.short
                        chosen = next
                        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(KEY, next).apply()
                    }
                    .heightIn(min = 48.dp).padding(horizontal = Space.s),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(on, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = HealthColors.teal, checkmarkColor = HealthColors.onAccent))
                Column(Modifier.padding(start = Space.s)) {
                    Text("${a.short} ${values.getOrNull(i) ?: "–"}", color = HealthColors.titleColor, fontSize = 14.sp, lineHeight = 17.sp, modifier = Modifier.clearAndSetSemantics { contentDescription = "${a.name} average ${values.getOrNull(i) ?: "none"}" })
                    Canvas(Modifier.width(28.dp).height(6.dp)) {
                        drawLine(color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(a.dash.map { it.dp.toPx() }.toFloatArray()))
                    }
                }
            }
        }
    }
}
