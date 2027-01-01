package com.pulsehrv.app.mobile

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * PDF reports, written in the same words and against the same personal normal ranges as the app.
 *
 *  - Reading report (1 page): verdict and Energy score first, the plain-language summary and the
 *    recommended step, then every metric against your normal range, what each one means, and how
 *    trustworthy the reading was.
 *  - Daily report (2+ pages): the day's verdict, key figures, night recovery, sleep and workouts
 *    from Health Connect, daytime and the recommendation on page 1 with the RMSSD curve; trend
 *    charts and the full reading log after.
 */
object PdfReportGenerator {

    internal const val PAGE_W = 595
    internal const val PAGE_H = 842
    internal const val M = 36f
    internal const val CW = PAGE_W - 2 * M
    internal const val FOOTER_Y = 806f

    internal val INK = Color.parseColor("#0F172A")
    internal val BODY = Color.parseColor("#334155")
    internal val MUTED = Color.parseColor("#64748B")
    internal val LINE = Color.parseColor("#E2E8F0")
    internal val PANEL = Color.parseColor("#F8FAFC")
    internal val ACCENT = Color.parseColor("#0D9488")
    internal val BAND = Color.parseColor("#D1FAE5")
    internal val GOOD = Color.parseColor("#15803D")
    internal val MID = Color.parseColor("#B45309")
    internal val LOW = Color.parseColor("#B91C1C")
    internal val BLUE = Color.parseColor("#0284C7")
    private val GREY_DOT = Color.parseColor("#94A3B8")

