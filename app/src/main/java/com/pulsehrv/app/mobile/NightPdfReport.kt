package com.pulsehrv.app.mobile

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import com.pulsehrv.app.mobile.PdfReportGenerator.ACCENT
import com.pulsehrv.app.mobile.PdfReportGenerator.BODY
import com.pulsehrv.app.mobile.PdfReportGenerator.BOLD
import com.pulsehrv.app.mobile.PdfReportGenerator.CW
import com.pulsehrv.app.mobile.PdfReportGenerator.GOOD
import com.pulsehrv.app.mobile.PdfReportGenerator.INK
import com.pulsehrv.app.mobile.PdfReportGenerator.LINE
import com.pulsehrv.app.mobile.PdfReportGenerator.LOW
import com.pulsehrv.app.mobile.PdfReportGenerator.M
import com.pulsehrv.app.mobile.PdfReportGenerator.MID
import com.pulsehrv.app.mobile.PdfReportGenerator.MUTED
import com.pulsehrv.app.mobile.PdfReportGenerator.PAGE_H
import com.pulsehrv.app.mobile.PdfReportGenerator.PAGE_W
import com.pulsehrv.app.mobile.PdfReportGenerator.PANEL
import com.pulsehrv.app.mobile.PdfReportGenerator.REG
import com.pulsehrv.app.mobile.PdfReportGenerator.Tile
import com.pulsehrv.app.mobile.insights.NightInsight
import com.pulsehrv.app.mobile.insights.ReadingScores
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Night Insight as a PDF, same look as the day report: verdict, key numbers, HRV through the night,
 * Samsung sleep stages, rest vs alert, last 7 nights, then the night's readings.
 * Kept in its own file so PdfReportGenerator (already over 800 lines) does not grow.
 */
object NightPdfReport {

    private val nightFmt = SimpleDateFormat("EEE d MMM", Locale.getDefault())
    private val hourFmt = SimpleDateFormat("h a", Locale.getDefault())
    private val dayShort = SimpleDateFormat("EEE", Locale.getDefault())
    private val fileFmt = SimpleDateFormat("yyyyMMdd", Locale.getDefault())

