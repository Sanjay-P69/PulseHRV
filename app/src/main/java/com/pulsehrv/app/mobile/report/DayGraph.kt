package com.pulsehrv.app.mobile.report

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.pulsehrv.app.mobile.PdfReportGenerator
import kotlin.math.roundToInt

/** HRV through one day, with the usual range shaded and coloured blocks for sleep, exercise and breathing. */
object DayGraph {
    class Block(val from: Long, val to: Long, val kind: Kind)
    enum class Kind(val word: String, val color: Int) {
        SLEEP("sleep", Color.parseColor("#E0E7FF")), EXERCISE("exercise", Color.parseColor("#FDE7D3")), BREATHING("breathing", Color.parseColor("#C7E9DE"))
    }

    /**
     * [points] are (time, HRV in ms) of the day starting at [dayStart]; [mine] marks one of them. Returns the y below the key.
     */
    fun draw(c: Canvas, p: Paint, box: RectF, dayStart: Long, points: List<Pair<Long, Float>>, band: Pair<Float, Float>, blocks: List<Block> = emptyList(), mine: Long? = null, unclear: Set<Long> = emptySet()): Float {
        val g = PdfReportGenerator
        p.style = Paint.Style.FILL; p.color = g.PANEL
        c.drawRoundRect(box, 8f, 8f, p)
        val plot = RectF(box.left + 28f, box.top + 12f, box.right - 12f, box.bottom - 16f)
        val t0 = dayStart; val span = 24 * 3600_000f
        fun x(t: Long) = plot.left + ((t - t0) / span).coerceIn(0f, 1f) * plot.width()
        blocks.forEach { b ->
            if (b.to <= t0 || b.from >= t0 + span.toLong()) return@forEach
            p.color = b.kind.color
            c.drawRect(x(b.from), plot.top, maxOf(x(b.to), x(b.from) + 3f), plot.bottom, p)
        }
        p.typeface = g.REG; p.textSize = 7f; p.color = g.MUTED; p.textAlign = Paint.Align.CENTER
        listOf(0, 6, 12, 18, 24).forEach { h -> c.drawText("%02d:00".format(h), plot.left + plot.width() * h / 24f, box.bottom - 5f, p) }
        p.textAlign = Paint.Align.LEFT
        if (points.isEmpty()) {
            c.drawText("No readings to chart.", plot.left + 4f, plot.centerY(), p)
        } else {
            val lo = (minOf(points.minOf { it.second }, if (band.first > 0f) band.first else Float.MAX_VALUE) * 0.85f).coerceAtLeast(0f)
            val hi = maxOf(points.maxOf { it.second }, band.second) * 1.15f
            fun y(v: Float) = plot.bottom - (v - lo) / (hi - lo).coerceAtLeast(1f) * plot.height()
            if (band.second > 0f) {
                p.color = Color.argb(90, 13, 148, 136)
                c.drawRect(plot.left, y(band.second), plot.right, y(band.first.coerceAtLeast(lo)), p)
            }
            p.color = g.MUTED
            c.drawText("${hi.roundToInt()}", box.left + 8f, plot.top + 6f, p)
            c.drawText("${lo.roundToInt()}", box.left + 8f, plot.bottom, p)
            val sorted = points.sortedBy { it.first }
            val line = Path()
            sorted.forEachIndexed { i, (t, v) -> if (i == 0) line.moveTo(x(t), y(v)) else line.lineTo(x(t), y(v)) }
            p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f; p.color = g.ACCENT
            c.drawPath(line, p)
            p.style = Paint.Style.FILL
            sorted.forEach { (t, v) ->
                val me = t == mine
                p.color = if (me) g.MID else if (t in unclear) Color.parseColor("#94A3B8") else g.ACCENT
                c.drawCircle(x(t), y(v), if (me) 4.5f else 2.6f, p)
                if (me) { p.color = g.INK; p.textSize = 8f; p.textAlign = Paint.Align.CENTER; c.drawText("${v.roundToInt()}", x(t), y(v) - 8f, p); p.textAlign = Paint.Align.LEFT; p.textSize = 7f }
            }
        }
        val key = listOfNotNull(
            "Shaded: your usual range".takeIf { band.second > 0f },
            "orange dot: this reading".takeIf { mine != null },
            "grey dot: low quality".takeIf { points.any { it.first in unclear } }
        ) + Kind.values().filter { k -> blocks.any { it.kind == k && it.to > t0 && it.from < t0 + span.toLong() } }.map {
            when (it) { Kind.SLEEP -> "blue: sleep"; Kind.EXERCISE -> "orange: exercise"; Kind.BREATHING -> "green: breathing" }
        }
        p.textSize = 8f; p.color = g.MUTED
        c.drawText(key.joinToString("  ·  "), box.left, box.bottom + 11f, p)
        return box.bottom + 18f
    }
}
