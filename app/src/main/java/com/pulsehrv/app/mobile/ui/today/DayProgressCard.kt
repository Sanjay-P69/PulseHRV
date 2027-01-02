package com.pulsehrv.app.mobile.ui.today

import com.pulsehrv.app.mobile.insights.GraphNumbers
import com.pulsehrv.app.mobile.insights.HourAverages
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.ui.charts.scrub
import com.pulsehrv.app.mobile.ui.common.AverageLegend
import com.pulsehrv.app.mobile.ui.common.SlimSlider
import com.pulsehrv.app.mobile.ui.common.averages
import com.pulsehrv.app.mobile.ui.common.shownAverages
import com.pulsehrv.app.mobile.strap.ReadingSource
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private class Series(val name: String, val unit: String, val value: (MeasurementSession) -> Float, val base: (ReadingInsights.Baseline) -> Float)
private class Pair2(val label: String, val a: Series, val b: Series)

private val pairs = listOf(
    Pair2("RMSSD, SDNN", Series("RMSSD", "ms", { it.rmssdStandard }, { it.rmssd }), Series("SDNN", "ms", { it.sdnnStandard }, { it.sdnn })),
    Pair2("Heart, breath", Series("Heart rate", "bpm", { it.heartRateAvg.toFloat() }, { it.hr }), Series("Breathing", "per min", { it.breathingRateAvg }, { it.breathing })),
    Pair2("Stress, stress index", Series("Stress", "%", { it.stressBaevsky.toFloat() }, { it.stress }), Series("Stress index", "", { it.baevskySi }, { it.si })),
    Pair2("pNN50, LF/HF", Series("pNN50", "%", { it.pnn50Standard }, { it.pnn50 }), Series("LF/HF", "", { it.lfHfRatio }, { 0f })),
    Pair2("Energy, coherence", Series("Energy", "of 100", { it.energyWelltory.toFloat() }, { 0f }), Series("Coherence", "", { it.coherenceScore.toFloat() }, { 0f }))
)

