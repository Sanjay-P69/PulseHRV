package com.pulsehrv.app.mobile.ui.workout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.data.WorkoutExtras
import com.pulsehrv.app.mobile.ui.common.*
import com.pulsehrv.app.mobile.workout.DayEffort
import com.pulsehrv.app.mobile.workout.Effort
import com.pulsehrv.app.mobile.workout.WorkoutEffect
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val ZONES = listOf("Light", "Moderate", "Vigorous", "Hard", "Very hard")
private val DAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private fun clock(t: Long) = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(t))
private fun span(min: Int) = if (min < 60) "$min min" else if (min % 60 == 0) "${min / 60} h" else "${min / 60} h ${min % 60} m"

/** One number for how hard the day's exercise was, how it adds up, and the week. */
@Composable
internal fun EffortCard(x: WorkoutExtras, dayIndex: Int, modifier: Modifier = Modifier) = PageCard(modifier) {
    when (val e = x.effort) {
        is DayEffort.Points -> {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${e.result.points}", color = HealthColors.teal, fontSize = TypeScale.hero, lineHeight = 50.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.alignByBaseline())
                Effort.word(e.result.points, x.usual)?.let { Text("  $it for you", color = HealthColors.titleColor, fontSize = TypeScale.section, modifier = Modifier.alignByBaseline()) }
            }
            Small(x.usual?.let { "Your usual workout day is ${it.low.roundToInt()} to ${it.high.roundToInt()}." } ?: "After 7 workout days with heart rate, it is compared with your usual.")
            Line("Zone", "Min", "Points", "Effort", HealthColors.subtitleColor, head = true)
            ZONES.forEachIndexed { i, z -> Line(z, "${e.result.minutes[i]}", "× ${i + 1}", "${e.result.perZone[i]}", HealthColors.zones[i]) }
            Line("Total", "${e.result.minutes.sum()}", "", "${e.result.points}", HealthColors.titleColor)
            Small("Harder minutes count for more. The zones are those of the graph above." + if (x.also.isEmpty()) "" else " Also counted: ${x.also.joinToString(", ")}.", Modifier.padding(top = Space.s))
        }
        else -> Body("Effort needs heart rate for at least half of the workout. Start the exercise on your watch too, so it measures all the time.")
    }
    HorizontalDivider(Modifier.padding(top = Space.l, bottom = Space.m), color = HealthColors.divider)
    Row {
        Text("This week", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Text("${x.weekPoints}", color = HealthColors.titleColor, fontSize = TypeScale.section, fontWeight = FontWeight.SemiBold)
    }
    WeekBars(x.week, dayIndex)
    if (x.earlierWeeks.size >= 3) Small("Your ${x.earlierWeeks.size} weeks before were ${x.earlierWeeks.min()} to ${x.earlierWeeks.max()}.", Modifier.padding(top = Space.s))
    if (x.weekUnknown > 0) Small("\u201C?\u201D: a workout without enough heart rate. It is not in the total.", Modifier.padding(top = Space.xs))
}

@Composable
private fun Line(a: String, b: String, c: String, d: String, colour: Color, head: Boolean = false) {
    val size = if (head) TypeScale.caption else TypeScale.body
    Row(Modifier.fillMaxWidth().padding(top = if (head) Space.m else Space.s).semantics(mergeDescendants = true) { }) {
        Text(a, color = colour, fontSize = size, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1.7f).alignByBaseline())
        listOf(b, c, d).forEachIndexed { i, t ->
            Text(t, color = if (head || i == 1) HealthColors.subtitleColor else HealthColors.titleColor, fontSize = size, textAlign = TextAlign.End, fontWeight = if (i == 2 && !head) FontWeight.SemiBold else FontWeight.Normal,
                style = TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.weight(1f).alignByBaseline())
        }
    }
}

@Composable
private fun WeekBars(week: List<DayEffort?>, today: Int) {
    val t = rememberTextMeasurer(); val strong = HealthColors.teal; val soft = HealthColors.normalBand; val ink = HealthColors.titleColor; val sub = HealthColors.subtitleColor; val line = HealthColors.track
    val words = week.mapIndexedNotNull { i, e -> e?.let { "${DAYS[i]} " + when (it) { DayEffort.Rest -> "rest"; DayEffort.Unknown -> "not known"; is DayEffort.Points -> "${it.result.points}" } } }.joinToString()
    Canvas(Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = "Effort this week: $words" }) {
        val col = size.width / 7; val base = size.height - 24.dp.toPx(); val top = 24.dp.toPx()
        val most = week.maxOf { it?.points ?: 0 }.coerceAtLeast(1)
        fun word(s: String, x: Float, y: Float, c: Color, bold: Boolean = false) = t.measure(s, TextStyle(color = c, fontSize = 14.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)).let { drawText(it, topLeft = Offset(x - it.size.width / 2, y)) }
        drawLine(line, Offset(0f, base), Offset(size.width, base), 1.dp.toPx())
        week.forEachIndexed { i, e ->
            val x = col * (i + 0.5f)
            word(DAYS[i], x, base + 4.dp.toPx(), if (i == today) ink else sub, i == today)
            when (e) {
                is DayEffort.Points -> {
                    val h = (base - top) * e.result.points / most; val w = 26.dp.toPx().coerceAtMost(col * 0.7f)
                    if (h > 0f) drawRoundRect(if (i == today) strong else soft, Offset(x - w / 2, base - h), Size(w, h), CornerRadius(6.dp.toPx().coerceAtMost(h / 2)))
                    word("${e.result.points}", x, base - h - 20.dp.toPx(), ink, true)
                }
                DayEffort.Rest -> word("Rest", x, base - 20.dp.toPx(), sub)
                DayEffort.Unknown -> word("?", x, base - 20.dp.toPx(), sub)
                null -> Unit
            }
        }
    }
}

