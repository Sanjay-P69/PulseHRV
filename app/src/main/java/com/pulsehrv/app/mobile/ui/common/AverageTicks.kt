package com.pulsehrv.app.mobile.ui.common

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space

/** The averages' line styles, the same in Settings, the key and on the graphs. */
internal class Average(val name: String, val short: String, val color: @Composable () -> Color, val dash: List<Float>)
internal val averages = listOf(
    Average("3 days", "3d", { HealthColors.moderate }, listOf(12f, 4f, 3f, 4f)),
    Average("7 days", "7d", { HealthColors.zones[0] }, listOf(8f, 5f)),
    Average("30 days", "30d", { HealthColors.subtitleColor }, listOf(2f, 4f))
)

private const val PREFS = "graph_lines"
/** The one choice of earlier versions; both places start from it. */
private const val OLD = "shown"
private val chosen = mutableStateMapOf<Boolean, Set<String>>()

/** True under History, which keeps its own choice of lines. */
internal val LocalHistoryLines = compositionLocalOf { false }

/** The average lines switched on in Settings. Only the week until the user chooses. */
@Composable
internal fun shownAverages(history: Boolean = LocalHistoryLines.current): Set<String> {
    val context = LocalContext.current
    chosen[history]?.let { return it }
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    return (prefs.getStringSet(if (history) "history" else "today", null) ?: prefs.getStringSet(OLD, null))?.toSet() ?: setOf("7d")
}

internal fun reloadAverages() = chosen.clear()

internal fun saveAverages(context: Context, history: Boolean, next: Set<String>) {
    chosen[history] = next
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(if (history) "history" else "today", next).apply()
}

@Composable
internal fun LineSample(a: Average) {
    val color = a.color()
    Canvas(Modifier.width(28.dp).height(8.dp)) {
        drawLine(color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(a.dash.map { it.dp.toPx() }.toFloatArray()))
    }
}

/** What each line drawn on a graph is, with its figure. [values]: 3, 7 and 30 days; null where there is none. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AverageLegend(values: List<String?>, modifier: Modifier = Modifier) {
    val shown = shownAverages()
    if (shown.isEmpty()) return
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        averages.forEachIndexed { i, a ->
            if (a.short !in shown) return@forEachIndexed
            Row(Modifier.clearAndSetSemantics { contentDescription = "${a.name} average ${values.getOrNull(i) ?: "none"}" }, verticalAlignment = Alignment.CenterVertically) {
                LineSample(a)
                Text("${a.short} ${values.getOrNull(i) ?: "–"}", color = HealthColors.titleColor, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}
