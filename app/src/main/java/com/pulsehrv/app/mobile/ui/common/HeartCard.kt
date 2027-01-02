package com.pulsehrv.app.mobile.ui.common

import com.pulsehrv.app.mobile.insights.GraphNumbers
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import kotlin.math.abs
import kotlin.math.roundToInt

/** A shaded stretch of time with its name written at the top; [note] is a third line, such as the round. */
data class CardBand(val from: Long, val to: Long, val color: Color, val name: String = "", val note: String = "")

/** A value boxed above the line at its moment (an HRV reading). */
data class CardMark(val time: Long, val text: String, val color: Color, /** Drawn as a square: the strap's. */ val square: Boolean = false)

/** One line under the graph: a dot, a name, and a value when there is one. */
data class CardLegend(val name: String, val color: Color, val value: String = "", val ring: Boolean = false, val square: Boolean = false)

/** What the box above the slider says for the chosen moment. */
data class CardReading(val label: String, val bpm: Int?, val color: Color, val extra: String = "", /** Which device heard the heart rate. */ val by: String = "")

/** A name on two lines when it has two or more words, so it fits a narrow band. */
internal fun twoLines(name: String): String {
    val words = name.trim().split(" ")
    if (words.size < 2) return name
    val cut = (1 until words.size).minBy { abs(words.take(it).joinToString(" ").length - words.drop(it).joinToString(" ").length) }
    return words.take(cut).joinToString(" ") + "\n" + words.drop(cut).joinToString(" ")
}

/** Bright line colours are too pale to read as text on a white card, so the light theme darkens them. */
@Composable
private fun readable(c: Color): Color = if (HealthColors.cardBackground.luminance() > 0.5f) lerp(c, Color.Black, 0.42f) else c

/** What the sideways graph leaves over at its ends stays here, so the page behind does not turn. */
internal val keepSwipe = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = Offset(available.x, 0f)
    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = Velocity(available.x, 0f)
}

/**
 * The one heart-rate card used for a day, a night, a workout and a breathing practice: a fixed bpm scale, a line that
 * takes the colour of what was going on, named bands behind it, and a slider below unless [bar] is false. A graph
 * wider than the card moves sideways, and the chosen moment moves with it.
 */
