package com.pulsehrv.app.mobile.report

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.pulsehrv.app.mobile.PdfReportGenerator
import kotlin.math.roundToInt

/** A titled line graph over many days. A day without a figure leaves a gap; it is never drawn as zero. */
object TrendGraph {
    class Line(val name: String, val color: Int, val values: List<Float?>)

    fun draw(c: Canvas, p: Paint, title: String, lines: List<Line>, first: String, last: String, y: Float, height: Float, show: (Float) -> String = { "${it.roundToInt()}" }): Float {
        val g = PdfReportGenerator
        val top = g.sectionTitle(c, p, title, y)
        val box = RectF(g.M, top, g.M + g.CW, top + height)
        p.style = Paint.Style.FILL; p.color = g.PANEL
        c.drawRoundRect(box, 8f, 8f, p)
        val plot = RectF(box.left + 36f, box.top + 10f, box.right - 10f, box.bottom - 16f)
        val all = lines.flatMap { it.values.filterNotNull() }
        p.typeface = g.REG; p.textSize = 7.5f; p.color = g.MUTED
        if (all.isEmpty()) c.drawText("Nothing recorded in this period.", plot.left, plot.centerY(), p)
        else {
            val pad = ((all.max() - all.min()) * 0.1f).coerceAtLeast(1f)
            val lo = all.min() - pad; val hi = all.max() + pad
            listOf(all.max(), all.min()).distinct().forEach { c.drawText(show(it), box.left + 6f, plot.bottom - (it - lo) / (hi - lo) * plot.height() + 3f, p) }
            lines.forEach { line ->
                val n = line.values.size
                fun x(i: Int) = plot.left + if (n < 2) plot.width() / 2 else plot.width() * i / (n - 1)
                fun yv(v: Float) = plot.bottom - (v - lo) / (hi - lo) * plot.height()
                p.color = line.color; p.strokeWidth = 1.4f
                line.values.forEachIndexed { i, v ->
                    if (v == null) return@forEachIndexed
                    line.values.getOrNull(i - 1)?.let { c.drawLine(x(i - 1), yv(it), x(i), yv(v), p) }
                    c.drawCircle(x(i), yv(v), 1.7f, p)
                }
            }
        }
        p.textSize = 7.5f; p.color = g.MUTED
        c.drawText(first, plot.left, box.bottom - 5f, p)
        p.textAlign = Paint.Align.RIGHT; c.drawText(last, plot.right, box.bottom - 5f, p); p.textAlign = Paint.Align.LEFT
        var x = box.left
        lines.forEach { line ->
            p.color = line.color; c.drawRect(x, box.bottom + 5f, x + 10f, box.bottom + 11f, p)
            p.color = g.MUTED; c.drawText(line.name, x + 14f, box.bottom + 11f, p)
            x += 28f + p.measureText(line.name)
        }
        return box.bottom + 22f
    }
}
