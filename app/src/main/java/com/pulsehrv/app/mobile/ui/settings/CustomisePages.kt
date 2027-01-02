package com.pulsehrv.app.mobile.ui.settings

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.TodayCustom
import com.pulsehrv.app.mobile.insights.TodayLayout
import com.pulsehrv.app.mobile.ui.common.*

internal fun boxName(b: TodayLayout.Box) = when (b) {
    TodayLayout.Box.LATEST -> "Latest reading"
    TodayLayout.Box.EXERCISE -> "Exercise"
    TodayLayout.Box.RECOVERY -> "Recovery and sleep"
    TodayLayout.Box.MORNINGS -> "Last 7 mornings"
    TodayLayout.Box.PROGRESS -> "Progress of the day"
    TodayLayout.Box.HEART -> "Heart, today"
    TodayLayout.Box.READINGS -> "Today's readings"
    TodayLayout.Box.BREATHING -> "Breathing"
    TodayLayout.Box.FITNESS -> "Fitness"
}

/** Which cards Today shows at each time: drag the handle to reorder; open, closed or hidden. */
@Composable
internal fun CustomiseTodayPage(/** Scrolls the page by this many pixels and says how far it went. */ scrollBy: (Float) -> Float = { 0f }) = Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
    val context = LocalContext.current
    // Opens on the time it is now, so that a change is seen on Today at once.
    var slot by rememberSaveable { mutableStateOf(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY).let { h -> TodayCustom.slot(TodayLayout.page(h, false), h) }) }
    val window = androidx.compose.ui.platform.LocalView.current
    val scroll by rememberUpdatedState(scrollBy)
    val rows = todayRows(context, slot)
    Text("Hold the three lines and drag a card up or down. Kept until you change it.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
    TodayCustom.Slot.entries.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            pair.forEach { s -> Choice(s.label, s == slot, Modifier.weight(1f)) { slot = s } }
        }
    }
    Surface(color = HealthColors.cardBackground, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Text("Latest reading is always on top", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(Space.l))
    }
    key(slot) {
        // While a finger drags, [held] is the card and [shift] how far it is from its own place.
        var held by remember { mutableStateOf<TodayLayout.Box?>(null) }
        var shift by remember { mutableFloatStateOf(0f) }
        val heights = remember { mutableStateMapOf<TodayLayout.Box, Int>() }
        val gap = with(androidx.compose.ui.platform.LocalDensity.current) { Space.s.toPx() }
        fun now() = todayRows(context, slot)
        fun move(box: TodayLayout.Box, by: Int): Boolean {
            val list = now(); val from = list.indexOfFirst { it.box == box }
            if (from + by !in list.indices) return false
            saveTodayRows(context, slot, TodayCustom.moved(list, from, from + by)); return true
        }
        rows.forEach { row ->
            key(row.box) {
                val name = boxName(row.box)
                Surface(color = HealthColors.cardBackground, shape = MaterialTheme.shapes.large,
                    border = if (held == row.box) androidx.compose.foundation.BorderStroke(2.dp, HealthColors.teal) else null,
                    modifier = Modifier.fillMaxWidth().zIndex(if (held == row.box) 1f else 0f).graphicsLayer { translationY = if (held == row.box) shift else 0f }
                        .onSizeChanged { heights[row.box] = it.height }) {
                    Column(Modifier.padding(start = Space.xs, end = Space.m, top = Space.xs, bottom = Space.m)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            var top by remember { mutableFloatStateOf(0f) }
                            Box(Modifier.size(56.dp, 48.dp).onGloballyPositioned { top = it.positionInRoot().y }.semantics(mergeDescendants = true) {
                                contentDescription = "Move $name"
                                customActions = listOf(CustomAccessibilityAction("Move up") { move(row.box, -1) }, CustomAccessibilityAction("Move down") { move(row.box, 1) })
                            }.pointerInput(row.box) {
                                detectDragGestures(
                                    onDragStart = { held = row.box; shift = 0f },
                                    onDragEnd = { held = null; shift = 0f }, onDragCancel = { held = null; shift = 0f }
                                ) { change, amount ->
                                    change.consume(); shift += amount.y
                                    // Near the top or bottom edge the page moves along, so any place can be reached.
                                    val finger = top + change.position.y; val edge = window.height * 0.15f
                                    if (finger > window.height - edge && amount.y > 0) shift += scroll(edge / 4) else if (finger < edge && amount.y < 0) shift += scroll(-edge / 4)
                                    val list = now(); val at = list.indexOfFirst { it.box == row.box }
                                    val by = if (shift > 0) 1 else -1
                                    val next = list.getOrNull(at + by) ?: return@detectDragGestures
                                    val step = (heights[next.box] ?: return@detectDragGestures) + gap
                                    if (kotlin.math.abs(shift) > step / 2 && move(row.box, by)) shift -= by * step
                                }
                            }, contentAlignment = Alignment.Center) { Text("☰", color = HealthColors.subtitleColor, fontSize = TypeScale.headline) }
                            Text(name, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium)
                        }
                        Row(Modifier.padding(start = Space.s), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                            TodayCustom.Show.entries.forEach { show ->
                                Choice(show.label, row.show == show, Modifier.weight(1f)) {
                                    saveTodayRows(context, slot, now().map { if (it.box == row.box) it.copy(show = show) else it })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (slot == TodayCustom.Slot.EARLY) Text("If you exercise before 10 am, the 10 am–1 pm choice starts then.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
    if (slot == TodayCustom.Slot.EVENING) Text("Breathing appears only after a low reading.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
    OutlinedButton({ saveTodayRows(context, slot, null) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Reset this time to standard", color = HealthColors.teal, fontSize = TypeScale.body) }
}

/** One of a set of choices, filled when chosen. */
@Composable
private fun Choice(label: String, on: Boolean, modifier: Modifier, onPick: () -> Unit) =
    Surface(selected = on, onClick = onPick, modifier = modifier.heightIn(min = 48.dp), shape = MaterialTheme.shapes.medium,
        color = if (on) HealthColors.teal else HealthColors.innerSurface) {
        Box(Modifier.padding(horizontal = Space.xs).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
            Text(label, color = if (on) HealthColors.onAccent else HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
        }
    }

/** The 3, 7 and 30-day lines on the graphs, chosen for Today and for History apart. */
@Composable
internal fun AverageLinesPage() = Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
    val context = LocalContext.current
    Text("Lines on the graphs showing your usual figure. All off shows no lines.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
    listOf(false to "On Today", true to "In History").forEach { (history, title) ->
        GroupHead(title)
        val shown = shownAverages(history)
        Surface(color = HealthColors.cardBackground, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = Space.l, vertical = Space.xs)) {
                averages.forEach { a ->
                    val on = a.short in shown
                    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) { now -> saveAverages(context, history, if (now) shown + a.short else shown - a.short) }
                        .heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(a.name, color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
                        LineSample(a)
                        Spacer(Modifier.width(Space.l))
                        Switch(on, onCheckedChange = null)
                    }
                }
            }
        }
    }
}