/**
 * Two charts of today on one time axis (midnight to the last reading). Tapping or sliding marks the same
 * moment in both. Low-quality readings are left out, as they are from every average.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayProgressCard(counted: List<MeasurementSession>, b: ReadingInsights.Baseline, /** False inside a card of its own. */ framed: Boolean = true,
    /** Strap breathing and exercise recordings, as points. */ recorded: List<MeasurementSession> = emptyList(),
    /** Counted rest readings of all days: draws the 3, 7 and 30-day lines by hour. */ history: List<MeasurementSession> = emptyList(), /** What the solid line is called in the key. */ dayWord: String = "Today",
    /** False when the keys stand behind a mark by the heading, see [DayProgressKey]. */ keys: Boolean = true,
    /** Set on Today: one graph, and this opens both of the pair. */ onBoth: (() -> Unit)? = null,
    /** Which pair is chosen, when the caller keeps it, so the page opened by [onBoth] shows the same one. */ chosen: MutableIntState? = null,
    /** Non-null on the page opened from Today: the short card, showing both graphs at first when true. */ startBoth: Boolean? = null) {
    // The short card: one graph, no slider (a finger on the graph moves the time).
    val compact = onBoth != null || startBoth != null
    var both by rememberSaveable { mutableStateOf(startBoth == true) }
    val readings = remember(counted, recorded) { (counted + recorded).distinctBy { it.id } }
    val beside = com.pulsehrv.app.mobile.ui.common.rememberWatchBeside()
    val pts = remember(readings) { readings.filter { !it.isLowQuality && it.rmssdStandard > 0f }.sortedBy { it.timestamp } }
    val own = rememberSaveable { mutableIntStateOf(0) }
    var pair by chosen ?: own
    val past = remember(history) { history.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f } }
    var mark by remember(pts.lastOrNull()?.id) { mutableIntStateOf(pts.lastIndex) }
    val time = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val tab = TextStyle(fontFeatureSettings = "tnum")
    Surface(Modifier.padding(horizontal = if (framed) Space.l else 0.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = if (framed) HealthColors.cardBackground else androidx.compose.ui.graphics.Color.Transparent) {
        Column(Modifier.padding(if (framed) Space.l else 0.dp)) {
            if (pts.isNotEmpty() && !compact) DeviceKey(pts, pts.any { it.id in beside })
            PairButtons(pair, single = compact) { pair = it }
            if (pts.size < 2) {
                Text("The charts start after two clear readings today.", color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 22.sp,
                    modifier = Modifier.padding(start = Space.xs, top = 20.dp, bottom = Space.s))
                return@Column
            }
            val at = mark.coerceIn(0, pts.lastIndex)
            if (keys && !compact && past.isNotEmpty()) Box(Modifier.padding(top = Space.m)) { KeyItem(dayWord, HealthColors.teal, emptyList(), 3.5f) }
            listOfNotNull(pairs[pair].a, pairs[pair].b.takeIf { !compact || both }).forEachIndexed { n, s ->
                val usual = remember(past, pts, s.name) {
                    val h = HourAverages(past.mapNotNull { r -> s.value(r).takeIf { it > 0f }?.let { r.timestamp to it } })
                    pts.map { h.exact(it.timestamp) }
                }
                val lines = listOf(usual.map { it.d3 }, usual.map { it.d7 }, usual.map { it.d30 })
                DayChart(s, pts, at, b, lines, split = pts.any(ReadingSource::isStrap), pts.map { beside[it.id] },
                    short = if (compact) time.format(Date(pts[at].timestamp)) else null,
                    about = if (startBoth != null && n == 0) ({ Mark("About the graph") { DayProgressKey(pts) } }) else null) { mark = it }
            }
            if (compact) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(time.format(Date(pts.first().timestamp)), color = HealthColors.subtitleColor, fontSize = 14.sp, style = LocalTextStyle.current.merge(tab), modifier = Modifier.weight(1f))
                    TextButton(onClick = { if (onBoth != null) onBoth() else both = !both }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(if (onBoth == null && both) "One graph" else if (onBoth != null) "Both graphs \u203A" else "Both graphs", color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                    }
                    Text(time.format(Date(pts.last().timestamp)), color = HealthColors.subtitleColor, fontSize = 14.sp, textAlign = TextAlign.End, style = LocalTextStyle.current.merge(tab), modifier = Modifier.weight(1f))
                }
                // A key only when there is more than one kind of mark to tell apart.
                if (pts.any(ReadingSource::isStrap) || pts.any { it.isCamera } || pts.any { it.id in beside }) DeviceKey(pts, pts.any { it.id in beside })
            } else {            if (keys && pts.size >= com.pulsehrv.app.mobile.insights.Trend.FROM) Text("Line: the general trend. Dots: your readings.", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(top = Space.m))
            if (keys) Text("Slide to see another time", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(top = Space.m))
            else Spacer(Modifier.height(Space.m))
            // The time rides above the knob.
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = Space.s).height(34.dp)) {
                val frac = if (pts.size > 1) at / pts.lastIndex.toFloat() else 1f
                val label = time.format(Date(pts[at].timestamp))
                val bubbleW = 96.dp
                val x = (maxWidth - 20.dp) * frac + 10.dp - bubbleW / 2
                Box(Modifier.offset(x = x.coerceIn(0.dp, maxWidth - bubbleW)).width(bubbleW).height(34.dp).clip(RoundedCornerShape(17.dp)).background(HealthColors.teal), contentAlignment = Alignment.Center) {
                    Text(label, color = HealthColors.onAccent, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, style = LocalTextStyle.current.merge(tab))
                }
            }
            SlimSlider(
                at.toFloat(), 0f..pts.lastIndex.toFloat(), steps = (pts.size - 2).coerceAtLeast(0), onChange = { mark = it.roundToInt() },
                modifier = Modifier.semantics { contentDescription = "Time"; stateDescription = time.format(Date(pts[at].timestamp)) }
            )
            Row {
                Text(time.format(Date(pts.first().timestamp)), color = HealthColors.subtitleColor, fontSize = 14.sp, style = LocalTextStyle.current.merge(tab), modifier = Modifier.weight(1f))
                Text(time.format(Date(pts.last().timestamp)), color = HealthColors.subtitleColor, fontSize = 14.sp, style = LocalTextStyle.current.merge(tab))
            }
            }
        }
    }
}

