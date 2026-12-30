package com.pulsehrv.app.mobile.ui.workout

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.insights.HeartTimeline
import com.pulsehrv.app.mobile.workout.DayEffort
import com.pulsehrv.app.mobile.workout.WorkoutDay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The graphs of the workout PDF. Print colours, like the rest of the report. */
private const val INK = 0xFF171D1B.toInt()
private const val SUB = 0xFF3F4946.toInt()
private const val GRID = 0xFFDDE4E1.toInt()
private const val BAND = 0x22006A60
private const val TEAL = 0xFF006A60.toInt()

private fun p(color: Int, size: Float = 9f, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color; textSize = size; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
}

/** Height one heart graph needs: plot plus the numbered key of the exercises, three to a row. */
internal fun heartGraphHeight(spans: List<HeartTimeline.Span>): Float = 176f + (spans.distinctBy { it.number }.size + 2) / 3 * 13f

/**
 * Heart rate through one block of workouts, coloured by zone, with each exercise's time shaded and numbered.
 * Drawn from [top] between [left] and [right].
 */
internal fun Canvas.heartGraph(
    block: List<FitifyWorkout>, samples: List<Pair<Long, Int>>, spans: List<HeartTimeline.Span>,
    zones: List<WorkoutDay.Zone>, colours: IntArray, left: Float, right: Float, top: Float
) {
    val from = minOf(samples.first().first, spans.firstOrNull()?.from ?: samples.first().first)
    val to = maxOf(samples.last().first, spans.lastOrNull()?.to ?: samples.last().first).coerceAtLeast(from + 60_000L)
    val lo = (samples.minOf { it.second } / 20 * 20).coerceAtLeast(40)
    val hi = ((samples.maxOf { it.second } + 19) / 20 * 20).coerceAtLeast(lo + 40)
    val plotTop = top + 34f; val plotBottom = top + 150f; val plotLeft = left + 26f
    fun x(t: Long) = plotLeft + (t - from).toFloat() / (to - from) * (right - plotLeft)
    fun y(v: Int) = plotBottom - (v - lo).toFloat() / (hi - lo) * (plotBottom - plotTop)

    drawText(block.singleOrNull()?.name ?: "Workout", left, top + 12f, p(INK, 12f, true))
    drawText("bpm; shaded and numbered: each exercise (times estimated)", left, top + 24f, p(SUB))
    var free = 0f
    spans.forEachIndexed { i, s ->
        if (i % 2 == 0) drawRect(x(s.from), plotTop, x(s.to), plotBottom, p(BAND))
        val label = "${s.number}"
        val wide = p(SUB, 9.5f).measureText(label)
        val at = (x(s.from) + x(s.to)) / 2 - wide / 2
        if (at >= free) { drawText(label, at, plotTop - 2f, p(SUB, 9.5f)); free = at + wide + 2f }
    }
    for (v in lo..hi step 20) {
        drawLine(plotLeft, y(v), right, y(v), p(GRID).apply { strokeWidth = 0.8f })
        drawText("$v", left, y(v) + 3f, p(SUB, 9.5f))
    }
    val stroke = p(SUB).apply { strokeWidth = 1.6f; strokeCap = Paint.Cap.ROUND }
    HeartTimeline.lines(samples, stepMs = 15_000L, gapMs = 3 * 60_000L).forEach { line ->
        line.zipWithNext().forEach { (a, b) ->
            stroke.color = colours[zones.indexOfLast { b.second >= it.fromBpm }.coerceIn(0, colours.lastIndex)]
            drawLine(x(a.first), y(a.second), x(b.first), y(b.second), stroke)
        }
    }
    val time = SimpleDateFormat("h:mm a", Locale.getDefault())
    listOf(from, (from + to) / 2, to).forEachIndexed { i, t ->
        val label = time.format(Date(t)); val wide = p(SUB, 9.5f).measureText(label)
        drawText(label, (x(t) - wide * i / 2f), plotBottom + 12f, p(SUB, 9.5f))
    }
    val column = (right - left) / 3
    spans.distinctBy { it.number }.forEachIndexed { i, s ->
        val name = "${s.number}  ${s.name}"
        val paint = p(INK, 9f)
        val fits = paint.breakText(name, true, column - 8f, null)
        drawText(name.take(fits), left + i % 3 * column, top + 176f + i / 3 * 13f, paint)
    }
}

/** Monday to Sunday effort bars; a dash for a rest day, "?" for a workout without enough heart rate. */
internal fun Canvas.weekGraph(week: List<DayEffort?>, left: Float, right: Float, top: Float) {
    val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val most = week.maxOfOrNull { (it as? DayEffort.Points)?.result?.points ?: 0 }?.coerceAtLeast(1) ?: 1
    val column = (right - left) / 7
    week.take(7).forEachIndexed { i, e ->
        val x = left + i * column + column / 2
        val points = (e as? DayEffort.Points)?.result?.points
        val height = if (points == null) 0f else 50f * points / most
        if (points != null) drawRoundRect(RectF(x - 14f, top + 64f - height, x + 14f, top + 64f), 3f, 3f, p(TEAL))
        val label = points?.toString() ?: if (e == DayEffort.Unknown) "?" else if (e == null) "" else "-"
        drawText(label, x - p(INK).measureText(label) / 2, top + 60f - height, p(INK))
        drawText(days[i], x - p(SUB).measureText(days[i]) / 2, top + 76f, p(SUB))
    }
}
