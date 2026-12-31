package com.pulsehrv.app.mobile.report

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.PdfReportGenerator
import com.pulsehrv.app.mobile.PdfReportGenerator.Tile
import com.pulsehrv.app.mobile.insights.SleepTrend
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** 30 or 60 nights: a line for every night, then the heart, HRV and bed and wake times day by day. */
object SleepPeriodPdf {
    private const val PER_PAGE = 30
    private val STAGES = listOf("Deep" to Color.parseColor("#1E3A8A"), "REM" to Color.parseColor("#6366F1"),
        "Light" to Color.parseColor("#93C5FD"), "Awake" to Color.parseColor("#FCA5A5"))

    class Night(val day: Long, val start: Long?, val end: Long?, val stages: Map<String, Long>, val asleepMin: Long?, val low: Int?, val average: Int?, val hrv: Float?)

    /** Gathers [days] nights ending today. The heart is read from Health Connect one night at a time. */
    suspend fun nights(context: Context, sessions: List<MeasurementSession>, days: Int, now: Long): List<Night> {
        val sleeps = HealthConnectRepository.sleep.value
        val bySpan = sleeps.associateBy { ReportFacts.Span(it.start, it.end) }
        return ReportFacts.nights(bySpan.keys.toList(), now, days).map { (day, span) ->
            val s = span?.let { bySpan[it] }
            val heart = if (s == null) emptyList() else HealthConnectRepository.heartRate(context, s.start, s.end).map { it.second }
            val hrv = if (s == null) null else sessions.filter { it.timestamp in s.start..s.end && !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }
                .map { it.rmssdStandard }.average().takeIf { !it.isNaN() }?.toFloat()
            Night(day, s?.start, s?.end, s?.stages.orEmpty(), s?.let(SleepTrend::asleepMinutes), heart.minOrNull(), heart.average().takeIf { !it.isNaN() }?.roundToInt(), hrv)
        }
    }