    fun generate(context: Context, n: NightInsight.Summary, readings: List<MeasurementSession>): File? = try {
        val all = PdfReportGenerator.countedSessions(context)
        val b = ReadingInsights.baseline(all, n.day + 12 * 3600_000L)
        PdfReportGenerator.loadLogo(context)
        val doc = PdfDocument()
        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
        draw(page.canvas, n, readings.sortedBy { it.timestamp }, b) {
            doc.finishPage(page)
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, ++pageNo).create())
            page.canvas
        }
        doc.finishPage(page)
        val name = "PulseHRV_Night_${fileFmt.format(Date(n.day))}.pdf"
        PdfReportGenerator.saveAndPresentPdf(context, doc, name, "Night report ready", "Saved to Downloads/PulseHRV/$name")
    } catch (e: Exception) {
        e.printStackTrace()
        Toast.makeText(context, "Could not create the PDF: ${e.message}", Toast.LENGTH_LONG).show()
        null
    }

    private fun toneInt(t: NightInsight.Tone) = when (t) {
        NightInsight.Tone.GOOD -> GOOD; NightInsight.Tone.MID -> MID; NightInsight.Tone.LOW -> LOW; NightInsight.Tone.NONE -> INK
    }

    internal fun draw(first: Canvas, n: NightInsight.Summary, readings: List<MeasurementSession>, b: ReadingInsights.Baseline, newPage: () -> Canvas) {
        var c = first
        val g = PdfReportGenerator
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val nightName = "Night of ${nightFmt.format(Date(n.day - 24 * 3600_000L))} → ${nightFmt.format(Date(n.day))}"
        var y = g.header(c, p, "Night HRV report", nightName, "${n.goodCount} clean night readings")

        y = g.paragraph(c, p, n.title, M, y, CW, 17f, toneInt(n.tone), bold = true) + 4f
        y = g.paragraph(c, p, n.text, M, y, CW, 10f, BODY) + 10f

        y = g.tileRow(c, p, listOf(
            Tile("Asleep", n.sleep?.let { NightInsight.hm(it.asleepMinutes) } ?: "–", if (n.sleep != null) "from watch" else "no sleep data"),
            Tile("Night HRV", n.avgRmssd?.let { "${it.roundToInt()} ms" } ?: "–", (if (n.strapLed) listOfNotNull("strap", n.watchRmssd?.let { "watch ${it.roundToInt()}" }).joinToString(", ") else n.pctVsNormal?.let { "${if (it >= 0) "+$it" else "$it"}% vs normal night" } ?: "normal after 3 nights")),
            Tile("Lowest HR", n.lowestHr?.let { "$it bpm" } ?: "–", if (n.strapLed) listOfNotNull("strap", n.watchLowestHr?.let { "watch $it" }).joinToString(", ") else "during the night"),
            Tile("HRV score", n.avgRmssd?.let { ReadingScores.hrvScore(it) }?.let { "$it / 100" } ?: "–", "0–100 scale")
        ), y) + 16f

        y = g.sectionTitle(c, p, "HRV through the night", y)
        y = nightChart(c, p, RectF(M, y, M + CW, y + 150f), n) + 6f
        y = g.paragraph(c, p, when (n.trend) {
            NightInsight.Trend.RISING -> "The line rises: the body moved into repair mode as the night went on."
            NightInsight.Trend.FALLING -> "The line falls: recovery faded later in the night."
            NightInsight.Trend.FLAT -> "A steady line: recovery was even through the night."
            NightInsight.Trend.UNKNOWN -> "Each dot is one automatic reading; more night readings make the trend clearer."
        } + if (n.normalNightRmssd != null) " Shaded band: your normal night (±10%)." else "", M, y, CW, 9.5f, BODY) + 10f

        n.sleep?.let { sl ->
            y = g.sectionTitle(c, p, "Sleep · from watch", y)
            val stages = listOf("Deep", "REM", "Light", "Awake").mapNotNull { k -> sl.stages[k]?.let { "$k ${NightInsight.hm(it)}" } }.joinToString(" · ")
            y = g.paragraph(c, p, "In bed ${hourFmt.format(Date(sl.start))} – ${hourFmt.format(Date(sl.end))}, asleep ${NightInsight.hm(sl.asleepMinutes)}." +
                if (stages.isNotEmpty()) " $stages." else "", M, y, CW, 10f, BODY) + 2f
            if (sl.stages.isNotEmpty()) y = g.sleepBar(c, p, sl.stages, y) + 10f
        }

        y = g.sectionTitle(c, p, "Sleep length: this night against the 6 before", y)
        val week = com.pulsehrv.app.mobile.report.ReportFacts.nights(HealthConnectRepository.sleep.value.map { com.pulsehrv.app.mobile.report.ReportFacts.Span(it.start, it.end) }, n.day, 7)
        val minutes = week.map { (_, s) -> s?.let { span -> HealthConnectRepository.sleep.value.firstOrNull { it.start == span.start && it.end == span.end }?.let(com.pulsehrv.app.mobile.insights.SleepTrend::asleepMinutes) } }
        val any = minutes.any { it != null }
        if (any) com.pulsehrv.app.mobile.report.PdfChrome.bars(c, p, RectF(M, y, M + CW, y + 90f), week.map { dayShort.format(Date(it.first)) }, minutes.map { it?.toFloat() }, 6) {
            "${it.toInt() / 60}:${"%02d".format(it.toInt() % 60)}"
        }
        y = g.paragraph(c, p, com.pulsehrv.app.mobile.report.ReportFacts.placeInWeek(minutes) ?: "No sleep recorded for this night, so it cannot be compared.", M, if (any) y + 94f else y, CW, 10f, BODY) + 10f

        g.footer(c, p, 1, 2)
        c = newPage()
        y = g.header(c, p, "Night HRV report", nightName, "continued", first = false)

        n.restPct?.let { rest ->
            y = g.sectionTitle(c, p, "Rest vs alert balance", y)
            p.style = Paint.Style.FILL
            p.color = GOOD; c.drawRect(M, y, M + CW * rest / 100f, y + 10f, p)
            p.color = MID; c.drawRect(M + CW * rest / 100f, y, M + CW, y + 10f, p)
            y = g.paragraph(c, p, "Rest $rest% · Alert ${100 - rest}%. ${ReadingScores.balanceSentence(rest)}", M, y + 16f, CW, 9.5f, BODY) + 10f
        }

        y = g.sectionTitle(c, p, "Last 7 nights · night HRV", y)
        y = weekBars(c, p, RectF(M, y, M + CW, y + 80f), n.last7) + 12f

        // Every reading is printed: what does not fit goes on to further pages.
        val total = if (readings.size > 25) 0 else 2
        var no = 2
        var left = readings
        while (left.isNotEmpty()) {
            val rows = ((PdfReportGenerator.FOOTER_Y - 24f - y - 36f) / 17f).toInt()
            if (rows < 1) {
                g.footer(c, p, no++, total)
                c = newPage()
                y = g.header(c, p, "Night HRV report", nightName, "continued", first = false)
                continue
            }
            y = g.sectionTitle(c, p, "Night readings", y)
            y = g.logTable(c, p, left.take(rows), b, y) + 8f
            left = left.drop(rows)
        }
        g.footer(c, p, no, total)
    }

    private fun nightChart(c: Canvas, p: Paint, box: RectF, n: NightInsight.Summary): Float {
        p.style = Paint.Style.FILL; p.color = PANEL
        c.drawRoundRect(box, 8f, 8f, p)
        val plot = RectF(box.left + 32f, box.top + 12f, box.right - 12f, box.bottom - 20f)
        val good = n.points.filter { !it.lowQuality && it.rmssd > 0f }
        if (good.isEmpty()) {
            p.typeface = REG; p.textSize = 9f; p.color = MUTED
            c.drawText("No night readings to chart.", plot.left, plot.centerY(), p)
            return box.bottom
        }
        val vals = good.map { it.rmssd } + listOfNotNull(n.watchNormal?.times(1.1f), n.watchNormal?.times(0.9f))
        val lo = (vals.min() * 0.85f); val hi = vals.max() * 1.15f
        fun x(t: Long) = plot.left + ((t - n.windowStart).toFloat() / (n.windowEnd - n.windowStart)).coerceIn(0f, 1f) * plot.width()
        fun yv(v: Float) = plot.bottom - (v - lo) / (hi - lo).coerceAtLeast(0.001f) * plot.height()
        n.watchNormal?.let { nv ->
            p.color = PdfReportGenerator.BAND
            c.drawRect(plot.left, yv(nv * 1.1f), plot.right, yv(nv * 0.9f), p)
        }
        p.color = LINE; p.strokeWidth = 1f
        c.drawLine(plot.left, plot.bottom, plot.right, plot.bottom, p)
        p.typeface = REG; p.textSize = 8f; p.color = MUTED
        c.drawText("${hi.roundToInt()}", box.left + 6f, plot.top + 6f, p)
        c.drawText("${lo.roundToInt()}", box.left + 6f, plot.bottom, p)
        c.drawText(hourFmt.format(Date(n.windowStart)), plot.left, box.bottom - 6f, p)
        p.textAlign = Paint.Align.RIGHT
        c.drawText(hourFmt.format(Date(n.windowEnd)), plot.right, box.bottom - 6f, p)
        p.textAlign = Paint.Align.LEFT
        p.color = ACCENT; p.strokeWidth = 2f
        for (i in 1 until good.size) c.drawLine(x(good[i - 1].time), yv(good[i - 1].rmssd), x(good[i].time), yv(good[i].rmssd), p)
        good.forEach { c.drawCircle(x(it.time), yv(it.rmssd), 3f, p) }
        return box.bottom
    }

    private fun weekBars(c: Canvas, p: Paint, box: RectF, bars: List<NightInsight.NightBar>): Float {
        val max = bars.mapNotNull { it.rmssd }.maxOrNull() ?: 1f
        val slot = box.width() / bars.size
        p.typeface = REG; p.textSize = 8f; p.textAlign = Paint.Align.CENTER; p.style = Paint.Style.FILL
        bars.forEachIndexed { i, b ->
            val cx = box.left + slot * i + slot / 2
            val h = ((b.rmssd ?: 0f) / max * (box.height() - 28f)).coerceAtLeast(2f)
            p.color = if (b.rmssd == null) LINE else toneInt(b.tone)
            c.drawRect(cx - 12f, box.bottom - 16f - h, cx + 12f, box.bottom - 16f, p)
            p.color = MUTED
            c.drawText(dayShort.format(Date(b.day)), cx, box.bottom - 4f, p)
            b.rmssd?.let { p.color = INK; c.drawText("${it.roundToInt()}", cx, box.bottom - 20f - h, p) }
        }
        p.textAlign = Paint.Align.LEFT
        return box.bottom
    }
}