@Composable
fun HeartCard(
    pill: String, pillColor: Color, title: String,
    lines: List<List<Pair<Long, Int>>>, from: Long, to: Long,
    colorAt: (Long, Int) -> Color,
    xLabels: List<Pair<Long, String>>,
    reading: (Long) -> CardReading,
    description: String,
    modifier: Modifier = Modifier,
    bands: List<CardBand> = emptyList(), marks: List<CardMark> = emptyList(),
    legend: List<CardLegend> = emptyList(), totals: List<Pair<String, String>> = emptyList(),
    note: String = "",
    /** The graph's width when it should be wider than the card; null fits it to the card. */
    width: Dp? = null,
    startAt: Long = from,
    /** False when the card around it has its own heading. */
    head: Boolean = true,
    /** The chosen moment also in words above the graph. */
    topReadout: Boolean = false,
    /** Few readings: dots joined by a dashed line. */
    dashed: Boolean = false,
    /** False: no slider below; the graph itself is swiped or tapped. */
    bar: Boolean = true,
    /**
     * A whole day fitted to the card: nothing moves but the marker line, which follows a finger on the graph. The
     * reading sits above in a box of fixed height, only the highest and lowest are numbered, and marks are dots.
     */
    wholeDay: Boolean = false,
    /** Under the heading, such as the choice of the stretch shown. */
    below: @Composable () -> Unit = {},
    /** A second device's heart rate, drawn dashed to compare. */
    beside: List<List<Pair<Long, Int>>> = emptyList(),
    /** Which line and which mark is which device; right under the graph. */
    key: String = ""
) = Column(modifier.fillMaxWidth()) {
    if (head && pill.isNotEmpty()) Text(pill, color = HealthColors.background, fontSize = 14.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.background(readable(pillColor), CircleShape).padding(horizontal = 14.dp, vertical = 4.dp))
    if (head) Text(title, color = HealthColors.titleColor, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 10.dp))
    below()

    val span = (to - from).coerceAtLeast(1L)
    // A time the person chose stays while today's graph grows; until then the line sits at [startAt].
    var chosen by remember(from) { mutableStateOf<Long?>(null) }
    val cursor = (chosen ?: startAt).coerceIn(from, to)
    val slider = bar && !wholeDay
    // Dots and short activities are only a few pixels wide: a finger near one lands on it (readings first).
    fun snapped(x: Float, width: Int, reach: Float, marked: Boolean = true): Long {
        val at = from + (span * (x / width).toDouble()).toLong()
        if (!wholeDay) return at
        val near = (span * (reach / width).toDouble()).toLong()
        fun closest(times: List<Long>) = times.minByOrNull { abs(it - at) }?.takeIf { abs(it - at) <= near }
        // The highest point comes first: dots beside it must not pull the finger away.
        closest(listOfNotNull(lines.flatten().maxByOrNull { it.second }?.first))?.let { return it }
        if (!marked) return at
        return closest(marks.map { it.time })
            ?: closest(bands.filter { it.to - it.from < near && it.to >= from && it.from <= to }.map { (it.from + it.to) / 2 })
            ?: at
    }
    val scroll = rememberScrollState()
    fun share(t: Long) = (t - from).toFloat() / span

    // A swipe on the graph moves the chosen moment; the small difference left by a slider move is ignored.
    LaunchedEffect(from, to, scroll.maxValue) {
        if (scroll.maxValue == 0 || scroll.maxValue == Int.MAX_VALUE) return@LaunchedEffect
        scroll.scrollTo((share(cursor) * scroll.maxValue).roundToInt())
        snapshotFlow { scroll.value }.collect { v ->
            if (abs(v - share((chosen ?: startAt).coerceIn(from, to)) * scroll.maxValue) > 4f) chosen = from + (span * (v.toFloat() / scroll.maxValue)).toLong()
        }
    }
    var wanted by remember(from, to) { mutableStateOf<Long?>(null) }
    LaunchedEffect(wanted) {
        val t = wanted ?: return@LaunchedEffect
        if (scroll.maxValue in 1 until Int.MAX_VALUE) scroll.scrollTo((share(t) * scroll.maxValue).roundToInt())
    }
    fun choose(t: Long) { chosen = t.coerceIn(from, to); wanted = chosen }

    val values = (lines + beside).flatten().map { it.second }
    val lo = ((values.minOrNull() ?: 60) / 10 * 10 - 10).coerceAtLeast(30)
    val hi = ((values.maxOrNull() ?: 100) / 10 * 10 + 10).coerceAtLeast(lo + 30)
    val step = if (hi - lo > 120) 40 else if (hi - lo > 60) 30 else if (hi - lo > 40) 20 else 10
    val grid = generateSequence((lo / step + 1) * step) { it + step }.takeWhile { it <= hi }.toList()

    val text = rememberTextMeasurer()
    val ink = HealthColors.titleColor; val sub = HealthColors.subtitleColor; val rule = HealthColors.divider
    val box = HealthColors.innerSurface; val card = HealthColors.cardBackground
    val small = TextStyle(color = sub, fontSize = 14.sp, lineHeight = 17.sp)
    val gutter = heartGutter()
    // Rows above the line for names (two lines), the round and the boxed numbers, each as tall as the text is now.
    val density = LocalDensity.current
    val textLine = with(density) { text.measure("Ag", small).size.height.toDp() }
    val namesRow = if (bands.any { it.name.isNotEmpty() }) textLine * 2 + 2.dp else 0.dp
    val noteRow = if (bands.any { it.note.isNotEmpty() }) textLine + 2.dp else 0.dp
    val markRow = if (marks.isNotEmpty() && !wholeDay) textLine + 8.dp else 0.dp
    val head = namesRow + noteRow + markRow + 8.dp
    val axisRow = textLine + 8.dp
    val height = 176.dp + head + axisRow
    val bandName = 72.dp * density.fontScale

    if (wholeDay) {
        val top = reading(cursor)
        // Every line is always there, so the graph below never moves up or down.
        Column(Modifier.fillMaxWidth().background(box, RoundedCornerShape(20.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(top.label, color = ink, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row {
                Text(top.bpm?.let { "$it bpm" } ?: "No heart rate", color = if (top.bpm == null) sub else readable(top.color), fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.alignByBaseline())
                if (top.bpm != null && top.by.isNotEmpty()) Text(top.by, color = sub, fontSize = TypeScale.body, maxLines = 1, modifier = Modifier.alignByBaseline().padding(start = 8.dp))
            }
            Text(top.extra.ifEmpty { " " }, color = sub, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(8.dp))
    }
    else if (topReadout) {
        val top = reading(cursor)
        Text(listOfNotNull(top.label, top.bpm?.let { "$it bpm" }).joinToString(" · "), color = ink, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.heightIn(min = 44.dp).padding(bottom = 4.dp), maxLines = 2)
    }

    Row(Modifier.fillMaxWidth()) {
        Canvas(Modifier.width(gutter).height(height)) {
            val top = head.toPx(); val bottom = size.height - axisRow.toPx()
            grid.forEach { v ->
                val t = text.measure("$v", small)
                drawText(t, topLeft = Offset(0f, bottom - (v - lo).toFloat() / (hi - lo) * (bottom - top) - t.size.height / 2))
            }
        }
        BoxWithConstraints(Modifier.weight(1f).then(if (width != null) Modifier.nestedScroll(keepSwipe) else Modifier)) {
            val wide = width?.let { maxOf(it, maxWidth) } ?: maxWidth
            Canvas(Modifier.horizontalScroll(scroll).width(wide).height(height).semantics {
                contentDescription = description
                if (!slider) {
                    // Without a slider a screen reader still needs to move in time.
                    val at = reading(cursor)
                    stateDescription = listOfNotNull(at.label, at.bpm?.let { "$it bpm" }, at.extra.takeIf { it.isNotEmpty() }).joinToString()
                    customActions = listOf(
                        CustomAccessibilityAction("Earlier") { choose(cursor - span / 40); true },
                        CustomAccessibilityAction("Later") { choose(cursor + span / 40); true }
                    )
                }
            }
                .pointerInput(from, to) { detectTapGestures { o -> choose(snapped(o.x, size.width, 16.dp.toPx())) } }
                .then(if (width == null || scroll.maxValue == 0) Modifier.pointerInput(from, to) { detectHorizontalDragGestures(onDragStart = { o -> choose(snapped(o.x, size.width, 16.dp.toPx())) }) { change, _ -> change.consume(); choose(snapped(change.position.x, size.width, 5.dp.toPx(), marked = false)) } } else Modifier)) {
                val top = head.toPx(); val bottom = size.height - axisRow.toPx()
                fun x(t: Long) = share(t) * size.width
                fun y(v: Int) = bottom - (v - lo).toFloat() / (hi - lo) * (bottom - top)
                var free = 0f
                bands.sortedBy { it.from }.forEach { b ->
                    val a = x(b.from).coerceIn(0f, size.width)
                    val z = x(b.to).coerceIn(0f, size.width).coerceAtLeast(a + 3.dp.toPx())
                    drawRect(b.color.copy(alpha = 0.16f), Offset(a, 0f), Size((z - a - 2.dp.toPx()).coerceAtLeast(2.dp.toPx()), bottom))
                    if (b.name.isEmpty()) return@forEach
                    // A name may be wider than a short band, but never runs into the name before it.
                    val room = maxOf(z - a, bandName.toPx()).roundToInt()
                    val style = small.copy(color = ink, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    val name = text.measure(twoLines(b.name), style, TextOverflow.Ellipsis, maxLines = 2, constraints = Constraints.fixedWidth(room))
                    val left = ((a + z) / 2 - room / 2f).coerceIn(0f, (size.width - room).coerceAtLeast(0f))
                    if (left < free - 3.dp.toPx()) return@forEach // neighbours may touch
                    drawText(name, topLeft = Offset(left, 0f))
                    if (b.note.isNotEmpty()) {
                        val n = text.measure(b.note, small.copy(textAlign = TextAlign.Center), maxLines = 1, constraints = Constraints.fixedWidth(room))
                        drawText(n, topLeft = Offset(left, namesRow.toPx()))
                    }
                    free = left + room
                }
                grid.forEach { v -> drawLine(rule, Offset(0f, y(v)), Offset(size.width, y(v)), 1f) }
                lines.forEach { line ->
                    if (dashed) line.forEach { p -> drawCircle(colorAt(p.first, p.second), 3.5.dp.toPx(), Offset(x(p.first), y(p.second))) }
                    if (line.size == 1) drawCircle(colorAt(line[0].first, line[0].second), 2.5.dp.toPx(), Offset(x(line[0].first), y(line[0].second)))
                    line.zipWithNext().forEach { (a, b) -> drawLine(colorAt(b.first, b.second), Offset(x(a.first), y(a.second)), Offset(x(b.first), y(b.second)), 2.5.dp.toPx(), cap = StrokeCap.Round,
                        pathEffect = if (dashed) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 6.dp.toPx())) else null) }
                }
                val dashes = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
                beside.forEach { run ->
                    val path = androidx.compose.ui.graphics.Path()
                    run.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.first), y(p.second)) else path.lineTo(x(p.first), y(p.second)) }
                    drawPath(path, sub, style = Stroke(1.5.dp.toPx(), pathEffect = dashes))
                }
                // Numbers on the line: every point when up to 14 are in view, else the highest and lowest in view
                // (a wide graph scrolls, so the day's own extremes may be off screen; the row under the card has them).
                val viewL = if (width != null) scroll.value.toFloat() else 0f
                val viewR = if (width != null) viewL + maxWidth.toPx() else size.width
                val all = lines.flatten().filter { x(it.first) in viewL..viewR }
                var freeNum = -1f
                val numbered = if (!wholeDay) GraphNumbers.which(all.map { it.second.toFloat() })
                    else listOfNotNull(all.indices.maxByOrNull { all[it].second }, all.indices.minByOrNull { all[it].second }).distinct()
                numbered.sortedBy { all[it].first }.forEach { i ->
                    val (t, v) = all[i]
                    val near = listOfNotNull(all.getOrNull(i - 1)?.second, all.getOrNull(i + 1)?.second)
                    val below = if (wholeDay || all.size > GraphNumbers.ALL_UP_TO) v == all.minOf { it.second } else near.isNotEmpty() && near.all { it > v }
                    val n = text.measure("$v", small.copy(color = ink, fontWeight = FontWeight.SemiBold))
                    val nx = (x(t) - n.size.width / 2).coerceIn(viewL, (viewR - n.size.width).coerceAtLeast(viewL))
                    if (nx < freeNum) return@forEach
                    val ny = if (below) y(v) + 5.dp.toPx() else y(v) - 5.dp.toPx() - n.size.height
                    drawText(n, topLeft = Offset(nx, ny.coerceIn(top - n.size.height, bottom - n.size.height)))
                    freeNum = nx + n.size.width + 4.dp.toPx()
                }
                var taken = -1f
                marks.sortedBy { it.time }.forEach { m ->
                    val px = x(m.time).coerceIn(0f, size.width)
                    val on = lines.flatten().minByOrNull { abs(it.first - m.time) }?.takeIf { abs(it.first - m.time) <= 15 * 60_000L }
                    // A whole day's dots are one plain style, so none is mistaken for a colour of the legend; one without
                    // a heart rate near it still shows, just above the times.
                    if (wholeDay) {
                        val at = Offset(px, on?.let { y(it.second) } ?: (bottom - 8.dp.toPx()))
                        if (m.square) {
                            val r = 5.5.dp.toPx()
                            drawRect(card, Offset(at.x - r, at.y - r), Size(2 * r, 2 * r)); drawRect(ink, Offset(at.x - r, at.y - r), Size(2 * r, 2 * r), style = Stroke(2.dp.toPx()))
                        } else { drawCircle(card, 5.dp.toPx(), at); drawCircle(ink, 5.dp.toPx(), at, style = Stroke(2.dp.toPx())) }
                    } else on?.let {
                        drawCircle(card, 7.dp.toPx(), Offset(px, y(it.second))); drawCircle(m.color, 5.dp.toPx(), Offset(px, y(it.second)))
                    }
                    if (wholeDay) return@forEach // the dot is enough; its value is in the box above
                    val t = text.measure(m.text, small.copy(color = ink, fontWeight = FontWeight.SemiBold))
                    val w = t.size.width + 12.dp.toPx()
                    val bx = (px - w / 2).coerceIn(0f, size.width - w)
                    if (bx < taken) return@forEach
                    val by = (namesRow + noteRow).toPx() + 2.dp.toPx()
                    val corner = CornerRadius(7.dp.toPx())
                    drawRoundRect(box, Offset(bx, by), Size(w, t.size.height + 4.dp.toPx()), corner)
                    drawRoundRect(m.color, Offset(bx, by), Size(w, t.size.height + 4.dp.toPx()), corner, style = Stroke(1.dp.toPx()))
                    drawText(t, topLeft = Offset(bx + 6.dp.toPx(), by + 2.dp.toPx()))
                    taken = bx + w + 3.dp.toPx()
                }
                val cx = x(cursor).coerceIn(1.dp.toPx(), size.width - 1.dp.toPx())
                drawLine(ink, Offset(cx, top - 4.dp.toPx()), Offset(cx, bottom), 1.5.dp.toPx())
                // From the right, so that "now" always shows and an hour that would run into its neighbour is left out.
                var clear = size.width + 7.dp.toPx()
                xLabels.sortedByDescending { it.first }.forEach { (t, label) ->
                    val l = text.measure(label, small)
                    val left = (x(t) - l.size.width / 2).coerceIn(0f, size.width - l.size.width)
                    if (wholeDay && left + l.size.width + 6.dp.toPx() > clear) return@forEach
                    drawText(l, topLeft = Offset(left, bottom + 4.dp.toPx()))
                    clear = left
                }
            }
        }
    }

    val now = reading(cursor)
    if (key.isNotEmpty()) Text(key, color = ink, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp))
    if (wholeDay) Text(if (marks.isEmpty()) "Slide your finger on the graph to read it." else "Slide your finger on the graph. Squares are strap HRV, rings are watch HRV.".takeIf { marks.any { it.square } } ?: "Slide your finger on the graph. Rings are watch HRV.",
        color = sub, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp))
    else if (!bar) Text("Swipe or tap the graph to read it.", color = sub, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
    if (!wholeDay && (bar || !topReadout || now.extra.isNotEmpty())) Surface(shape = RoundedCornerShape(20.dp), color = HealthColors.innerSurface, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = if (bar) 2.dp else 10.dp)) {
            // With the words already above the graph, the box only holds the slider.
            if (!topReadout) {
                Text(now.label, color = ink, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                Text(now.bpm?.let { "$it bpm" } ?: "No heart rate", color = if (now.bpm == null) sub else readable(now.color), fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold)
            }
            if (now.extra.isNotEmpty()) Text(now.extra, color = sub, fontSize = 14.sp)
            val spoken = listOfNotNull(now.label, now.bpm?.let { "$it bpm" } ?: "no heart rate", now.extra.takeIf { it.isNotEmpty() }).joinToString()
            if (bar) SlimSlider(share(cursor), 0f..1f, Modifier.semantics { contentDescription = "Slide along the graph"; stateDescription = spoken }) { choose(from + (span * it.toDouble()).toLong()) }
        }
    }
    // Names alone sit side by side; names with figures keep a row each.
    if (legend.isNotEmpty() && legend.all { it.value.isEmpty() }) @OptIn(ExperimentalLayoutApi::class) FlowRow(
        Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        legend.forEach { l ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).then(if (l.square) Modifier.border(2.dp, l.color) else if (l.ring) Modifier.border(2.dp, l.color, CircleShape) else Modifier.background(l.color, CircleShape)))
                Text(l.name, color = ink, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp))
            }
        }
    }
    else legend.forEach { l ->
        Row(Modifier.fillMaxWidth().heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).background(l.color, CircleShape))
            Text(l.name, color = ink, fontSize = TypeScale.body, modifier = Modifier.padding(start = 10.dp).weight(1f))
            Text(l.value, color = ink, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
        }
    }
    if (totals.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        totals.forEach { (name, value) ->
            Column(Modifier.weight(1f)) {
                Text(name, color = sub, fontSize = 14.sp, lineHeight = 18.sp)
                Text(value, color = ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    if (note.isNotEmpty()) Text(note, color = sub, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 10.dp))
}

/** Room left of the graph for the bpm numbers, so it grows with the text size. */
@Composable
fun heartGutter(): Dp {
    val text = rememberTextMeasurer(); val density = androidx.compose.ui.platform.LocalDensity.current
    return with(density) { text.measure("200", TextStyle(fontSize = 14.sp)).size.width.toDp() } + 6.dp
}
