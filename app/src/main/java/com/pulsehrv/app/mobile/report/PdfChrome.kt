package com.pulsehrv.app.mobile.report

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.pulsehrv.app.mobile.PdfReportGenerator
import java.util.Date

/** The title band and footer every PulseHRV report shares: the app's symbol and name on top, again at the foot of each page. */
object PdfChrome {
    private val TEAL = Color.parseColor("#00695C")
    private const val BAND = 76f

    /**
     * Draws the title and returns the y where the page's content starts. Only the [first] page has the large band
     * with the symbol; later pages have one small line, and the footer carries PulseHRV and its symbol.
     */
    fun header(c: Canvas, p: Paint, title: String, line1: String, line2: String, first: Boolean = true): Float {
        val g = PdfReportGenerator
        if (!first) {
            p.style = Paint.Style.FILL; p.typeface = g.REG; p.textSize = 9f; p.color = g.MUTED; p.textAlign = Paint.Align.LEFT
            c.drawText(title, g.M, 30f, p)
            p.textAlign = Paint.Align.RIGHT
            c.drawText(line1, g.M + g.CW, 30f, p)
            p.textAlign = Paint.Align.LEFT; p.color = g.LINE
            c.drawRect(g.M, 38f, g.M + g.CW, 39f, p)
            return 52f
        }
        p.style = Paint.Style.FILL; p.color = TEAL; p.textAlign = Paint.Align.LEFT
        c.drawRect(0f, 0f, g.PAGE_W.toFloat(), BAND, p)
        val left = if (g.drawLogo(c, g.M, 18f, 40f)) g.M + 52f else g.M
        p.typeface = g.BOLD; p.textSize = 11f; p.color = Color.WHITE
        c.drawText("PulseHRV", left, 30f, p)
        p.textSize = 18f
        c.drawText(title, left, 54f, p)
        p.typeface = g.REG; p.textSize = 9.5f; p.textAlign = Paint.Align.RIGHT
        c.drawText(line1, g.M + g.CW, 30f, p)
        if (line2.isNotEmpty()) c.drawText(line2, g.M + g.CW, 46f, p)
        p.textAlign = Paint.Align.LEFT
        return BAND + 16f
    }

    /** Set by a table that shows the watch in brackets; the next footer explains it and clears it. */
    var bracketed = false

    fun footer(c: Canvas, p: Paint, n: Int, total: Int) {
        val g = PdfReportGenerator
        val y = g.FOOTER_Y
        p.style = Paint.Style.FILL; p.color = g.LINE; p.strokeWidth = 1f; p.textAlign = Paint.Align.LEFT
        c.drawRect(g.M, y, g.M + g.CW, y + 1f, p)
        val left = if (g.drawLogo(c, g.M, y + 6f, 16f)) g.M + 22f else g.M
        p.typeface = g.BOLD; p.textSize = 8f; p.color = TEAL
        c.drawText("PulseHRV", left, y + 13f, p)
        p.typeface = g.REG; p.textSize = 7.5f; p.color = g.MUTED
        c.drawText("Wellness guidance from your heart-rate sensor, not a medical device. See a doctor about symptoms.", left + 44f, y + 13f, p)
        c.drawText("Made ${g.timeFmt.format(Date())}." + if (bracketed) " Where strap and watch measured together, figures use the strap; the watch is in brackets." else "", left, y + 24f, p)
        bracketed = false
        p.textAlign = Paint.Align.RIGHT
        c.drawText(if (total > 0) "Page $n of $total" else "Page $n", g.M + g.CW, y + 24f, p)
        p.textAlign = Paint.Align.LEFT
    }

    /**
     * A row of bars with its value over each and its name under it; [mine] is the one this report is about.
     * A null value is a day with nothing recorded, shown as a dash rather than as zero.
     */
    fun bars(c: Canvas, p: Paint, box: RectF, names: List<String>, values: List<Float?>, mine: Int, show: (Float) -> String) {
        val g = PdfReportGenerator
        if (names.isEmpty()) return
        val top = values.filterNotNull().maxOrNull()?.coerceAtLeast(1f) ?: 1f
        val slot = box.width() / names.size
        val w = (slot * 0.55f).coerceAtMost(30f)
        p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER; p.textSize = 7.5f
        names.forEachIndexed { i, name ->
            val x = box.left + slot * i + slot / 2
            val v = values[i]
            val h = if (v == null) 0f else (v / top * (box.height() - 26f)).coerceAtLeast(2f)
            p.color = if (i == mine) TEAL else Color.parseColor("#94A3B8")
            if (v != null) c.drawRect(x - w / 2, box.bottom - 12f - h, x + w / 2, box.bottom - 12f, p)
            p.typeface = if (i == mine) g.BOLD else g.REG; p.color = g.INK
            c.drawText(v?.let(show) ?: "–", x, box.bottom - 15f - h, p)
            p.color = g.MUTED
            c.drawText(name, x, box.bottom - 2f, p)
        }
        p.textAlign = Paint.Align.LEFT
    }
}
