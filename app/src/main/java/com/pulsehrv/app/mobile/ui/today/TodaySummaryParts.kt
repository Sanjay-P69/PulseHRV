package com.pulsehrv.app.mobile.ui.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.PersonalNormal
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.NightInsight
import com.pulsehrv.app.mobile.insights.TodaySummary
import com.pulsehrv.app.mobile.ui.common.AppIcons
import com.pulsehrv.app.mobile.ui.common.BackBar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val tabular = TextStyle(fontFeatureSettings = "tnum")

/**
 * The reading inside a ring. The ring is the same scale as the strip it replaced: the usual range is the
 * coloured part and the dot is this reading. It is not a score. [range] is null when no verdict is given.
 */
@Composable
internal fun ReadingRing(value: Float, range: PersonalNormal.Range?, dot: Color, modifier: Modifier = Modifier) {
    val track = HealthColors.track; val band = HealthColors.normalBand; val ground = HealthColors.cardBackground
    val words = "${value.roundToInt()} ms HRV" + (range?.let { ", usual ${it.low.roundToInt()} to ${it.high.roundToInt()}" } ?: "")
    Box(modifier.size(152.dp).semantics(mergeDescendants = true) { contentDescription = words }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val wide = 12.dp.toPx()
            val inset = wide
            val box = Size(size.width - 2 * inset, size.height - 2 * inset)
            // Open at the bottom, so low is on the left and high on the right.
            val from = 135f; val sweep = 270f
            drawArc(track, from, sweep, false, Offset(inset, inset), box, style = Stroke(wide, cap = StrokeCap.Round))
            if (range == null) return@Canvas
            val lo = range.low * 0.5f; val hi = range.high * 1.5f
            fun angle(v: Float) = from + ((v - lo) / (hi - lo).coerceAtLeast(1f)).coerceIn(0f, 1f) * sweep
            drawArc(band, angle(range.low), angle(range.high) - angle(range.low), false, Offset(inset, inset), box, style = Stroke(wide))
            val a = Math.toRadians(angle(value).toDouble())
            val r = box.width / 2
            val c = Offset(center.x + r * cos(a).toFloat(), center.y + r * sin(a).toFloat())
            drawCircle(ground, 11.dp.toPx(), c)
            drawCircle(dot, 8.dp.toPx(), c)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${value.roundToInt()}", color = HealthColors.titleColor, fontSize = 44.sp, fontWeight = FontWeight.SemiBold, style = tabular)
            Text("ms HRV", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
        }
    }
}

/** One of the three figures under the reading. */
internal data class Tile(val value: String, val name: String, val open: (() -> Unit)?, /** The chest strap heard it. */ val strap: Boolean = false)

@Composable
internal fun SummaryTiles(tiles: List<Tile>) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = Space.l, end = Space.l, top = Space.s), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        tiles.forEach { tile ->
            val body: @Composable () -> Unit = {
                Column(Modifier.heightIn(min = 88.dp).padding(horizontal = Space.xs, vertical = Space.m), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(tile.value, color = HealthColors.titleColor, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, style = tabular, maxLines = 1)
                    Text(tile.name, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, lineHeight = 18.sp, textAlign = TextAlign.Center)
                    if (tile.strap) com.pulsehrv.app.mobile.ui.common.StrapStamp("Strap")
                }
            }
            val shape = RoundedCornerShape(24.dp)
            val place = Modifier.weight(1f).fillMaxHeight()
            if (tile.open != null) Surface(onClick = tile.open, shape = shape, color = HealthColors.cardBackground, modifier = place.semantics { role = Role.Button }) { body() }
            else Surface(shape = shape, color = HealthColors.cardBackground, modifier = place.semantics(mergeDescendants = true) { }) { body() }
        }
    }

/** A line that opens its own page. */
@Composable
internal fun OpenRow(title: String, summary: String, onClick: () -> Unit) =
    Surface(onClick = onClick, shape = RoundedCornerShape(24.dp), color = HealthColors.row,
        modifier = Modifier.padding(start = Space.l, end = Space.l, top = Space.s).fillMaxWidth()) {
        Row(Modifier.heightIn(min = 56.dp).padding(horizontal = Space.l, vertical = Space.s), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Text(title, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
            Text(summary, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            Icon(AppIcons.next, null, tint = HealthColors.subtitleColor)
        }
    }

@Composable
private fun PreviewCard(title: String, onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Surface(onClick = onClick, shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground,
        modifier = Modifier.padding(start = Space.l, end = Space.l, top = Space.s).fillMaxWidth()) {
        Column(Modifier.padding(Space.l)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Icon(AppIcons.next, null, tint = HealthColors.subtitleColor)
            }
            content()
        }
    }

/** Last night in figures. [slept] is false when the tile above already shows the time slept. */
@Composable
internal fun NightPreview(night: NightInsight.SleepInfo, gist: NightGist?, slept: Boolean, onClick: () -> Unit) = PreviewCard("Last night", onClick) {
    val min = night.asleepMinutes
    val figures = listOfNotNull(("${min / 60}h ${"%02d".format(min % 60)}" to "slept").takeIf { slept || gist?.hrv == null && gist?.heart == null }, gist?.hrv?.let { "$it" to "night HRV" }, gist?.heart?.let { "$it" to "low heart" })
    Row(Modifier.fillMaxWidth().padding(top = Space.s)) {
        figures.forEach { (value, name) ->
            Column(Modifier.weight(1f)) {
                Text(value, color = HealthColors.titleColor, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, style = tabular)
                Text(name, color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            }
        }
    }
    if (gist?.strap == true) com.pulsehrv.app.mobile.ui.common.StrapStamp("Strap: night HRV and low heart", Modifier.padding(top = Space.s))
}

/** The seven mornings as small columns; the table is a tap away. */
@Composable
internal fun MorningsPreview(week: TodaySummary.Week, onClick: () -> Unit) = PreviewCard(if (week.mornings) "Last 7 mornings" else "HRV, last 7 days", onClick) {
    val teal = HealthColors.teal
    val top = week.days.mapNotNull { it.rmssd }.maxOrNull()?.coerceAtLeast(1f) ?: 1f
    val day = SimpleDateFormat("EEE", Locale.getDefault())
    val words = week.days.joinToString { "${SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(it.dayStart))} ${it.rmssd?.roundToInt() ?: "no reading"}" }
    Canvas(Modifier.fillMaxWidth().padding(top = Space.s).height(56.dp).semantics { contentDescription = "HRV in ms: $words." }) {
        val step = size.width / 7f
        week.days.forEachIndexed { i, d ->
            val v = d.rmssd ?: return@forEachIndexed
            val h = (v / top * size.height).coerceAtLeast(4.dp.toPx())
            drawRoundRect(if (i == week.days.lastIndex) teal else teal.copy(alpha = 0.55f), Offset(step * i + step * 0.25f, size.height - h), Size(step * 0.5f, h), CornerRadius(4.dp.toPx()))
        }
    }
    Row(Modifier.fillMaxWidth()) {
        week.days.forEach { Text(day.format(Date(it.dayStart)), color = HealthColors.subtitleColor, fontSize = TypeScale.caption, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
    }
}

/** A page for one of Today's cards. The cards bring their own side margins. */
@Composable
internal fun BoxPage(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        com.pulsehrv.app.mobile.MatchBars()
        Surface(color = HealthColors.background, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.systemBarsPadding().imePadding()) {
                BackBar(title, onClose, strong = true)
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 32.dp), content = content)
            }
        }
    }