    suspend fun share(context: Context, sessions: List<MeasurementSession>, days: Int) {
        try {
            val now = System.currentTimeMillis()
            val list = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { nights(context, sessions, days, now) }
            PdfReportGenerator.loadLogo(context)
            val doc = PdfDocument()
            var page: PdfDocument.Page? = null; var no = 0
            draw(list, pages(days)) {
                page?.let { doc.finishPage(it) }
                doc.startPage(PdfDocument.PageInfo.Builder(PdfReportGenerator.PAGE_W, PdfReportGenerator.PAGE_H, ++no).create()).also { page = it }.canvas
            }
            page?.let { doc.finishPage(it) }
            val name = "PulseHRV_Sleep_${days}nights_${PdfReportGenerator.fileDayFmt.format(Date(now))}.pdf"
            PdfReportGenerator.saveAndPresentPdf(context, doc, name, "Sleep report ready", "Saved to Downloads/PulseHRV/$name")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Toast.makeText(context, "Could not create the PDF: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun pages(days: Int) = (days + PER_PAGE - 1) / PER_PAGE + 1

    fun draw(list: List<Night>, total: Int, newPage: () -> Canvas) {
        val g = PdfReportGenerator
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val date = SimpleDateFormat("EEE d MMM", Locale.getDefault()); val short = SimpleDateFormat("d MMM", Locale.getDefault())
        val range = "${short.format(Date(list.first().day))} to ${short.format(Date(list.last().day))}"
        val title = "Sleep report · ${list.size} nights"
        val longest = list.mapNotNull { n -> STAGES.sumOf { n.stages[it.first] ?: 0L }.takeIf { it > 0 } ?: n.asleepMin }.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        var no = 0
        // Newest first, as in History.
        list.reversed().chunked(PER_PAGE).forEach { part ->
            val c = newPage(); no++
            var y = g.header(c, p, title, range, "${list.count { it.asleepMin != null }} nights with sleep recorded", first = no == 1)
            if (no == 1) {
                val slept = list.mapNotNull { it.asleepMin }; val low = list.mapNotNull { it.low }; val hrv = list.mapNotNull { it.hrv }
                fun over(n: Int) = "over $n nights"
                y = g.tileRow(c, p, listOf(
                    Tile("Average sleep", slept.average().takeIf { !it.isNaN() }?.roundToInt()?.let { "${it / 60} h ${it % 60} m" } ?: "–", over(slept.size)),
                    Tile("Lowest heart, average", low.average().takeIf { !it.isNaN() }?.let { "${it.roundToInt()} bpm" } ?: "–", over(low.size)),
                    Tile("Night HRV", hrv.average().takeIf { !it.isNaN() }?.let { "${it.roundToInt()} ms" } ?: "–", over(hrv.size))
                ), y) + 12f
            }
            y = g.sectionTitle(c, p, "Night by night", y)
            val x = floatArrayOf(g.M, g.M + 70f, g.M + 340f, g.M + 385f, g.M + 430f, g.M + 472f)
            p.typeface = g.BOLD; p.textSize = 7.5f; p.color = g.MUTED; p.style = Paint.Style.FILL
            listOf("NIGHT", "STAGES", "LOW", "AVG", "HRV", "SLEPT").forEachIndexed { i, h -> c.drawText(h, x[i], y + 8f, p) }
            y += 12f
            val row = ((g.FOOTER_Y - 24f - y) / PER_PAGE).coerceAtMost(19f)
            part.forEach { n ->
                val base = y + row / 2 + 3f
                p.typeface = g.REG; p.textSize = 8.5f; p.color = g.INK
                c.drawText(date.format(Date(n.day)), x[0], base, p)
                if (n.asleepMin == null) { p.color = g.MUTED; c.drawText("No sleep recorded", x[1], base, p) }
                else {
                    var sx = x[1]; val width = 258f
                    val drawn = STAGES.filter { (n.stages[it.first] ?: 0L) > 0 }
                    if (drawn.isEmpty()) { p.color = g.MUTED; c.drawRect(sx, y + 3f, sx + width * n.asleepMin / longest, y + row - 3f, p) }
                    drawn.forEach { (k, col) ->
                        val w = width * (n.stages[k] ?: 0L) / longest
                        p.color = col; c.drawRect(sx, y + 3f, sx + w, y + row - 3f, p); sx += w
                    }
                }
                p.color = g.INK
                c.drawText(n.low?.toString() ?: "–", x[2], base, p)
                c.drawText(n.average?.toString() ?: "–", x[3], base, p)
                c.drawText(n.hrv?.let { "${it.roundToInt()}" } ?: "–", x[4], base, p)
                c.drawText(n.asleepMin?.let { "${it / 60}:${"%02d".format(it % 60)}" } ?: "–", x[5], base, p)
                y += row
                p.color = g.LINE; c.drawRect(g.M, y, g.M + g.CW, y + 0.5f, p)
            }
            var kx = g.M
            p.textSize = 7.5f
            STAGES.forEach { (name, col) ->
                p.color = col; c.drawRect(kx, y + 6f, kx + 10f, y + 12f, p)
                p.color = g.MUTED; c.drawText(name, kx + 14f, y + 12f, p); kx += 60f
            }
            c.drawText("Heart in bpm, HRV in ms.", kx, y + 12f, p)
            g.footer(c, p, no, total)
        }

        val c = newPage(); no++
        var y = g.header(c, p, title, range, "Day by day", first = false)
        val first = short.format(Date(list.first().day)); val last = short.format(Date(list.last().day))
        y = TrendGraph.draw(c, p, "Heart rate during sleep, bpm", listOf(
            TrendGraph.Line("Lowest", g.BLUE, list.map { it.low?.toFloat() }),
            TrendGraph.Line("Average", g.LOW, list.map { it.average?.toFloat() })), first, last, y, 130f)
        y = TrendGraph.draw(c, p, "Hours asleep", listOf(TrendGraph.Line("Asleep", g.ACCENT, list.map { n -> n.asleepMin?.let { it / 60f } })), first, last, y, 100f) { "%.1f h".format(it) }
        y = TrendGraph.draw(c, p, "Night HRV, ms", listOf(TrendGraph.Line("RMSSD", g.ACCENT, list.map { it.hrv })), first, last, y, 100f)
        // Hours counted from 6 pm, so that a bedtime before midnight and one after it stay in order.
        fun fromSix(t: Long?) = t?.let { Calendar.getInstance().apply { timeInMillis = it }.let { c -> ((c.get(Calendar.HOUR_OF_DAY) + 6) % 24) + c.get(Calendar.MINUTE) / 60f } }
        fun clock(v: Float) = (((v + 18f) % 24f) * 60).roundToInt().let { "%02d:%02d".format(it / 60 % 24, it % 60) }
        TrendGraph.draw(c, p, "Bed and wake times", listOf(
            TrendGraph.Line("Fell asleep", g.BLUE, list.map { fromSix(it.start) }),
            TrendGraph.Line("Woke", g.MID, list.map { fromSix(it.end) })), first, last, y, 100f, ::clock)
        g.footer(c, p, no, total)
    }
}