/** HRV before and after the workout, and the pulse in the first minute of rest. */
@Composable
internal fun EffectCards(x: WorkoutExtras) = Column(Modifier.padding(horizontal = Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
    PageCard {
        Head("HRV before and after")
        val r = x.recovery
        if (r == null) Body("No clear resting reading after this workout yet, or not enough daytime readings to know your usual.", Modifier.padding(top = Space.xs))
        else {
            val min = r.minutesToUsual
            Body(if (min != null) "Back in your usual by ${clock(r.backAt!!)}, about ${span(rounded(min))} after you finished." else "Not back in your usual by ${clock(r.after.last().at)}.", Modifier.padding(top = Space.xs))
            RecoveryChart(r)
            Small("Shaded: your daytime usual, ${r.low} to ${r.high} ms. HRV normally falls after exercise and then comes back. Readings come about once an hour, so the time is approximate.", Modifier.padding(top = Space.s))
            if (min != null) x.usualRecoveryMin?.let { Two(span(rounded(min)), span(rounded(it))) }
        }
    }
    PageCard {
        Head("Pulse drop in 1 minute")
        when (val d = x.drop) {
            is WorkoutEffect.Drop.Measured -> {
                Body(if (d.beats > 0) "${d.beats} beats lower after one minute of rest: ${d.from} to ${d.to} bpm." else "Your pulse did not fall in the first minute: ${d.from} to ${d.to} bpm.", Modifier.padding(top = Space.xs))
                x.usualDrop?.let { Two("${d.beats}", "$it") }
                Small("Over weeks, a bigger drop usually means better fitness.", Modifier.padding(top = Space.s))
            }
            WorkoutEffect.Drop.AlreadyLow -> Body("Your pulse was already low when you stopped, for example after stretching, so the drop is not measured.", Modifier.padding(top = Space.xs))
            WorkoutEffect.Drop.NoData -> Body("Not measured. It needs the watch's own exercise recording, ended right after the hard part, and one minute standing still.", Modifier.padding(top = Space.xs))
        }
    }
}

/** To the nearest quarter of an hour, as readings are about an hour apart. */
private fun rounded(min: Int) = ((min + 7) / 15 * 15).coerceAtLeast(15)

@Composable
private fun Head(t: String) = Text(t, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium)

@Composable
private fun Two(now: String, usual: String) = Row(Modifier.fillMaxWidth().padding(top = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
    listOf("This time" to now, "Your usual" to usual).forEach { (k, v) ->
        androidx.compose.material3.Surface(Modifier.weight(1f), shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), color = HealthColors.innerSurface) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = Space.m)) { Small(k); Text(v, color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun RecoveryChart(r: WorkoutEffect.Recovery) {
    val t = rememberTextMeasurer(); val line = HealthColors.teal; val band = line.copy(alpha = 0.16f); val bg = HealthColors.cardBackground; val ink = HealthColors.titleColor; val sub = HealthColors.subtitleColor; val mark = HealthColors.moderate
    val all = listOfNotNull(r.before) + r.after
    val short = SimpleDateFormat("h a", Locale.getDefault())
    Canvas(Modifier.fillMaxWidth().height(180.dp).padding(top = Space.s).semantics { contentDescription = "HRV: " + (r.before?.let { "${it.hrv} before, " } ?: "") + "then " + r.after.joinToString { "${it.hrv} at ${clock(it.at)}" } }) {
        val side = 20.dp.toPx(); val top = 28.dp.toPx(); val bottom = size.height - 44.dp.toPx()
        val from = minOf(all.first().at, r.end); val to = maxOf(all.last().at, from + 3_600_000L)
        val lo = minOf(all.minOf { it.hrv }, r.low); val hi = maxOf(all.maxOf { it.hrv }, r.high)
        fun x(at: Long) = side + (at - from).toFloat() / (to - from) * (size.width - 2 * side)
        fun y(v: Int) = bottom - (v - lo).toFloat() / (hi - lo).coerceAtLeast(1) * (bottom - top)
        fun word(s: String, cx: Float, ty: Float, c: Color, bold: Boolean = false) = t.measure(s, TextStyle(color = c, fontSize = 14.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal))
            .let { drawText(it, topLeft = Offset((cx - it.size.width / 2).coerceIn(0f, (size.width - it.size.width).coerceAtLeast(0f)), ty)) }
        drawRect(band, Offset(0f, y(r.high)), Size(size.width, y(r.low) - y(r.high)))
        drawLine(mark, Offset(x(r.end), top - 6.dp.toPx()), Offset(x(r.end), bottom), 2.dp.toPx())
        word("Workout ends", x(r.end), 0f, mark)
        all.zipWithNext().forEach { (a, b) -> drawLine(line, Offset(x(a.at), y(a.hrv)), Offset(x(b.at), y(b.hrv)), 3.dp.toPx()) }
        var free = Float.NEGATIVE_INFINITY; var freeTime = Float.NEGATIVE_INFINITY
        all.forEach { p ->
            val c = Offset(x(p.at), y(p.hrv))
            drawCircle(bg, 6.dp.toPx(), c); drawCircle(line, 4.5.dp.toPx(), c)
            // Numbers and times are left out where they would run into the one before.
            if (c.x > free) { word("${p.hrv}", c.x, c.y + 8.dp.toPx(), ink, true); free = c.x + 26.dp.toPx() }
            if (c.x > freeTime) { word(short.format(Date(p.at)), c.x, size.height - 20.dp.toPx(), sub); freeTime = c.x + 52.dp.toPx() }
        }
    }
}