    internal val REG = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    internal val BOLD = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)

    internal val dayFmt = SimpleDateFormat("EEEE d MMMM yyyy", Locale.getDefault())
    internal val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
    private val hhmm = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val fileTimeFmt = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
    internal val fileDayFmt = SimpleDateFormat("yyyyMMdd", Locale.getDefault())

    internal fun toneColor(t: ReadingInsights.Tone) = when (t) {
        ReadingInsights.Tone.GOOD -> GOOD
        ReadingInsights.Tone.MID -> MID
        ReadingInsights.Tone.LOW -> LOW
    }

    /** Workouts, for the report being made. */
    private var tableWorkouts: List<Pair<Long, Long>> = emptyList()

    internal fun allSessions() = MeasurementHistoryRepository.sessions.value
    /** Without the readings taken while breathing: what "your normal" and night figures are worked out from. */
    internal fun countedSessions(context: Context): List<MeasurementSession> {
        val practices = com.pulsehrv.app.mobile.pranayama.PracticeStore(context).data.value.history
        return allSessions().filterNot { com.pulsehrv.app.mobile.insights.PracticeReadings.isDuring(it, practices) }
    }

    // ============================================================================ Reading report

    fun generateAndShareReport(
        context: Context,
        session: MeasurementSession,
        /** Open the PDF at once, without saving a copy in Downloads. */
        viewOnly: Boolean = false
    ): File? = try {
        loadLogo(context)
        val doc = PdfDocument()
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create())
        val ibis = kotlinx.coroutines.runBlocking { MeasurementHistoryRepository.loadIbis(session.id) }
        pageNote = com.pulsehrv.app.mobile.ui.common.readingNote(context, session)?.full
        drawReadingPage(page.canvas, session, ReadingInsights.baseline(countedSessions(context), session.timestamp), ibis, ReadingRecalc.currentSetting(context).first,
            com.pulsehrv.app.mobile.insights.PracticeReadings.isDuring(session, com.pulsehrv.app.mobile.pranayama.PracticeStore(context).data.value.history),
            countedSessions(context)) {
            doc.finishPage(page)
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 2).create())
            page.canvas
        }
        doc.finishPage(page)
        val name = "PulseHRV_Reading_${fileTimeFmt.format(Date(session.timestamp))}.pdf"
        if (viewOnly) File(File(context.filesDir, "reports").apply { mkdirs() }, name).also { f -> FileOutputStream(f).use { doc.writeTo(it) }; doc.close(); viewPdfFile(context, f) }
        else saveAndPresentPdf(context, doc, name, "Reading report ready", "Saved to Downloads/PulseHRV/$name")
    } catch (e: Exception) {
        e.printStackTrace()
        Toast.makeText(context, "Could not create the PDF: ${e.message}", Toast.LENGTH_LONG).show()
        null
    }

    private var pageNote: String? = null

    internal fun drawReadingPage(first: Canvas, s: MeasurementSession, b: ReadingInsights.Baseline, ibis: SessionIbiEntity?, tolerance: Double, duringBreathing: Boolean,
                                others: List<MeasurementSession>, newPage: () -> Canvas) {
        var c = first
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val state = ReadingInsights.state(s, b)
        val q = ReadingInsights.quality(s)
        val ts = Date(s.timestamp)

        var y = header(c, p, "HRV reading report", "${dayFmt.format(ts)} · ${timeFmt.format(ts)}",
            "${s.getTriggerLabel()} · ${s.durationSeconds / 60} min · ${q.short}")

        // Verdict row: Energy ring + state + one-line headline.
        val ringCx = M + 44f; val ringCy = y + 44f
        val tone = if (duringBreathing) MUTED else toneColor(state.tone)
        if (!duringBreathing) drawRing(c, p, ringCx, ringCy, 38f, s.energyWelltory, tone)
        val tx = if (duringBreathing) M else M + 104f
        p.typeface = BOLD; p.textSize = 20f; p.color = tone
        c.drawText(if (duringBreathing) "During breathing" else state.title, tx, y + 26f, p)
        p.typeface = REG; p.textSize = 11f; p.color = BODY
        val ref = b.referenceFor(s)
        val d = ReadingInsights.pct(s.rmssdStandard, ref.range.mid)
        val against = if (duringBreathing) "" else " (${signed(d)} vs ${refWord(b)})"
        c.drawText("RMSSD ${s.rmssdStandard.roundToInt()} ms$against · Heart rate ${s.heartRateAvg} bpm · Stress ${s.stressBaevsky}%", tx, y + 46f, p)
        p.textSize = 9.5f; p.color = MUTED
        if (!duringBreathing) c.drawText("Energy score ${s.energyWelltory}/100: 70+ ready · 40–70 moderate · under 40 take it easy", tx, y + 64f, p)
        y += 98f

        y = sectionTitle(c, p, "Summary", y)
        pageNote?.let { y = paragraph(c, p, it, M, y, CW, 10.5f, INK) + 4f }
        y = paragraph(c, p, if (duringBreathing) com.pulsehrv.app.mobile.insights.PracticeReadings.NO_VERDICT else ReadingInsights.executiveSummary(s, b), M, y, CW, 10.5f, BODY) + 8f

        if (!duringBreathing) y = callout(c, p, "Recommended", ReadingInsights.recommendation(state), y) + 14f

        // The day so far, ending at this reading.
        y = sectionTitle(c, p, "Your day up to this reading", y)
        val dayStart = startOfDay(s.timestamp)
        val soFar = others.filter { it.id != s.id && it.timestamp in dayStart..s.timestamp && !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }
        y = com.pulsehrv.app.mobile.report.DayGraph.draw(c, p, RectF(M, y, M + CW, y + 96f), dayStart,
            (soFar + listOf(s).filter { it.rmssdStandard > 0f }).map { it.timestamp to it.rmssdStandard },
            if (duringBreathing) 0f to 0f else ref.range.low to ref.range.high, mine = s.timestamp) + 8f

        // Metrics vs personal normal.
        y = sectionTitle(c, p, "Your numbers against your normal range", y)
        val rows = listOf(
            Metric("Heart rate", s.heartRateAvg.toFloat(), b.hr, "bpm", "%.0f", lowerIsBetter = true),
            Metric("Recovery · RMSSD", s.rmssdStandard, ref.range.mid, "ms", "%.0f", band = ref.range.low to ref.range.high),
            Metric("Variability · SDNN", s.sdnnStandard, b.sdnn, "ms", "%.0f"),
            Metric("Rhythm · pNN50", s.pnn50Standard, b.pnn50, "%", "%.0f", zeroValid = true),
            Metric("Stress load", s.stressBaevsky.toFloat(), b.stress, "%", "%.0f", lowerIsBetter = true, bandKey = "Stress"),
            Metric("Stress index · Baevsky SI", s.baevskySi, b.si, "", "%.0f", lowerIsBetter = true, bandKey = "SI"),
            Metric("Breathing rate", s.breathingRateAvg, b.breathing, "/min", "%.1f", bandKey = "Breathing"),
            Metric("Balance · LF/HF", s.lfHfRatio, 0f, "", "%.2f"),
            // Poincaré widths from the stored RMSSD/SDNN (Brennan 2001): SD1 = RMSSD/√2, SD2 = √(2·SDNN² − SD1²).
            Metric("Poincaré · SD1", sd1(s.rmssdStandard), sd1(b.rmssd), "ms", "%.0f"),
            Metric("Poincaré · SD2", sd2(s.sdnnStandard, s.rmssdStandard), sd2(b.sdnn, b.rmssd), "ms", "%.0f")
        )
        y = metricTable(c, p, rows, b, y, judged = !duringBreathing) + 14f

        footer(c, p, 1, 2)
        c = newPage()
        y = header(c, p, "HRV reading report", "Reading of ${dayFmt.format(ts)}", timeFmt.format(ts), first = false)

        // Real beat-to-beat intervals (only for readings stored with their beats).
        if (ibis != null) {
            val beats = ReadingRecalc.parse(ibis.raw)
            val kept = ReadingRecalc.filter(ibis, tolerance).cleaned.map { it.seq }.toSet()
            y = tachogram(c, p, beats.map { it.seq to it.ibiMs }, kept, y) + 12f
        }

        // What each number means (compact).
        y = sectionTitle(c, p, "What the numbers mean", y)
        val notes = ReadingInsights.parameterNotes(s, b)
        val colW = (CW - 16f) / 2f
        var leftY = y; var rightY = y
        notes.forEachIndexed { i, n ->
            val x = if (i % 2 == 0) M else M + colW + 16f
            var yy = if (i % 2 == 0) leftY else rightY
            p.typeface = BOLD; p.textSize = 9f; p.color = INK
            c.drawText(n.name, x, yy + 9f, p)
            yy = paragraph(c, p, "${n.whatItIs} ${n.objective}", x, yy + 13f, colW, 8.3f, BODY) + 6f
            if (i % 2 == 0) leftY = yy else rightY = yy
        }
        y = maxOf(leftY, rightY) + 6f

        // Quality and reference.
        if (y < FOOTER_Y - 40f) {
            p.typeface = BOLD; p.textSize = 9f; p.color = INK
            c.drawText("Reading quality: ${q.label}", M, y + 9f, p)
            y = paragraph(c, p, q.explain + " " + baselineNote(b), M, y + 13f, CW, 8.5f, MUTED)
        }
        footer(c, p, 2, 2)
    }

    // ============================================================================ Daily report

    fun generateFullDaySummaryReport(
        context: Context,
        todaySessions: List<MeasurementSession>,
        @Suppress("UNUSED_PARAMETER") currentPacket: TelemetryPacket? = null
    ): File? = try {
        tableWorkouts = com.pulsehrv.app.mobile.ui.common.allWorkouts(context)
        val all = countedSessions(context)
        val dayStart = startOfDay(todaySessions.maxOfOrNull { it.timestamp } ?: System.currentTimeMillis())
        val b = ReadingInsights.baseline(all, dayStart + 24 * 3600_000L)
        val day = todaySessions.sortedBy { it.timestamp }
        loadLogo(context)
        val doc = PdfDocument()

        val logPages = ((day.size - LOG_ROWS_PAGE2).coerceAtLeast(0) + LOG_ROWS_MORE - 1) / LOG_ROWS_MORE
        val total = 2 + logPages

        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create())
        drawDayPage1(page.canvas, day, all, b, dayStart, total,
            com.pulsehrv.app.mobile.pranayama.PracticeStore(context).data.value.history.map { it.timestamp to it.timestamp + it.durationSec * 1000L })
        doc.finishPage(page)

        page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 2).create())
        drawDayPage2(page.canvas, day, b, dayStart, total)
        doc.finishPage(page)

        for (i in 0 until logPages) {
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 3 + i).create())
            val c = page.canvas
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            var y = header(c, p, "Daily HRV report · readings (continued)", dayFmt.format(Date(dayStart)), "", first = false)
            val from = LOG_ROWS_PAGE2 + i * LOG_ROWS_MORE
            logTable(c, p, day.subList(from, minOf(day.size, from + LOG_ROWS_MORE)), b, y)
            footer(c, p, 3 + i, total)
            doc.finishPage(page)
        }

        val name = "PulseHRV_Day_${fileDayFmt.format(Date(dayStart))}.pdf"
        saveAndPresentPdf(context, doc, name, "Daily report ready", "Saved to Downloads/PulseHRV/$name")
    } catch (e: Exception) {
        e.printStackTrace()
        Toast.makeText(context, "Could not create the PDF: ${e.message}", Toast.LENGTH_LONG).show()
        null
    }

    // ============================================================================ Period report

    private val shortDateTime = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
    private val rangeFmt = SimpleDateFormat("d MMM yyyy", Locale.getDefault())

    /** Cover with summary scores and learned insights, one section per metric, then every reading. */
    fun generatePeriodReport(context: Context, all: List<MeasurementSession>, days: Int): File? = try {
        tableWorkouts = com.pulsehrv.app.mobile.ui.common.allWorkouts(context)
        val now = System.currentTimeMillis()
        val b = ReadingInsights.baseline(all, now)
        val start = now - days * 24 * 3600_000L
        val rows = all.filter { it.timestamp in start..now }.sortedBy { it.timestamp }
        val metrics = PeriodReport.Metric.values().map { PeriodReport.stats(all, it, days, b, now) }
        val lastSleep = HealthConnectRepository.sleep.value.maxByOrNull { it.end }?.takeIf { it.end > now - 36 * 3600_000L }?.let { it.durationMin / 60f }
        val scores = PeriodReport.summaryScores(all, days, b, lastSleep, now)
        val learned = PersonalLearning.learn(all, HealthConnectRepository.sleep.value, HealthConnectRepository.workouts.value, now)
        val range = "${rangeFmt.format(Date(start))} to ${rangeFmt.format(Date(now))}"
        val perPage = 3
        val metricPages = (metrics.size + perPage - 1) / perPage
        val logPages = (rows.size + LOG_ROWS_MORE - 1) / LOG_ROWS_MORE
        val total = 3 + metricPages + logPages
        loadLogo(context)
        val doc = PdfDocument()
        var n = 1
        val title = "$days-day HRV report"

        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, n).create())
        run {
            val c = page.canvas; val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val list = com.pulsehrv.app.mobile.report.WeekDaysPage.days(context, all, now, days)
            var y = header(c, p, title, range, "${rows.size} readings")
            y = paragraph(c, p, com.pulsehrv.app.mobile.report.WeekDaysPage.verdict(list, rows, all.filter { it.timestamp in (start - days * 24 * 3600_000L) until start }), M, y, CW, 14f, INK, bold = true) + 12f
            y = sectionTitle(c, p, "Each day at a glance", y)
            com.pulsehrv.app.mobile.report.WeekDaysPage.draw(c, p, list, y)
            footer(c, p, n, total)
        }
        doc.finishPage(page)
        n++
        page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, n).create())
        run {
            val c = page.canvas; val p = Paint(Paint.ANTI_ALIAS_FLAG)
            var y = header(c, p, title, range, "${rows.size} readings · ${rows.count { !it.isLowQuality && !it.isExercise }} used", first = false)
            y = sectionTitle(c, p, "Summary scores", y)
            if (scores != null) {
                y = tileRow(c, p, scores.map { Tile(it.name, "${it.value} / 100", when { it.value >= 75 -> "Strong"; it.value >= 55 -> "Fair"; else -> "Low" }) }, y) + 10f
                scores.forEach { y = paragraph(c, p, it.line, M, y, CW, 10f, BODY) }
            } else y = paragraph(c, p, "No clean readings in this period.", M, y, CW, 10f, MUTED)
            y += 10f
            y = sectionTitle(c, p, "At a glance", y)
            metrics.forEach { st ->
                val v = st.verdict
                p.typeface = BOLD; p.textSize = 10f; p.color = INK
                c.drawText(st.metric.label, M, y + 10f, p)
                p.color = v?.let { toneColor(it.tone) } ?: MUTED
                c.drawText(v?.word ?: "-", M + 150f, y + 10f, p)
                p.typeface = REG; p.color = BODY
                c.drawText((st.average?.let { PeriodReport.fmt(it) + " " + st.metric.unit } ?: "-") +
                    (st.changePct?.let { "   " + (if (it >= 0) "+$it%" else "$it%") + " vs previous $days days" } ?: ""), M + 210f, y + 10f, p)
                y += 16f
            }
            footer(c, p, n, total)
        }
        doc.finishPage(page)
        n++
        page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, n).create())
        run {
            val c = page.canvas; val p = Paint(Paint.ANTI_ALIAS_FLAG)
            var y = header(c, p, title, range, "", first = false)
            y = sectionTitle(c, p, "What PulseHRV has learned about you", y)
            if (!learned.ready) y = paragraph(c, p, "Still learning: ${learned.daysCollected} of ${PersonalLearning.MIN_DAYS} days collected, ${learned.daysNeeded} more needed.", M, y, CW, 10f, BODY)
            else {
                learned.normalRange?.let { y = paragraph(c, p, "Your normal RMSSD: ${it.first.roundToInt()} to ${it.second.roundToInt()} ms.", M, y, CW, 10f, BODY) }
                (listOfNotNull(learned.outlook) + learned.insights).forEach { i ->
                    if (y > FOOTER_Y - 60f) return@forEach
                    y = paragraph(c, p, i.title, M, y + 4f, CW, 10f, toneColor(i.tone), bold = true)
                    y = paragraph(c, p, i.text, M, y, CW, 9.5f, BODY)
                }
            }
            footer(c, p, n, total)
        }
        doc.finishPage(page)

        metrics.chunked(perPage).forEach { chunk ->
            n++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, n).create())
            val c = page.canvas; val p = Paint(Paint.ANTI_ALIAS_FLAG)
            var y = header(c, p, "$title · by measure", range, "", first = false)
            chunk.forEach { st ->
                y = sectionTitle(c, p, st.metric.label + (st.verdict?.let { " · " + it.word } ?: ""), y)
                y = paragraph(c, p, st.metric.meaning, M, y, CW, 9f, MUTED)
                val box = RectF(M, y + 4f, M + CW, y + 134f)
                periodBars(c, p, box, st)
                y = box.bottom + 6f
                y = paragraph(c, p, st.sentence + (st.morningAverage?.let { " Morning average ${PeriodReport.fmt(it)} ${st.metric.unit}." } ?: ""), M, y, CW, 10f, BODY)
                y += 12f
            }
            footer(c, p, n, total)
            doc.finishPage(page)
        }

        rows.chunked(LOG_ROWS_MORE).forEachIndexed { i, part ->
            n++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, n).create())
            val c = page.canvas; val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val y = header(c, p, "$title · all readings" + if (i > 0) " (continued)" else "", range, "", first = false)
            logTable(c, p, part, b, y, withDate = true)
            footer(c, p, n, total)
            doc.finishPage(page)
        }

        val name = "PulseHRV_${days}days_${fileDayFmt.format(Date(now))}.pdf"
        saveAndPresentPdf(context, doc, name, "$days-day report ready", "Saved to Downloads/PulseHRV/$name")
    } catch (e: Exception) {
        e.printStackTrace()
        Toast.makeText(context, "Could not create the PDF: ${e.message}", Toast.LENGTH_LONG).show()
        null
    }

    /** Bars coloured by verdict with a dashed average line and the best/lowest values labelled. */
    private fun periodBars(c: Canvas, p: Paint, box: RectF, st: PeriodReport.MetricStats) {
        p.style = Paint.Style.FILL; p.color = PANEL
        c.drawRoundRect(box, 8f, 8f, p)
        val pts = st.points
        val plot = RectF(box.left + 30f, box.top + 14f, box.right - 10f, box.bottom - 10f)
        if (pts.isEmpty()) {
            p.typeface = REG; p.textSize = 9f; p.color = MUTED
            c.drawText("No readings to chart.", plot.left, plot.centerY(), p); return
        }
        val hi = pts.maxOf { it.value } * 1.15f
        fun yv(v: Float) = plot.bottom - v / hi * plot.height()
        val slot = plot.width() / pts.size
        val w = (slot * 0.7f).coerceIn(1f, 18f)
        pts.forEachIndexed { i, pt ->
            p.color = toneColor(pt.tone)
            c.drawRect(plot.left + i * slot + (slot - w) / 2, yv(pt.value), plot.left + i * slot + (slot + w) / 2, plot.bottom, p)
        }
        p.typeface = REG; p.textSize = 7f; p.color = MUTED; p.textAlign = Paint.Align.RIGHT
        c.drawText(PeriodReport.fmt(hi / 1.15f), plot.left - 4f, yv(hi / 1.15f) + 2.5f, p)
        c.drawText("0", plot.left - 4f, plot.bottom, p)
        p.textAlign = Paint.Align.LEFT
        st.average?.let { a ->
            p.color = INK; p.strokeWidth = 1f
            var x = plot.left
            while (x < plot.right) { c.drawLine(x, yv(a), minOf(x + 5f, plot.right), yv(a), p); x += 9f }
        }
        p.typeface = BOLD; p.textSize = 7.5f; p.color = INK; p.textAlign = Paint.Align.CENTER
        listOf(st.best to "best ", st.worst to "low ").forEach { (pt, word) ->
            val i = pts.indexOf(pt); if (i < 0 || pts.size < 2) return@forEach
            c.drawText(word + PeriodReport.fmt(pt!!.value), plot.left + i * slot + slot / 2, (yv(pt.value) - 3f).coerceAtLeast(box.top + 9f), p)
        }
        p.textAlign = Paint.Align.LEFT
    }

    private const val LOG_ROWS_PAGE2 = 22
    private const val LOG_ROWS_MORE = 40

    internal fun drawDayPage1(
        c: Canvas, day: List<MeasurementSession>, all: List<MeasurementSession>,
        b: ReadingInsights.Baseline, dayStart: Long, total: Int, practices: List<Pair<Long, Long>>
    ) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val good = day.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }
        val low = day.count { it.isLowQuality }
        val night = com.pulsehrv.app.mobile.insights.nightSummary(all, b, HealthConnectRepository.sleep.value, dayStart)
        val brief = ReadingInsights.dailyBriefing(day, night, b, now = dayStart + 12 * 3600_000L)
        val sleep = night.sleep
        val workouts = HealthConnectRepository.workouts.value.filter { it.start in dayStart until dayStart + 24 * 3600_000L }

        var y = header(c, p, "Daily HRV report", dayFmt.format(Date(dayStart)),
            "${day.size} readings · ${good.size} used" + if (low > 0) " · $low low quality" else "")

        p.typeface = BOLD; p.textSize = 17f; p.color = INK
        y = paragraph(c, p, brief.headline, M, y, CW, 17f, INK, bold = true) + 10f

        // Key figures.
        val avgRm = good.map { it.rmssdStandard }.average().takeIf { !it.isNaN() }?.toFloat()
        val avgHr = good.map { it.heartRateAvg }.average().takeIf { !it.isNaN() }?.roundToInt()
        val avgSt = good.map { it.stressBaevsky }.average().takeIf { !it.isNaN() }?.roundToInt()
        val avgEn = good.map { it.energyWelltory }.average().takeIf { !it.isNaN() }?.roundToInt()
        val tiles = listOf(
            Tile("Energy", avgEn?.let { "$it" } ?: "–", "average /100"),
            Tile("RMSSD", avgRm?.let { "${it.roundToInt()} ms" } ?: "–", avgRm?.let { "${signed(ReadingInsights.pct(it, b.rmssd))} vs normal" } ?: ""),
            Tile("Heart rate", avgHr?.let { "$it bpm" } ?: "–", "normal ${b.hr.roundToInt()}"),
            Tile("Stress", avgSt?.let { "$it%" } ?: "–", "normal ${b.stress.roundToInt()}%"),
            Tile("Asleep", sleep?.let { "${it.asleepMinutes / 60} h ${it.asleepMinutes % 60} m" } ?: "–", sleep?.let { "in bed ${it.minutes / 60} h ${it.minutes % 60} m" } ?: "no data")
        )
        y = tileRow(c, p, tiles, y) + 16f

        y = sectionTitle(c, p, "Night recovery", y)
        y = paragraph(c, p, brief.night, M, y, CW, 10f, BODY) + 8f

        if (sleep != null || workouts.isNotEmpty()) {
            y = sectionTitle(c, p, "Sleep and exercise · Health Connect", y)
            sleep?.let { sl ->
                val stages = listOf("Light", "REM", "Deep", "Awake").mapNotNull { k -> sl.stages[k]?.let { "$k ${fmtMin(it)}" } }.joinToString(" · ")
                y = paragraph(c, p, "Asleep ${fmtMin(sl.asleepMinutes)}, in bed ${fmtMin(sl.minutes)}, ${timeFmt.format(Date(sl.start))} – ${timeFmt.format(Date(sl.end))}" +
                    if (stages.isNotEmpty()) ". $stages." else ".", M, y, CW, 10f, BODY) + 2f
                y = sleepBar(c, p, sl.stages, y) + 6f
            }
            workouts.sortedBy { it.start }.forEach { w ->
                y = paragraph(c, p, "${w.type}: ${timeFmt.format(Date(w.start))}, ${w.durationMin} min", M, y, CW, 10f, BODY) + 2f
            }
            y += 6f
        }

        y = sectionTitle(c, p, "Daytime", y)
        y = paragraph(c, p, brief.day, M, y, CW, 10f, BODY) + 8f

        y = callout(c, p, "Recommended", brief.recommended, y) + 14f

        val chartH = (FOOTER_Y - 30f - y - 18f).coerceAtMost(190f)
        if (chartH >= 80f) {
            y = sectionTitle(c, p, "Your day on one line: HRV (RMSSD), ms", y)
            val blocks = listOfNotNull(sleep?.let { com.pulsehrv.app.mobile.report.DayGraph.Block(it.start, it.end, com.pulsehrv.app.mobile.report.DayGraph.Kind.SLEEP) }) +
                workouts.map { com.pulsehrv.app.mobile.report.DayGraph.Block(it.start, it.end, com.pulsehrv.app.mobile.report.DayGraph.Kind.EXERCISE) } +
                practices.map { com.pulsehrv.app.mobile.report.DayGraph.Block(it.first, it.second, com.pulsehrv.app.mobile.report.DayGraph.Kind.BREATHING) }
            com.pulsehrv.app.mobile.report.DayGraph.draw(c, p, RectF(M, y, M + CW, y + chartH - 6f), dayStart,
                day.filter { !it.isExercise && it.rmssdStandard > 0f }.map { it.timestamp to it.rmssdStandard }, ReadingInsights.normalBand("RMSSD", b.rmssd, b), blocks,
                unclear = day.filter { it.isLowQuality }.map { it.timestamp }.toSet())
        }
        footer(c, p, 1, total)
    }

    internal fun drawDayPage2(c: Canvas, day: List<MeasurementSession>, b: ReadingInsights.Baseline, dayStart: Long, total: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        var y = header(c, p, "Daily HRV report · trends and readings", dayFmt.format(Date(dayStart)), "", first = false)
        val rest = day.filter { !it.isExercise }
        val h = 128f
        val half = (CW - 14f) / 2f
        lineChart(c, p, RectF(M, y, M + half, y + h), "Heart rate, bpm", rest, { it.heartRateAvg.toFloat() },
            ReadingInsights.normalBand("HR", b.hr, b), LOW)
        lineChart(c, p, RectF(M + half + 14f, y, M + CW, y + h), "Stress load, %", rest, { it.stressBaevsky.toFloat() },
            ReadingInsights.normalBand("Stress", b.stress, b), MID)
        y += h + 12f
        lineChart(c, p, RectF(M, y, M + half, y + h), "Variability (SDNN), ms", rest, { it.sdnnStandard },
            ReadingInsights.normalBand("SDNN", b.sdnn, b), BLUE)
        lineChart(c, p, RectF(M + half + 14f, y, M + CW, y + h), "Breathing, /min", rest, { it.breathingRateAvg },
            ReadingInsights.normalBand("Breathing", b.breathing, b), ACCENT)
        y += h + 20f

        y = sectionTitle(c, p, "All readings", y)
        logTable(c, p, day.take(LOG_ROWS_PAGE2), b, y)
        footer(c, p, 2, total)
    }

    // ============================================================================ Drawing helpers

    private data class Metric(
        val name: String, val value: Float, val base: Float, val unit: String, val fmt: String,
        val lowerIsBetter: Boolean = false, val bandKey: String = "",
        /** A measured 0 is real (pNN50: no beat pair differed by >50 ms), not missing data. */
        val zeroValid: Boolean = false,
        /** The normal range when it isn't the measure's daytime one (a morning reading's RMSSD). */
        val band: Pair<Float, Float>? = null
    ) {
        val hasValue get() = value > 0f || (zeroValid && value == 0f)
    }

    internal data class Tile(val label: String, val value: String, val sub: String)

    private fun sd1(rmssd: Float) = if (rmssd > 0f) rmssd / kotlin.math.sqrt(2f) else 0f
    private fun sd2(sdnn: Float, rmssd: Float) = if (sdnn > 0f) kotlin.math.sqrt((2 * sdnn * sdnn - sd1(rmssd) * sd1(rmssd)).coerceAtLeast(0f)) else 0f

    internal fun signed(p: Int) = if (p >= 0) "+$p%" else "$p%"
    private fun refWord(b: ReadingInsights.Baseline) = if (b.isPersonal) "your normal" else "typical adult"
    private fun baselineNote(b: ReadingInsights.Baseline) =
        if (b.isPersonal) "Normal ranges are the middle half of your own good-quality readings of the last 30 days."
        else "Normal ranges use typical adult values until you have 7 good readings."
    internal fun fmtMin(min: Long) = if (min >= 60) "${min / 60} h ${min % 60} min" else "$min min"

    private fun startOfDay(ts: Long) = Calendar.getInstance().apply {
        timeInMillis = ts
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Header band; returns the y where content starts. */
    /** The app's own icon, printed at the top of every report. Loaded once, before drawing. */
    private var logo: android.graphics.Bitmap? = null

    internal fun loadLogo(context: Context) {
        if (logo != null) return
        val icon = androidx.core.content.ContextCompat.getDrawable(context, R.mipmap.ic_launcher) ?: return
        logo = android.graphics.Bitmap.createBitmap(192, 192, android.graphics.Bitmap.Config.ARGB_8888).also {
            icon.setBounds(0, 0, 192, 192); icon.draw(Canvas(it))
        }
    }

    /** The icon in a [size] square with its corner at (x, y); false if it could not be loaded. */
    internal fun drawLogo(c: Canvas, x: Float, y: Float, size: Float): Boolean {
        val b = logo ?: return false
        c.drawBitmap(b, null, android.graphics.RectF(x, y, x + size, y + size), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return true
    }

    internal fun header(c: Canvas, p: Paint, title: String, line1: String, line2: String, first: Boolean = true): Float =
        com.pulsehrv.app.mobile.report.PdfChrome.header(c, p, title, line1, line2, first)

    internal fun footer(c: Canvas, p: Paint, n: Int, total: Int) = com.pulsehrv.app.mobile.report.PdfChrome.footer(c, p, n, total)
    internal fun sectionTitle(c: Canvas, p: Paint, text: String, y: Float): Float {
        p.typeface = BOLD; p.textSize = 11.5f; p.color = INK
        c.drawText(text, M, y + 11f, p)
        return y + 18f
    }

    /** Word-wrapped text; returns the y below the last line. */
    internal fun paragraph(c: Canvas, p: Paint, text: String, x: Float, y: Float, w: Float, size: Float, color: Int, bold: Boolean = false): Float {
        p.typeface = if (bold) BOLD else REG; p.textSize = size; p.color = color
        val lineH = size * 1.38f
        var yy = y + size
        var line = StringBuilder()
        for (word in text.split(' ')) {
            val trial = if (line.isEmpty()) word else "$line $word"
            if (p.measureText(trial) > w && line.isNotEmpty()) {
                c.drawText(line.toString(), x, yy, p)
                yy += lineH
                line = StringBuilder(word)
            } else {
                line = StringBuilder(trial)
            }
        }
        if (line.isNotEmpty()) c.drawText(line.toString(), x, yy, p)
        return yy + size * 0.38f
    }

    internal fun callout(c: Canvas, p: Paint, title: String, text: String, y: Float): Float {
        // Measure first by drawing off-page height estimate: wrap to compute height.
        p.typeface = REG; p.textSize = 10.5f
        val lines = wrapCount(p, text, CW - 28f)
        val h = 28f + lines * 10.5f * 1.38f
        p.style = Paint.Style.FILL; p.color = Color.parseColor("#F0FDFA")
        c.drawRoundRect(RectF(M, y, M + CW, y + h), 8f, 8f, p)
        p.color = ACCENT
        c.drawRect(M, y, M + 4f, y + h, p)
        p.typeface = BOLD; p.textSize = 10f; p.color = ACCENT
        c.drawText(title.uppercase(Locale.getDefault()), M + 14f, y + 16f, p)
        paragraph(c, p, text, M + 14f, y + 20f, CW - 28f, 10.5f, INK)
        return y + h
    }

    private fun wrapCount(p: Paint, text: String, w: Float): Int {
        var n = 1; var line = ""
        for (word in text.split(' ')) {
            val t = if (line.isEmpty()) word else "$line $word"
            if (p.measureText(t) > w && line.isNotEmpty()) { n++; line = word } else line = t
        }
        return n
    }

    private fun drawRing(c: Canvas, p: Paint, cx: Float, cy: Float, r: Float, score: Int, color: Int) {
        p.style = Paint.Style.STROKE; p.strokeWidth = 7f; p.strokeCap = Paint.Cap.ROUND
        p.color = LINE
        c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), 135f, 270f, false, p)
        p.color = color
        c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), 135f, 270f * score.coerceIn(0, 100) / 100f, false, p)
        p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT
        p.typeface = BOLD; p.textSize = 24f; p.color = INK; p.textAlign = Paint.Align.CENTER
        c.drawText("$score", cx, cy + 8f, p)
        p.typeface = REG; p.textSize = 7.5f; p.color = MUTED
        c.drawText("ENERGY", cx, cy + 22f, p)
        p.textAlign = Paint.Align.LEFT
    }

    /** Beat-to-beat intervals: kept beats as a line, filtered-out beats as grey dots. */
    private fun tachogram(c: Canvas, p: Paint, beats: List<Pair<Int, Int>>, kept: Set<Int>, y0: Float): Float {
        if (beats.size < 2) return y0
        val h = 74f
        val box = RectF(M, y0, M + CW, y0 + h)
        p.style = Paint.Style.FILL; p.color = PANEL
        c.drawRoundRect(box, 8f, 8f, p)
        p.typeface = BOLD; p.textSize = 9f; p.color = INK
        c.drawText("Beat-to-beat intervals (tachogram)", M + 10f, y0 + 14f, p)
        val lo = beats.minOf { it.second }.toFloat()
        val hi = beats.maxOf { it.second }.toFloat().coerceAtLeast(lo + 1f)
        p.typeface = REG; p.textSize = 7.5f; p.color = MUTED; p.textAlign = Paint.Align.RIGHT
        c.drawText("${lo.toInt()}–${hi.toInt()} ms · ${kept.size} of ${beats.size} beats kept", M + CW - 10f, y0 + 14f, p)
        p.textAlign = Paint.Align.LEFT
        val plot = RectF(M + 10f, y0 + 20f, M + CW - 10f, y0 + h - 8f)
        fun x(i: Int) = plot.left + i * plot.width() / (beats.size - 1)
        fun yv(v: Int) = plot.bottom - (v - lo) / (hi - lo) * plot.height()
        val path = Path()
        var started = false
        beats.forEachIndexed { i, (seq, ms) ->
            if (seq in kept) {
                if (!started) { path.moveTo(x(i), yv(ms)); started = true } else path.lineTo(x(i), yv(ms))
            } else {
                started = false
                p.style = Paint.Style.FILL; p.color = GREY_DOT
                c.drawCircle(x(i), yv(ms), 1.8f, p)
            }
        }
        p.style = Paint.Style.STROKE; p.strokeWidth = 1f; p.color = ACCENT
        c.drawPath(path, p)
        p.style = Paint.Style.FILL
        return y0 + h
    }
    private fun metricTable(c: Canvas, p: Paint, rows: List<Metric>, b: ReadingInsights.Baseline, y0: Float, judged: Boolean = true): Float {
        val cols = floatArrayOf(M + 8f, M + 200f, M + 300f, M + 420f)
        var y = y0
        p.style = Paint.Style.FILL; p.color = PANEL
        c.drawRect(M, y, M + CW, y + 18f, p)
        p.typeface = BOLD; p.textSize = 8.5f; p.color = MUTED
        listOf("MEASURE", "THIS READING", "YOUR NORMAL", "STATUS").forEachIndexed { i, h -> c.drawText(h, cols[i], y + 12f, p) }
        y += 18f
        rows.forEach { r ->
            val (lo, hi) = when {
                r.band != null -> r.band
                r.base <= 0f -> 0f to 0f
                else -> ReadingInsights.normalBand(r.bandKey.ifEmpty { r.name }, r.base, b)
            }
            val v = r.fmt.format(r.value)
            val status: Pair<String, Int> = when {
                !r.hasValue -> "No data" to MUTED
                !judged -> "Not judged" to MUTED
                lo == 0f && hi == 0f -> "For context" to MUTED
                r.value < lo -> (if (r.lowerIsBetter) "Below normal" to GOOD else "Below normal" to LOW)
                r.value > hi -> (if (r.lowerIsBetter) "Above normal" to LOW else "Above normal" to GOOD)
                else -> "In range" to GOOD
            }
            p.typeface = REG; p.textSize = 9.5f; p.color = INK
            c.drawText(r.name, cols[0], y + 13f, p)
            p.typeface = BOLD
            c.drawText(if (r.hasValue) "$v ${r.unit}".trim() else "–", cols[1], y + 13f, p)
            p.typeface = REG; p.color = BODY
            c.drawText(if (hi > 0f) "${r.fmt.format(lo)}–${r.fmt.format(hi)} ${r.unit}".trim() else "–", cols[2], y + 13f, p)
            p.typeface = BOLD; p.color = status.second
            c.drawText(status.first, cols[3], y + 13f, p)
            y += 19f
            p.color = LINE; p.strokeWidth = 0.6f
            c.drawLine(M, y, M + CW, y, p)
        }
        return y
    }

    internal fun tileRow(c: Canvas, p: Paint, tiles: List<Tile>, y: Float): Float {
        val gap = 8f
        val w = (CW - gap * (tiles.size - 1)) / tiles.size
        val h = 56f
        tiles.forEachIndexed { i, t ->
            val x = M + i * (w + gap)
            p.style = Paint.Style.FILL; p.color = PANEL
            c.drawRoundRect(RectF(x, y, x + w, y + h), 8f, 8f, p)
            p.typeface = REG; p.textSize = 8.5f; p.color = MUTED
            c.drawText(t.label, x + 10f, y + 15f, p)
            p.typeface = BOLD; p.textSize = 14f; p.color = INK
            c.drawText(t.value, x + 10f, y + 34f, p)
            p.typeface = REG; p.textSize = 7.8f; p.color = MUTED
            c.drawText(t.sub, x + 10f, y + 48f, p)
        }
        return y + h
    }

    internal fun sleepBar(c: Canvas, p: Paint, stages: Map<String, Long>, y: Float): Float {
        val order = listOf("Deep" to Color.parseColor("#1E3A8A"), "REM" to Color.parseColor("#6366F1"),
            "Light" to Color.parseColor("#93C5FD"), "Awake" to Color.parseColor("#FCA5A5"))
        val total = order.sumOf { stages[it.first] ?: 0L }.toFloat()
        if (total <= 0f) return y
        var x = M
        order.forEach { (k, col) ->
            val w = CW * (stages[k] ?: 0L) / total
            p.style = Paint.Style.FILL; p.color = col
            c.drawRect(x, y + 4f, x + w, y + 14f, p)
            x += w
        }
        return y + 18f
    }

    internal fun lineChart(
        c: Canvas, p: Paint, box: RectF, title: String, data: List<MeasurementSession>,
        value: (MeasurementSession) -> Float, band: Pair<Float, Float>, color: Int
    ) {
        p.style = Paint.Style.FILL; p.color = PANEL
        c.drawRoundRect(box, 8f, 8f, p)
        p.typeface = BOLD; p.textSize = 9f; p.color = INK
        c.drawText(title, box.left + 10f, box.top + 16f, p)
        val pts = data.filter { value(it) > 0f }.sortedBy { it.timestamp }
        val plot = RectF(box.left + 32f, box.top + 26f, box.right - 12f, box.bottom - 18f)
        if (pts.isEmpty()) {
            p.typeface = REG; p.textSize = 9f; p.color = MUTED
            c.drawText("No readings to chart.", plot.left, plot.centerY(), p)
            return
        }
        val vals = pts.map(value)
        var lo = minOf(vals.min(), if (band.first > 0f) band.first else vals.min())
        var hi = maxOf(vals.max(), band.second)
        val pad = ((hi - lo) * 0.12f).coerceAtLeast(1f)
        lo = (lo - pad).coerceAtLeast(0f); hi += pad
        val t0 = startOfDay(pts.first().timestamp).toFloat()
        val t1 = t0 + 24 * 3600_000f
        fun x(t: Long) = plot.left + (t - t0) / (t1 - t0) * plot.width()
        fun yv(v: Float) = plot.bottom - (v - lo) / (hi - lo) * plot.height()

        if (band.second > 0f) {
            p.color = BAND
            c.drawRect(plot.left, yv(band.second), plot.right, yv(band.first.coerceAtLeast(lo)), p)
        }
        p.typeface = REG; p.textSize = 7f; p.color = MUTED; p.textAlign = Paint.Align.RIGHT
        for (i in 0..2) {
            val v = lo + (hi - lo) * i / 2f
            c.drawText(if (hi - lo < 10f) "%.1f".format(v) else "${v.roundToInt()}", plot.left - 4f, yv(v) + 2.5f, p)
        }
        p.textAlign = Paint.Align.CENTER
        for (h in listOf(0, 6, 12, 18, 24)) {
            c.drawText(if (h == 24) "24:00" else "%02d:00".format(h), plot.left + plot.width() * h / 24f, box.bottom - 6f, p)
        }
        p.textAlign = Paint.Align.LEFT

        val path = Path()
        pts.forEachIndexed { i, s -> if (i == 0) path.moveTo(x(s.timestamp), yv(value(s))) else path.lineTo(x(s.timestamp), yv(value(s))) }
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f; p.color = color
        c.drawPath(path, p)
        p.style = Paint.Style.FILL
        pts.forEach { s ->
            p.color = if (s.isLowQuality) GREY_DOT else color
            c.drawCircle(x(s.timestamp), yv(value(s)), 2.6f, p)
        }
    }

    internal fun logTable(c: Canvas, p: Paint, rows: List<MeasurementSession>, b: ReadingInsights.Baseline, y0: Float, withDate: Boolean = false): Float {
        val cols = floatArrayOf(M + 6f, M + 52f, M + 128f, M + 188f, M + 290f, M + 336f, M + 386f, M + 432f, M + 478f)
        var y = y0
        p.style = Paint.Style.FILL; p.color = PANEL
        c.drawRect(M, y, M + CW, y + 18f, p)
        p.typeface = BOLD; p.textSize = 7.8f; p.color = MUTED
        listOf("TIME", "MODE", "QUALITY", "STATE", "HR", "RMSSD", "SDNN", "STRESS", "BREATH").forEachIndexed { i, h -> c.drawText(h, cols[i], y + 12f, p) }
        y += 18f
        val beside = com.pulsehrv.app.mobile.strap.StrapPairs.companions(MeasurementHistoryRepository.allSessions.value)
        com.pulsehrv.app.mobile.report.PdfChrome.bracketed = rows.any { it.id in beside }
        rows.forEach { s ->
            val watch = beside[s.id]
            val st = ReadingInsights.state(s, b)
            val q = ReadingInsights.quality(s)
            val dim = s.isLowQuality
            p.typeface = REG; p.textSize = 8.6f
            p.color = if (dim) MUTED else INK
            if (withDate) p.textSize = 7.2f
            c.drawText((if (withDate) shortDateTime else hhmm).format(Date(s.timestamp)), cols[0], y + 12f, p)
            p.textSize = 8.6f
            c.drawText(s.getTriggerLabel().take(14), cols[1], y + 12f, p)
            c.drawText(q.label, cols[2], y + 12f, p)
            p.color = if (dim) MUTED else toneColor(st.tone)
            val after = tableWorkouts.any { (_, end) -> s.timestamp > end && s.timestamp - s.durationSeconds * 1000L - end < com.pulsehrv.app.mobile.insights.ReadingContext.AFTER_EXERCISE_MS }
            c.drawText(if (s.isExercise) "Exercise" else if (after) "After exercise" else st.title, cols[3], y + 12f, p)
            p.color = if (dim) MUTED else INK
            c.drawText("${s.heartRateAvg}" + (watch?.let { " (${it.heartRateAvg})" } ?: ""), cols[4], y + 12f, p)
            c.drawText("${s.rmssdStandard.roundToInt()}" + (watch?.let { " (${it.rmssdStandard.roundToInt()})" } ?: ""), cols[5], y + 12f, p)
            c.drawText("${s.sdnnStandard.roundToInt()}", cols[6], y + 12f, p)
            c.drawText("${s.stressBaevsky}%", cols[7], y + 12f, p)
            c.drawText(if (s.breathingRateAvg > 0f) "%.1f".format(s.breathingRateAvg) else "–", cols[8], y + 12f, p)
            y += 17f
            p.color = LINE; p.strokeWidth = 0.6f
            c.drawLine(M, y, M + CW, y, p)
        }
        p.typeface = REG; p.textSize = 7.5f; p.color = MUTED
        c.drawText("HR in bpm, RMSSD and SDNN in ms, breathing per minute. Grey rows are low quality and left out of averages.", M, y + 12f, p)
        return y + 16f
    }

    // ============================================================================ Saving and sharing

    internal fun saveAndPresentPdf(context: Context, pdfDocument: PdfDocument, fileName: String, dialogTitle: String, dialogMessage: String): File {
        val reportsDir = File(context.filesDir, "reports").apply { if (!exists()) mkdirs() }
        val file = File(reportsDir, fileName)
        FileOutputStream(file).use { pdfDocument.writeTo(it) }
        pdfDocument.close()
        saveToPublicDownloads(context, fileName, file)
        Toast.makeText(context, "Saved to Downloads/PulseHRV/\n$fileName", Toast.LENGTH_LONG).show()
        val activity = context.findActivity()
        if (activity != null) {
            activity.runOnUiThread {
                try {
                    AlertDialog.Builder(activity, if (HealthColors.isDark) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                        .setTitle(dialogTitle)
                        .setMessage(dialogMessage)
                        .setPositiveButton("Open") { _, _ -> viewPdfFile(activity, file) }
                        .setNeutralButton("Share") { _, _ -> sharePdfFile(activity, file) }
                        .setNegativeButton("Done", null)
                        .show()
                } catch (e: Exception) {
                    viewPdfFile(activity, file)
                }
            }
        } else {
            viewPdfFile(context, file)
        }
        return file
    }

    private fun saveToPublicDownloads(context: Context, fileName: String, sourceFile: File): Uri? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/PulseHRV")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)?.also { uri ->
                resolver.openOutputStream(uri)?.use { os -> sourceFile.inputStream().use { it.copyTo(os) } }
                values.clear(); values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "PulseHRV").apply { if (!exists()) mkdirs() }
            val dest = File(dir, fileName)
            sourceFile.copyTo(dest, overwrite = true)
            Uri.fromFile(dest)
        }
    } catch (e: Exception) {
        e.printStackTrace(); null
    }

    fun viewPdfFile(context: Context, file: File) {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val view = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                clipData = ClipData.newRawUri("PulseHRV report", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(view, "Open report").apply {
                clipData = ClipData.newRawUri("PulseHRV report", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (e: Exception) {
            sharePdfFile(context, file)
        }
    }

    fun sharePdfFile(context: Context, file: File) {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                clipData = ClipData.newRawUri("PulseHRV report", uri)
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "PulseHRV report")
                putExtra(Intent.EXTRA_TEXT, "HRV report from PulseHRV.")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(share, "Share report").apply {
                clipData = ClipData.newRawUri("PulseHRV report", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (e: Exception) {
            Toast.makeText(context, "Cannot share PDF: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun Context.findActivity(): Activity? {
        var ctx = this
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return null
    }
}