/** The keys to the day's graphs, for the mark by their heading. */
@Composable
internal fun DayProgressKey(readings: List<MeasurementSession>) {
    AverageKey("Today")
    MarkLine("Line: the general trend. Dots: your actual readings.")
    MarkLine("Touch or slide along a graph to see another time.")
}

/** Which mark is which device, for the devices that have a reading on the graphs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeviceKey(pts: List<MeasurementSession>, paired: Boolean) = FlowRow(Modifier.padding(bottom = Space.s), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
    val strap = pts.any(ReadingSource::isStrap)
    if (strap) Text("\u25A0 Strap", color = HealthColors.teal, fontSize = 14.sp)
    if (pts.any { ReadingSource.isWatch(it) }) Text("\u25CF Watch", color = if (strap) HealthColors.subtitleColor else HealthColors.teal, fontSize = 14.sp)
    if (paired) Text("\u25CB Watch beside the strap", color = HealthColors.subtitleColor, fontSize = 14.sp)
    if (pts.any { it.isCamera }) Text("\u25B3 Camera", color = HealthColors.subtitleColor, fontSize = 14.sp)
}
/** Connected buttons: the two main pairs, and More for the other three. */
@Composable
private fun PairButtons(selected: Int, single: Boolean, onPick: (Int) -> Unit) {
    // With one graph a button is named for that graph alone.
    fun name(i: Int) = if (!single) pairs[i].label else when (i) { 0 -> "HRV"; 1 -> "Heart"; else -> pairs[i].a.name }
    var more by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        listOf(name(0), name(1), if (selected >= 2) name(selected) else "More").forEachIndexed { i, label ->
            val on = if (i == 2) selected >= 2 else selected == i
            val shape = if (on) RoundedCornerShape(24.dp) else when (i) {
                0 -> RoundedCornerShape(24.dp, 8.dp, 8.dp, 24.dp); 2 -> RoundedCornerShape(8.dp, 24.dp, 24.dp, 8.dp); else -> RoundedCornerShape(8.dp)
            }
            Box(Modifier.weight(1f)) {
                Box(
                    Modifier.fillMaxWidth().clip(shape).background(if (on) HealthColors.teal else HealthColors.innerSurface)
                        .clickable(role = Role.Button) { if (i == 2) more = true else onPick(i) }.semantics { this.selected = on }
                        .heightIn(min = 48.dp).padding(horizontal = Space.xs), contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (on) HealthColors.onAccent else HealthColors.titleColor, fontSize = 14.sp, lineHeight = 17.sp, textAlign = TextAlign.Center,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                }
                if (i == 2) DropdownMenu(more, onDismissRequest = { more = false }, containerColor = HealthColors.cardBackground) {
                    (2..pairs.lastIndex).forEach { k ->
                        DropdownMenuItem(text = { Text(name(k), fontSize = TypeScale.body, color = HealthColors.titleColor) }, onClick = { more = false; onPick(k) })
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AverageKey(dayWord: String) = FlowRow(Modifier.padding(top = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
    KeyItem(dayWord, HealthColors.teal, emptyList(), 3.5f)
    shownAverages().let { on -> averages.filter { it.short in on } }.forEach { KeyItem(it.name, it.color(), it.dash, 2.5f) }
}

@Composable
private fun KeyItem(name: String, color: androidx.compose.ui.graphics.Color, dash: List<Float>, width: Float) = Row(verticalAlignment = Alignment.CenterVertically) {
    Canvas(Modifier.width(28.dp).height(10.dp)) {
        drawLine(color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), width.dp.toPx(),
            pathEffect = if (dash.isEmpty()) null else PathEffect.dashPathEffect(dash.map { it.dp.toPx() }.toFloatArray()))
    }
    Text(name, color = HealthColors.titleColor, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
}

private fun num(v: Float) = if (v < 10f) "%.1f".format(v) else "${v.roundToInt()}"

@Composable
private fun DayChart(s: Series, pts: List<MeasurementSession>, mark: Int, b: ReadingInsights.Baseline, usual: List<List<Float?>>, split: Boolean, beside: List<MeasurementSession?>,
    /** The time of the marked reading on the short card; null on the full one. */ short: String? = null, about: (@Composable () -> Unit)? = null, onMark: (Int) -> Unit) {
    val v = pts.map(s.value)
    val w = beside.map { r -> r?.let(s.value)?.takeIf { it > 0f } }
    val (lo, hi) = ReadingInsights.normalBand(s.name, s.base(b), b)
    val colors = averages.map { it.color() }
    val shown = shownAverages()
    val drawn = usual.filterIndexed { n, _ -> averages[n].short in shown }.any { l -> l.any { it != null } }
    val hasBand = hi > 0f && !drawn
    val now = v[mark]
    val unit = if (s.unit.isEmpty()) "" else " ${s.unit}"
    val line = HealthColors.teal; val sub = HealthColors.subtitleColor; val bg = HealthColors.cardBackground
    var xs by remember { mutableStateOf(emptyList<Float>()) }
    val measurer = rememberTextMeasurer(); val ink = HealthColors.titleColor
    val numbered = remember(v) { GraphNumbers.which(v.map { it.takeIf { k -> k > 0f } }) }
    val current by rememberUpdatedState(onMark)
    Column(Modifier.padding(top = 14.dp)) {
        if (short != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (now > 0f) num(now) + unit else "No data", color = HealthColors.titleColor, fontSize = 32.sp, fontWeight = FontWeight.Medium, style = TextStyle(fontFeatureSettings = "tnum"))
                Text(short + (w.getOrNull(mark)?.let { " \u00B7 watch ${num(it)}$unit" } ?: ""), color = sub, fontSize = 14.sp)
            }
            Text(s.name, color = sub, fontSize = 14.sp)
            about?.invoke()
        } else
        Row {
            Text(s.name, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(if (now > 0f) num(now) + unit else "No data", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, style = TextStyle(fontFeatureSettings = "tnum"))
        }
        if (drawn) AverageLegend(usual.map { l -> l.getOrNull(mark)?.let(::num) }, Modifier.padding(top = Space.xs))
        if (short == null) w.getOrNull(mark)?.let { com.pulsehrv.app.mobile.ui.common.WatchBeside("Watch ${num(it)}$unit", Modifier.align(Alignment.End)) }
        Canvas(
            Modifier.fillMaxWidth().padding(top = Space.xs).height(if (short != null) 96.dp else 120.dp).scrub({ xs }) { i -> if (i >= 0) current(i) }
                .semantics {
                    if (short != null) {
                        stateDescription = "$short, " + if (now > 0f) num(now) + unit else "no data"
                        customActions = listOf(
                            CustomAccessibilityAction("Earlier reading") { current((mark - 1).coerceAtLeast(0)); true },
                            CustomAccessibilityAction("Later reading") { current((mark + 1).coerceAtMost(v.lastIndex)); true }
                        )
                    }
                    contentDescription = "${s.name}: " + v.filter { it > 0f }.joinToString { num(it) } + unit + (w.getOrNull(mark)?.let { ". Watch at the same time ${num(it)}" } ?: "") +
                        averages.mapIndexedNotNull { k, a -> usual[k].getOrNull(mark)?.let { ". ${a.name} average at this hour ${num(it)}" } }.joinToString("")
                }
        ) {
            val have = v.filter { it > 0f }
            if (have.isEmpty()) return@Canvas
            val others = usual.filterIndexed { n, _ -> averages[n].short in shown }.flatten().filterNotNull() + w.filterNotNull()
            val mn = minOf(have.min(), if (hasBand) lo else have.min(), others.minOrNull() ?: have.min())
            val mx = maxOf(have.max(), if (hasBand) hi else have.max(), others.maxOrNull() ?: have.max())
            val pad = 12.dp.toPx(); val padTop = 26.dp.toPx(); val padBottom = 26.dp.toPx()
            val t0 = ReadingTrends.dayStart(pts.first().timestamp); val span = (pts.last().timestamp - t0).coerceAtLeast(1L).toFloat()
            fun x(i: Int) = pad + (pts[i].timestamp - t0) / span * (size.width - 2 * pad)
            fun y(k: Float) = size.height - padBottom - (k - mn) / (mx - mn).coerceAtLeast(0.1f) * (size.height - padTop - padBottom)
            xs = pts.indices.map(::x)
            if (hasBand) drawRect(line.copy(alpha = 0.16f), Offset(0f, y(hi)), Size(size.width, y(lo) - y(hi)))
            drawLine(sub, Offset(x(mark), 0f), Offset(x(mark), size.height), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())))
            usual.forEachIndexed { n, line0 ->
                if (averages[n].short !in shown) return@forEachIndexed
                val dash = PathEffect.dashPathEffect(averages[n].dash.map { it.dp.toPx() }.toFloatArray())
                val path = Path(); var on = false
                line0.forEachIndexed { i, k -> if (k == null) on = false else { if (on) path.lineTo(x(i), y(k)) else path.moveTo(x(i), y(k)); on = true } }
                drawPath(path, colors[n], style = Stroke(2.dp.toPx(), pathEffect = dash))
            }
            // The strap and the watch each have their own line.
            fun grey(i: Int) = split && !ReadingSource.isStrap(pts[i])
            listOf(false, true).forEach { other ->
                val path = Path()
                com.pulsehrv.app.mobile.insights.Trend.line(v.indices.filter { v[it] > 0f && grey(it) == other }.map { x(it) to v[it] })
                    .forEachIndexed { n, (across, k) -> if (n == 0) path.moveTo(across, y(k)) else path.lineTo(across, y(k)) }
                drawPath(path, if (other) sub else line, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            w.forEachIndexed { i, k -> if (k != null) drawCircle(sub, 5.dp.toPx(), Offset(x(i), y(k)), style = Stroke(2.dp.toPx())) }
            v.forEachIndexed { i, k ->
                if (k <= 0f) return@forEachIndexed
                val at = Offset(x(i), y(k)); val r = 4.5.dp.toPx()
                when {
                    ReadingSource.isStrap(pts[i]) -> drawRect(line, Offset(at.x - r, at.y - r), Size(2 * r, 2 * r))
                    pts[i].isCamera -> drawPath(Path().apply { moveTo(at.x, at.y - r * 1.3f); lineTo(at.x + r * 1.2f, at.y + r); lineTo(at.x - r * 1.2f, at.y + r); close() }, sub, style = Stroke(2.dp.toPx()))
                    else -> drawCircle(if (split) sub else line, 4.dp.toPx(), at)
                }
            }
            if (now > 0f) { drawCircle(bg, 9.5.dp.toPx(), Offset(x(mark), y(now))); drawCircle(line, 6.5.dp.toPx(), Offset(x(mark), y(now))) }
            // Numbers on the dots (every one up to 14, else highest and lowest); under the dot at the bottom of a dip.
            var free = 0f
            // The chosen reading's number is in the header already, so its dot stays clear.
            numbered.sorted().filter { it != mark }.forEach { i ->
                val k = v[i]
                val near = listOfNotNull(v.getOrNull(i - 1)?.takeIf { it > 0f }, v.getOrNull(i + 1)?.takeIf { it > 0f })
                val dip = near.isNotEmpty() && near.all { it > k }
                val t = measurer.measure(num(k), TextStyle(color = ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold))
                val left = (x(i) - t.size.width / 2).coerceIn(0f, size.width - t.size.width)
                if (left < free) return@forEach
                val off = 7.dp.toPx()
                val top = (if (dip) y(k) + off else y(k) - off - t.size.height).coerceIn(0f, size.height - t.size.height)
                // On its own ground, so a dashed line never crosses the number.
                if (drawn) drawRect(bg, Offset(left, top), Size(t.size.width.toFloat(), t.size.height.toFloat()))
                drawText(t, topLeft = Offset(left, top))
                free = left + t.size.width + 4.dp.toPx()
            }
        }
        if (hasBand) Text("Shaded: ${if (b.isPersonal) "your daytime normal" else "typical adult range"}, ${num(lo)}–${num(hi)}$unit", color = sub, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 2.dp))
    }
}
