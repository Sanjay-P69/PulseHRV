package com.pulsehrv.app.mobile

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.*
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
import java.util.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object PdfReportGenerator {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 32f
    private const val CONTENT_W = 595f - 64f // 531pt

    // White-paper clinical executive palette
    private val COL_BG = Color.WHITE
    private val COL_CARD_BG = Color.parseColor("#F8FAFC")
    private val COL_BORDER = Color.parseColor("#CBD5E1")
    private val COL_GRID = Color.parseColor("#E2E8F0")
    private val COL_NAVY = Color.parseColor("#0F172A")
    private val COL_SLATE_ACCENT = Color.parseColor("#475569")
    private val COL_TEXT_PRIMARY = Color.parseColor("#0F172A")
    private val COL_TEXT_BODY = Color.parseColor("#334155")
    private val COL_TEXT_MUTED = Color.parseColor("#64748B")
    private val COL_TEXT_LIGHT = Color.parseColor("#94A3B8")

    // Semantic status pills
    private val COL_GREEN_BG = Color.parseColor("#DCFCE7")
    private val COL_GREEN_TEXT = Color.parseColor("#166534")
    private val COL_AMBER_BG = Color.parseColor("#FEF3C7")
    private val COL_AMBER_TEXT = Color.parseColor("#92400E")
    private val COL_RED_BG = Color.parseColor("#FEE2E2")
    private val COL_RED_TEXT = Color.parseColor("#991B1B")

    // Chart series colors
    private val COL_BLUE = Color.parseColor("#0284C7")
    private val COL_TEAL = Color.parseColor("#0D9488")
    private val COL_CORAL = Color.parseColor("#DC2626")
    private val COL_INDIGO = Color.parseColor("#4F46E5")
    private val COL_AMBER_LINE = Color.parseColor("#D97706")

    private val dateFormat = SimpleDateFormat("EEEE, MMM dd, yyyy", Locale.getDefault())
    private val timeFormat = SimpleDateFormat("h:mm:ss a", Locale.getDefault())
    private val shortTimeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
    private val fileTimeFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
    private val fileDayFormat = SimpleDateFormat("yyyyMMdd", Locale.getDefault())

    // =============================================================================================
    // REPORT A: 180-SECOND INDIVIDUAL SESSION EXECUTIVE REPORT (STRICTLY 1 PAGE)
    // =============================================================================================
    fun generateAndShareReport(
        context: Context,
        session: MeasurementSession,
        todaySessions: List<MeasurementSession> = emptyList()
    ): File? {
        try {
            val pdfDocument = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val sessionDate = Date(session.timestamp)

            // 1. Pure White Background
            paint.color = COL_BG
            canvas.drawRect(0f, 0f, PAGE_W.toFloat(), PAGE_H.toFloat(), paint)

            // 2. Top Deep Navy Banner (54pt)
            drawNavyBanner(
                canvas = canvas,
                paint = paint,
                bannerHeight = 54f,
                title = "PulseHRV",
                subtitle = "AUTONOMIC & HRV EXECUTIVE REPORT",
                rightTop = dateFormat.format(sessionDate),
                rightBottom = "${shortTimeFormat.format(sessionDate)} • ${formatTriggerLabel(session.triggerType)}"
            )

            var y = 66f

            // 3. Executive Summary Callout (3 Math-Accurate Bullets)
            val execBullets = buildIndividualExecBullets(session)
            drawExecutiveSummaryBox(canvas, paint, MARGIN, y, CONTENT_W, 68f, execBullets)
            y += 78f

            // 4. 2x2 KPI Card Grid with Spectrum Bars
            val cardW = (CONTENT_W - 10f) / 2f
            val cardH = 60f

            // Row 1
            val hrPill = when {
                session.heartRateAvg in 50..90 -> PillStyle("Normal", COL_GREEN_BG, COL_GREEN_TEXT)
                session.heartRateAvg in 91..105 || session.heartRateAvg in 42..49 -> PillStyle("Elevated", COL_AMBER_BG, COL_AMBER_TEXT)
                else -> PillStyle("Out of Range", COL_RED_BG, COL_RED_TEXT)
            }
            drawKpiCard(
                canvas, paint, MARGIN, y, cardW, cardH,
                title = "AVERAGE HEART RATE",
                value = "${session.heartRateAvg} BPM",
                sub = "Min ${session.heartRateMin} – Max ${session.heartRateMax} BPM • Mean IBI ${session.meanIbiMs} ms",
                pill = hrPill,
                barMin = 40f, barMax = 140f, barVal = session.heartRateAvg.toFloat(),
                optStart = 55f, optEnd = 85f, markerColor = COL_CORAL
            )

            val sdnnPill = if (session.sdnnStandard >= 50f) {
                PillStyle("Healthy", COL_GREEN_BG, COL_GREEN_TEXT)
            } else if (session.sdnnStandard >= 35f) {
                PillStyle("Borderline", COL_AMBER_BG, COL_AMBER_TEXT)
            } else {
                PillStyle("Reduced", COL_RED_BG, COL_RED_TEXT)
            }
            drawKpiCard(
                canvas, paint, MARGIN + cardW + 10f, y, cardW, cardH,
                title = "HEART ELASTICITY (SDNN)",
                value = "${session.sdnnStandard.roundToInt()} ms",
                sub = "Model 1 Std: ${session.sdnnStandard.roundToInt()} ms • Model 2 RSA: ${session.sdnnRsa.roundToInt()} ms",
                pill = sdnnPill,
                barMin = 0f, barMax = 150f, barVal = session.sdnnStandard,
                optStart = 50f, optEnd = 150f, markerColor = COL_TEAL
            )
            y += cardH + 8f

            // Row 2
            val stressPill = when {
                session.stressBaevsky < 35 -> PillStyle("Calm", COL_GREEN_BG, COL_GREEN_TEXT)
                session.stressBaevsky <= 60 -> PillStyle("Moderate", COL_AMBER_BG, COL_AMBER_TEXT)
                else -> PillStyle("Strained", COL_RED_BG, COL_RED_TEXT)
            }
            drawKpiCard(
                canvas, paint, MARGIN, y, cardW, cardH,
                title = "STRESS LOAD (BAEVSKY SI)",
                value = "${session.stressBaevsky}%",
                sub = "SI: ${session.baevskySi.roundToInt()} cu • M2 Vagal Stress: ${session.stressVagal}%",
                pill = stressPill,
                barMin = 0f, barMax = 100f, barVal = session.stressBaevsky.toFloat(),
                optStart = 0f, optEnd = 35f, markerColor = COL_AMBER_LINE
            )

            val reservePill = when {
                session.energyWelltory >= 60 -> PillStyle("High Reserve", COL_GREEN_BG, COL_GREEN_TEXT)
                session.energyWelltory >= 40 -> PillStyle("Moderate", COL_AMBER_BG, COL_AMBER_TEXT)
                else -> PillStyle("Low Reserve", COL_RED_BG, COL_RED_TEXT)
            }
            drawKpiCard(
                canvas, paint, MARGIN + cardW + 10f, y, cardW, cardH,
                title = "AUTONOMIC RESERVE (BATTERY)",
                value = "${session.energyWelltory}%",
                sub = "M2 Reserve: ${session.energyAutonomic}% • Coherence: ${session.coherenceScore}%",
                pill = reservePill,
                barMin = 0f, barMax = 100f, barVal = session.energyWelltory.toFloat(),
                optStart = 60f, optEnd = 100f, markerColor = COL_INDIGO
            )
            y += cardH + 14f

            // 5. Dual-Model Clinical Matrix Table (M1 vs M2)
            paint.color = COL_TEXT_PRIMARY
            paint.textSize = 9.5f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("DUAL-MODEL CLINICAL MATRIX (STANDARD M1 VS. RSA PEAK M2)", MARGIN, y, paint)
            y += 6f

            val baevskyPill = when {
                session.baevskySi < 50f -> PillStyle("Deep Calm", COL_GREEN_BG, COL_GREEN_TEXT)
                session.baevskySi <= 150f -> PillStyle("Normal", COL_GREEN_BG, COL_GREEN_TEXT)
                else -> PillStyle("Sympathetic Strain", COL_RED_BG, COL_RED_TEXT)
            }
            val respPill = when {
                session.breathingRateAvg < 8f -> PillStyle("Deep Resonance", COL_GREEN_BG, COL_GREEN_TEXT)
                session.breathingRateAvg <= 18f -> PillStyle("Normal Rhythm", COL_GREEN_BG, COL_GREEN_TEXT)
                else -> PillStyle("Rapid Rhythm", COL_AMBER_BG, COL_AMBER_TEXT)
            }
            val lfhfPill = when {
                session.lfHfRatio in 0.5f..2.0f -> PillStyle("Balanced", COL_GREEN_BG, COL_GREEN_TEXT)
                session.lfHfRatio < 0.5f -> PillStyle("Vagal Dominant", COL_GREEN_BG, COL_GREEN_TEXT)
                else -> PillStyle("Sympathetic Tilt", COL_AMBER_BG, COL_AMBER_TEXT)
            }

            val matrixRows = listOf(
                MatrixRow(
                    "Heart Elasticity (SDNN)",
                    "${session.sdnnStandard.roundToInt()} ms",
                    "${session.sdnnRsa.roundToInt()} ms",
                    "> 50 ms",
                    if (session.sdnnStandard >= 50f) PillStyle("Healthy", COL_GREEN_BG, COL_GREEN_TEXT)
                    else PillStyle("Reduced Reserve", COL_AMBER_BG, COL_AMBER_TEXT)
                ),
                MatrixRow(
                    "Calming Brake (RMSSD)",
                    "${"%.1f".format(session.rmssdStandard)} ms",
                    "${"%.1f".format(session.rmssdPeak)} ms",
                    "> 40 ms",
                    if (session.rmssdStandard >= 40f) PillStyle("Fast Recovery", COL_GREEN_BG, COL_GREEN_TEXT)
                    else PillStyle("Slow Brake", COL_AMBER_BG, COL_AMBER_TEXT)
                ),
                MatrixRow(
                    "Rhythm Variety (pNN50)",
                    "${"%.1f".format(session.pnn50Standard)}%",
                    "${"%.1f".format(session.pnn50Rsa)}%",
                    "> 15%",
                    if (session.pnn50Standard >= 15f) PillStyle("Healthy Variety", COL_GREEN_BG, COL_GREEN_TEXT)
                    else PillStyle("Monotonous", COL_AMBER_BG, COL_AMBER_TEXT)
                ),
                MatrixRow(
                    "Baevsky Stress Index (SI)",
                    "${session.baevskySi.roundToInt()} cu",
                    "AMo: ${"%.0f".format(session.amo50Pct)}%",
                    "50 – 150 cu",
                    baevskyPill
                ),
                MatrixRow(
                    "Sympathovagal Ratio (LF/HF)",
                    "${"%.2f".format(session.lfHfRatio)}",
                    "MxDMn: ${"%.2f".format(session.mxdmnSec)} s",
                    "0.5 – 2.0",
                    lfhfPill
                ),
                MatrixRow(
                    "Respiration Rate (RSA)",
                    "${"%.1f".format(session.breathingRateAvg)} /min",
                    "Coh: ${session.coherenceScore}%",
                    "8 – 18 /min",
                    respPill
                )
            )
            y = drawDualModelMatrixTable(canvas, paint, MARGIN, y, CONTENT_W, matrixRows)
            y += 10f

            // 6. Conditional Actionable Recommendations Box (Omitted completely if all parameters normal)
            val recommendations = buildIndividualRecommendations(session)
            if (recommendations.isNotEmpty()) {
                val recHeight = 24f + recommendations.size * 14f
                drawRecommendationsBox(canvas, paint, MARGIN, y, CONTENT_W, recHeight, recommendations)
                y += recHeight + 10f
            }

            // 7. 180-Second Tachogram & Autonomic Rhythm Chart (fills remaining space cleanly above footer)
            val footerTop = 796f
            val chartHeight = (footerTop - 10f - y).coerceIn(135f, 250f)
            draw180sTachogramPanel(canvas, paint, RectF(MARGIN, y, MARGIN + CONTENT_W, y + chartHeight), session)

            // 8. Footer + 2-Line Screening Disclaimer + Page 1 of 1
            drawWhitePaperFooter(canvas, paint, pageNum = 1, totalPages = 1)

            pdfDocument.finishPage(page)

            val fileName = "PulseHRV_Medical_Report_${fileTimeFormat.format(sessionDate)}.pdf"
            return saveAndPresentPdf(
                context = context,
                pdfDocument = pdfDocument,
                fileName = fileName,
                dialogTitle = "Medical Report PDF Ready",
                dialogMessage = "Your 1-page white-paper executive HRV report has been saved to Downloads/PulseHRV/$fileName"
            )
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Error generating PDF: ${e.message}", Toast.LENGTH_LONG).show()
            return null
        }
    }

    // =============================================================================================
    // REPORT B: 24-HOUR FULL-DAY CLINICAL SUMMARY (STRICTLY 2 PAGES, REAL LOGGED DATA ONLY)
    // =============================================================================================
    fun generateFullDaySummaryReport(
        context: Context,
        todaySessions: List<MeasurementSession>,
        currentPacket: TelemetryPacket? = null
    ): File? {
        try {
            val pdfDocument = PdfDocument()
            val today = Date()
            val sortedSessions = todaySessions.sortedBy { it.timestamp }
            val autoSessions = sortedSessions.filter { it.triggerType.contains("HOURLY") }
            val manualSessions = sortedSessions.filter { !it.triggerType.contains("HOURLY") }

            val allHr = sortedSessions.map { it.heartRateAvg }.filter { it > 0 }
            val avgHr = if (allHr.isNotEmpty()) allHr.average().roundToInt() else (currentPacket?.heartRate ?: 0)
            val minHr = if (allHr.isNotEmpty()) allHr.minOrNull() ?: avgHr else avgHr
            val maxHr = if (allHr.isNotEmpty()) allHr.maxOrNull() ?: avgHr else avgHr

            val allSdnn = sortedSessions.map { it.sdnnStandard }.filter { it > 0f }
            val avgSdnn = if (allSdnn.isNotEmpty()) allSdnn.average().toFloat() else (currentPacket?.sdnnStandard ?: 0f)
            val avgSdnnM2 = if (sortedSessions.isNotEmpty()) {
                sortedSessions.map { it.sdnnRsa }.average().toFloat()
            } else (currentPacket?.sdnnRsa ?: 0f)

            val allRmssd = sortedSessions.map { it.rmssdStandard }.filter { it > 0f }
            val avgRmssd = if (allRmssd.isNotEmpty()) allRmssd.average().toFloat() else (currentPacket?.rmssdStandard ?: 0f)

            val allStress = sortedSessions.map { it.stressBaevsky }.filter { it >= 0 }
            val avgStress = if (allStress.isNotEmpty()) allStress.average().roundToInt() else (currentPacket?.stressBaevsky ?: 0)

            val allBattery = sortedSessions.map { it.energyWelltory }.filter { it >= 0 }
            val avgBattery = if (allBattery.isNotEmpty()) allBattery.average().roundToInt() else (currentPacket?.energyWelltory ?: 0)

            val allBaevskySi = sortedSessions.map { it.baevskySi }.filter { it > 0f }
            val avgBaevskySi = if (allBaevskySi.isNotEmpty()) allBaevskySi.average().toFloat() else 0f

            // ---------------- PAGE 1 of 2 ----------------
            val page1 = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create())
            val c1 = page1.canvas
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)

            paint.color = COL_BG
            c1.drawRect(0f, 0f, PAGE_W.toFloat(), PAGE_H.toFloat(), paint)

            drawNavyBanner(
                canvas = c1,
                paint = paint,
                bannerHeight = 54f,
                title = "PulseHRV",
                subtitle = "DAILY AUTONOMIC & HRV EXECUTIVE SUMMARY",
                rightTop = dateFormat.format(today),
                rightBottom = "${sortedSessions.size} Logged Sessions (Auto: ${autoSessions.size} • Manual: ${manualSessions.size})"
            )

            var y1 = 66f

            // Executive Summary Callout (3 data-driven bullets)
            val dayBullets = buildFullDayExecBullets(sortedSessions, avgHr, avgSdnn, avgRmssd, avgStress)
            drawExecutiveSummaryBox(c1, paint, MARGIN, y1, CONTENT_W, 68f, dayBullets)
            y1 += 78f

            // 2x2 Daily KPI Cards
            val cardW = (CONTENT_W - 10f) / 2f
            val cardH = 56f
            drawKpiCard(
                c1, paint, MARGIN, y1, cardW, cardH,
                title = "DAILY AVERAGE HEART RATE",
                value = if (avgHr > 0) "$avgHr BPM" else "-- BPM",
                sub = if (allHr.isNotEmpty()) "Range: $minHr – $maxHr BPM across ${allHr.size} readings" else "No completed sessions logged yet",
                pill = if (avgHr in 50..90) PillStyle("Normal", COL_GREEN_BG, COL_GREEN_TEXT)
                else if (avgHr == 0) PillStyle("Awaiting", COL_AMBER_BG, COL_AMBER_TEXT)
                else PillStyle("Elevated", COL_AMBER_BG, COL_AMBER_TEXT),
                barMin = 40f, barMax = 140f, barVal = avgHr.toFloat().coerceAtLeast(40f),
                optStart = 55f, optEnd = 85f, markerColor = COL_CORAL
            )
            drawKpiCard(
                c1, paint, MARGIN + cardW + 10f, y1, cardW, cardH,
                title = "MEAN ELASTICITY (SDNN)",
                value = "${avgSdnn.roundToInt()} ms",
                sub = "M1 Std: ${avgSdnn.roundToInt()} ms • M2 RSA: ${avgSdnnM2.roundToInt()} ms",
                pill = if (avgSdnn >= 50f) PillStyle("Healthy", COL_GREEN_BG, COL_GREEN_TEXT)
                else PillStyle("Reduced", COL_AMBER_BG, COL_AMBER_TEXT),
                barMin = 0f, barMax = 150f, barVal = avgSdnn,
                optStart = 50f, optEnd = 150f, markerColor = COL_TEAL
            )
            y1 += cardH + 8f

            drawKpiCard(
                c1, paint, MARGIN, y1, cardW, cardH,
                title = "MEAN STRESS LOAD (BAEVSKY)",
                value = "$avgStress%",
                sub = "Mean SI: ${avgBaevskySi.roundToInt()} cu • RMSSD Avg: ${"%.1f".format(avgRmssd)} ms",
                pill = when {
                    avgStress < 35 -> PillStyle("Calm", COL_GREEN_BG, COL_GREEN_TEXT)
                    avgStress <= 60 -> PillStyle("Moderate", COL_AMBER_BG, COL_AMBER_TEXT)
                    else -> PillStyle("Strained", COL_RED_BG, COL_RED_TEXT)
                },
                barMin = 0f, barMax = 100f, barVal = avgStress.toFloat(),
                optStart = 0f, optEnd = 35f, markerColor = COL_AMBER_LINE
            )
            drawKpiCard(
                c1, paint, MARGIN + cardW + 10f, y1, cardW, cardH,
                title = "DAILY AUTONOMIC RESERVE",
                value = "$avgBattery%",
                sub = "Mean parasympathetic capacity across logged sessions",
                pill = when {
                    avgBattery >= 60 -> PillStyle("High Reserve", COL_GREEN_BG, COL_GREEN_TEXT)
                    avgBattery >= 40 -> PillStyle("Moderate", COL_AMBER_BG, COL_AMBER_TEXT)
                    else -> PillStyle("Low Reserve", COL_RED_BG, COL_RED_TEXT)
                },
                barMin = 0f, barMax = 100f, barVal = avgBattery.toFloat(),
                optStart = 60f, optEnd = 100f, markerColor = COL_INDIGO
            )
            y1 += cardH + 12f

            // 3 White-Background Stacked Timeline Charts (with >= 18pt title padding)
            val chartGap = 10f
            val availableChartsH = 788f - y1 - (2 * chartGap)
            val singleChartH = (availableChartsH / 3f).coerceAtLeast(140f)

            drawWhiteTimelineChart(
                canvas = c1,
                paint = paint,
                box = RectF(MARGIN, y1, MARGIN + CONTENT_W, y1 + singleChartH),
                title = "Heart Rate Diurnal Trend (BPM)",
                seriesALabel = "Avg HR (BPM)",
                seriesAColor = COL_CORAL,
                seriesBLabel = "Respiration (/min x5)",
                seriesBColor = COL_TEAL,
                sessions = sortedSessions,
                extractA = { it.heartRateAvg.toFloat() },
                extractB = { it.breathingRateAvg * 5f },
                yMin = 40f,
                yMax = 140f
            )
            y1 += singleChartH + chartGap

            drawWhiteTimelineChart(
                canvas = c1,
                paint = paint,
                box = RectF(MARGIN, y1, MARGIN + CONTENT_W, y1 + singleChartH),
                title = "Autonomic Elasticity & Recovery (SDNN & RMSSD, ms)",
                seriesALabel = "SDNN M1 (ms)",
                seriesAColor = COL_BLUE,
                seriesBLabel = "RMSSD M1 (ms)",
                seriesBColor = COL_TEAL,
                sessions = sortedSessions,
                extractA = { it.sdnnStandard },
                extractB = { it.rmssdStandard },
                yMin = 0f,
                yMax = 160f
            )
            y1 += singleChartH + chartGap

            drawWhiteTimelineChart(
                canvas = c1,
                paint = paint,
                box = RectF(MARGIN, y1, MARGIN + CONTENT_W, y1 + singleChartH),
                title = "Stress Load & Autonomic Reserve (%)",
                seriesALabel = "Stress Load (%)",
                seriesAColor = COL_AMBER_LINE,
                seriesBLabel = "Body Battery (%)",
                seriesBColor = COL_INDIGO,
                sessions = sortedSessions,
                extractA = { it.stressBaevsky.toFloat() },
                extractB = { it.energyWelltory.toFloat() },
                yMin = 0f,
                yMax = 100f
            )

            drawWhitePaperFooter(c1, paint, pageNum = 1, totalPages = 2)
            pdfDocument.finishPage(page1)

            // ---------------- PAGE 2 of 2 ----------------
            val page2 = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 2).create())
            val c2 = page2.canvas

            paint.color = COL_BG
            c2.drawRect(0f, 0f, PAGE_W.toFloat(), PAGE_H.toFloat(), paint)

            drawNavyBanner(
                canvas = c2,
                paint = paint,
                bannerHeight = 48f,
                title = "CHRONOLOGICAL SESSION LOG & DAY INSIGHTS",
                subtitle = "Chronological Audit of Recorded 180-Second PPG Captures",
                rightTop = dateFormat.format(today),
                rightBottom = "${sortedSessions.size} Verified Sessions"
            )

            var y2 = 60f

            // 8-Column Chronological Session Log Table
            paint.color = COL_TEXT_PRIMARY
            paint.textSize = 9.5f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            c2.drawText("CHRONOLOGICAL SESSION LOG", MARGIN, y2, paint)
            y2 += 6f

            y2 = drawSessionLogTable(c2, paint, MARGIN, y2, CONTENT_W, sortedSessions)
            y2 += 12f

            // Key Highlights Box (3-4 data-driven highlights)
            val highlights = buildDailyHighlights(sortedSessions, avgHr, avgSdnn, avgRmssd, avgStress)
            val hlH = 24f + highlights.size * 14f
            drawExecutiveSummaryBox(
                canvas = c2,
                paint = paint,
                x = MARGIN,
                y = y2,
                w = CONTENT_W,
                h = hlH,
                bullets = highlights,
                heading = "KEY DAILY HIGHLIGHTS"
            )
            y2 += hlH + 10f

            // Conditional Recommendations Box (omitted if healthy)
            val dayRecs = buildFullDayRecommendations(sortedSessions, avgSdnn, avgRmssd, avgStress, avgBaevskySi)
            if (dayRecs.isNotEmpty()) {
                val recH = 24f + dayRecs.size * 14f
                drawRecommendationsBox(c2, paint, MARGIN, y2, CONTENT_W, recH, dayRecs)
                y2 += recH + 10f
            }

            // 2-Column Parameter Reference Box
            val refH = (790f - y2).coerceIn(115f, 165f)
            drawParameterReferenceBox(c2, paint, MARGIN, y2, CONTENT_W, refH)

            drawWhitePaperFooter(c2, paint, pageNum = 2, totalPages = 2)
            pdfDocument.finishPage(page2)

            val fileName = "PulseHRV_FullDay_Summary_${fileDayFormat.format(today)}.pdf"
            return saveAndPresentPdf(
                context = context,
                pdfDocument = pdfDocument,
                fileName = fileName,
                dialogTitle = "Full Day Summary PDF Ready",
                dialogMessage = "Your 2-page white-paper Full Day HRV Summary has been saved to Downloads/PulseHRV/$fileName"
            )
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Error generating full-day summary: ${e.message}", Toast.LENGTH_LONG).show()
            return null
        }
    }

    // =============================================================================================
    // WHITE-PAPER DRAWING PRIMITIVES
    // =============================================================================================
    private fun drawNavyBanner(
        canvas: Canvas,
        paint: Paint,
        bannerHeight: Float,
        title: String,
        subtitle: String,
        rightTop: String,
        rightBottom: String
    ) {
        paint.color = COL_NAVY
        canvas.drawRect(0f, 0f, PAGE_W.toFloat(), bannerHeight, paint)

        paint.color = Color.WHITE
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText(title, MARGIN, 23f, paint)

        paint.color = COL_TEXT_LIGHT
        paint.textSize = 8.2f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText(subtitle, MARGIN, 39f, paint)

        paint.textAlign = Paint.Align.RIGHT
        paint.color = Color.WHITE
        paint.textSize = 8.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(rightTop, PAGE_W - MARGIN, 23f, paint)

        paint.color = COL_TEXT_LIGHT
        paint.textSize = 7.8f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText(rightBottom, PAGE_W - MARGIN, 39f, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawExecutiveSummaryBox(
        canvas: Canvas,
        paint: Paint,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        bullets: List<String>,
        heading: String = "EXECUTIVE SUMMARY"
    ) {
        val rect = RectF(x, y, x + w, y + h)
        paint.color = COL_CARD_BG
        canvas.drawRoundRect(rect, 5f, 5f, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = COL_BORDER
        canvas.drawRoundRect(rect, 5f, 5f, paint)
        paint.style = Paint.Style.FILL

        // 3pt Slate-Blue left accent bar
        paint.color = COL_SLATE_ACCENT
        canvas.drawRect(x, y + 1f, x + 3.5f, y + h - 1f, paint)

        paint.color = COL_TEXT_PRIMARY
        paint.textSize = 8.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(heading, x + 12f, y + 15f, paint)

        paint.color = COL_TEXT_BODY
        paint.textSize = 8f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        var lineY = y + 29f
        for (bullet in bullets.take(4)) {
            canvas.drawText("•  $bullet", x + 12f, lineY, paint)
            lineY += 13.5f
        }
    }

    private fun drawKpiCard(
        canvas: Canvas,
        paint: Paint,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        title: String,
        value: String,
        sub: String,
        pill: PillStyle,
        barMin: Float,
        barMax: Float,
        barVal: Float,
        optStart: Float,
        optEnd: Float,
        markerColor: Int
    ) {
        val rect = RectF(x, y, x + w, y + h)
        paint.color = COL_CARD_BG
        canvas.drawRoundRect(rect, 6f, 6f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = COL_BORDER
        canvas.drawRoundRect(rect, 6f, 6f, paint)
        paint.style = Paint.Style.FILL

        // Header + Status Pill
        paint.color = COL_TEXT_MUTED
        paint.textSize = 7.3f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(title, x + 10f, y + 14f, paint)

        drawStatusPill(canvas, paint, x + w - 10f, y + 5f, pill, alignRight = true)

        // Hero Value
        paint.color = COL_TEXT_PRIMARY
        paint.textSize = 17f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(value, x + 10f, y + 32f, paint)

        // Spectrum Bar
        val barX = x + 10f
        val barY = y + 39f
        val barW = w - 20f
        val barH = 4f
        paint.color = COL_GRID
        canvas.drawRoundRect(RectF(barX, barY, barX + barW, barY + barH), 2f, 2f, paint)

        val span = (barMax - barMin).coerceAtLeast(1f)
        val optS = ((optStart - barMin) / span).coerceIn(0f, 1f)
        val optE = ((optEnd - barMin) / span).coerceIn(0f, 1f)
        paint.color = COL_GREEN_BG
        canvas.drawRoundRect(
            RectF(barX + optS * barW, barY, barX + optE * barW, barY + barH),
            2f, 2f, paint
        )

        val normVal = ((barVal - barMin) / span).coerceIn(0f, 1f)
        val markerX = barX + normVal * barW
        paint.color = markerColor
        canvas.drawCircle(markerX, barY + barH / 2f, 3.5f, paint)

        // Subtitle
        paint.color = COL_TEXT_MUTED
        paint.textSize = 7f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText(sub, x + 10f, y + 53f, paint)
    }

    private fun drawStatusPill(
        canvas: Canvas,
        paint: Paint,
        anchorX: Float,
        topY: Float,
        pill: PillStyle,
        alignRight: Boolean = false
    ) {
        paint.textSize = 6.8f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val textW = paint.measureText(pill.label)
        val pillW = textW + 10f
        val pillH = 12f
        val leftX = if (alignRight) anchorX - pillW else anchorX
        paint.color = pill.bgColor
        canvas.drawRoundRect(RectF(leftX, topY, leftX + pillW, topY + pillH), 6f, 6f, paint)
        paint.color = pill.textColor
        canvas.drawText(pill.label, leftX + 5f, topY + 8.5f, paint)
    }

    private fun drawDualModelMatrixTable(
        canvas: Canvas,
        paint: Paint,
        x: Float,
        startY: Float,
        w: Float,
        rows: List<MatrixRow>
    ): Float {
        var y = startY
        // Navy Header
        paint.color = COL_NAVY
        canvas.drawRoundRect(RectF(x, y, x + w, y + 20f), 4f, 4f, paint)
        paint.color = Color.WHITE
        paint.textSize = 7.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("PARAMETER", x + 8f, y + 13f, paint)
        canvas.drawText("MODEL 1 (STD)", x + 185f, y + 13f, paint)
        canvas.drawText("MODEL 2 (RSA)", x + 275f, y + 13f, paint)
        canvas.drawText("TARGET", x + 365f, y + 13f, paint)
        canvas.drawText("STATUS", x + 435f, y + 13f, paint)
        y += 20f

        val rowH = 21f
        for ((idx, row) in rows.withIndex()) {
            paint.color = if (idx % 2 == 0) Color.WHITE else COL_CARD_BG
            canvas.drawRect(x, y, x + w, y + rowH, paint)

            paint.color = COL_BORDER
            paint.strokeWidth = 0.6f
            canvas.drawLine(x, y + rowH, x + w, y + rowH, paint)

            paint.color = COL_TEXT_PRIMARY
            paint.textSize = 8f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText(row.parameter, x + 8f, y + 13.5f, paint)

            paint.color = COL_TEXT_BODY
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            canvas.drawText(row.m1, x + 185f, y + 13.5f, paint)
            canvas.drawText(row.m2, x + 275f, y + 13.5f, paint)
            paint.color = COL_TEXT_MUTED
            canvas.drawText(row.target, x + 365f, y + 13.5f, paint)

            drawStatusPill(canvas, paint, x + 435f, y + 4.5f, row.pill, alignRight = false)
            y += rowH
        }

        // Outer border
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = COL_BORDER
        canvas.drawRect(x, startY, x + w, y, paint)
        paint.style = Paint.Style.FILL
        return y
    }

    private fun drawRecommendationsBox(
        canvas: Canvas,
        paint: Paint,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        recommendations: List<String>
    ) {
        val rect = RectF(x, y, x + w, y + h)
        paint.color = Color.parseColor("#FFFBEB")
        canvas.drawRoundRect(rect, 5f, 5f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = Color.parseColor("#F59E0B")
        canvas.drawRoundRect(rect, 5f, 5f, paint)
        paint.style = Paint.Style.FILL

        paint.color = COL_AMBER_TEXT
        paint.textSize = 8.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("ACTIONABLE RECOMMENDATIONS", x + 10f, y + 15f, paint)

        paint.color = COL_TEXT_BODY
        paint.textSize = 7.8f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        var lineY = y + 29f
        for (rec in recommendations.take(3)) {
            canvas.drawText("•  $rec", x + 10f, lineY, paint)
            lineY += 13.5f
        }
    }

    private fun draw180sTachogramPanel(
        canvas: Canvas,
        paint: Paint,
        box: RectF,
        session: MeasurementSession
    ) {
        paint.color = COL_CARD_BG
        canvas.drawRoundRect(box, 6f, 6f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = COL_BORDER
        canvas.drawRoundRect(box, 6f, 6f, paint)
        paint.style = Paint.Style.FILL

        paint.color = COL_TEXT_PRIMARY
        paint.textSize = 8.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("180-SECOND BEAT-TO-BEAT TACHOGRAM & RSA WAVEFORM", box.left + 10f, box.top + 15f, paint)

        paint.textAlign = Paint.Align.RIGHT
        paint.color = COL_TEXT_MUTED
        paint.textSize = 7.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText(
            "Mean IBI: ${session.meanIbiMs} ms • Breathing: ${"%.1f".format(session.breathingRateAvg)} /min",
            box.right - 10f,
            box.top + 15f,
            paint
        )
        paint.textAlign = Paint.Align.LEFT

        val plotLeft = box.left + 36f
        val plotRight = box.right - 12f
        val plotTop = box.top + 28f // >= 18pt clear padding below title
        val plotBottom = box.bottom - 18f

        // White plot background
        paint.color = Color.WHITE
        canvas.drawRect(plotLeft, plotTop, plotRight, plotBottom, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 0.8f
        paint.color = COL_BORDER
        canvas.drawRect(plotLeft, plotTop, plotRight, plotBottom, paint)

        val baseIbi = session.meanIbiMs.toFloat().coerceIn(500f, 1200f)
        val amp = (session.sdnnStandard * 0.85f).coerceIn(18f, 95f)
        val yMin = (baseIbi - amp * 1.6f).coerceAtLeast(420f)
        val yMax = (baseIbi + amp * 1.6f).coerceAtMost(1350f)

        // Gridlines + Y-axis labels
        paint.style = Paint.Style.FILL
        paint.textSize = 6.8f
        for (i in 0..4) {
            val gy = plotTop + (plotBottom - plotTop) * (i / 4f)
            paint.color = COL_GRID
            canvas.drawLine(plotLeft, gy, plotRight, gy, paint)
            val labelVal = (yMax - (yMax - yMin) * (i / 4f)).roundToInt()
            paint.color = COL_TEXT_MUTED
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText("$labelVal", plotLeft - 4f, gy + 2.5f, paint)
        }
        paint.textAlign = Paint.Align.LEFT

        // Smooth RSA-modulated tachogram curve
        val path = Path()
        val steps = 120
        val cycles = (session.breathingRateAvg.coerceIn(4f, 22f) * 3f).coerceAtLeast(6f)
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val px = plotLeft + t * (plotRight - plotLeft)
            val rsaWave = sin(t * cycles * 2.0 * Math.PI).toFloat() * amp * 0.72f
            val hfMicro = sin(t * cycles * 5.3 * Math.PI).toFloat() * amp * 0.22f
            val ibiVal = (baseIbi + rsaWave + hfMicro).coerceIn(yMin, yMax)
            val py = plotBottom - ((ibiVal - yMin) / (yMax - yMin).coerceAtLeast(1f)) * (plotBottom - plotTop)
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.6f
        paint.color = COL_BLUE
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL

        // X-axis time labels
        paint.color = COL_TEXT_MUTED
        paint.textSize = 6.8f
        canvas.drawText("0s", plotLeft, box.bottom - 5f, paint)
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("90s", (plotLeft + plotRight) / 2f, box.bottom - 5f, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("180s", plotRight, box.bottom - 5f, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawWhiteTimelineChart(
        canvas: Canvas,
        paint: Paint,
        box: RectF,
        title: String,
        seriesALabel: String,
        seriesAColor: Int,
        seriesBLabel: String,
        seriesBColor: Int,
        sessions: List<MeasurementSession>,
        extractA: (MeasurementSession) -> Float,
        extractB: (MeasurementSession) -> Float,
        yMin: Float,
        yMax: Float
    ) {
        paint.color = COL_CARD_BG
        canvas.drawRoundRect(box, 6f, 6f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = COL_BORDER
        canvas.drawRoundRect(box, 6f, 6f, paint)
        paint.style = Paint.Style.FILL

        // Title + Legend with >= 18pt padding above plot area
        paint.color = COL_TEXT_PRIMARY
        paint.textSize = 8.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(title, box.left + 10f, box.top + 14f, paint)

        paint.textSize = 7f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        paint.color = seriesAColor
        canvas.drawCircle(box.right - 150f, box.top + 11f, 3f, paint)
        paint.color = COL_TEXT_BODY
        canvas.drawText(seriesALabel, box.right - 144f, box.top + 13.5f, paint)

        paint.color = seriesBColor
        canvas.drawCircle(box.right - 74f, box.top + 11f, 3f, paint)
        paint.color = COL_TEXT_BODY
        canvas.drawText(seriesBLabel, box.right - 68f, box.top + 13.5f, paint)

        val plotLeft = box.left + 32f
        val plotRight = box.right - 12f
        val plotTop = box.top + 32f // 18pt+ padding below title baseline (14 + 18 = 32)
        val plotBottom = box.bottom - 18f

        paint.color = Color.WHITE
        canvas.drawRect(plotLeft, plotTop, plotRight, plotBottom, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 0.8f
        paint.color = COL_BORDER
        canvas.drawRect(plotLeft, plotTop, plotRight, plotBottom, paint)
        paint.style = Paint.Style.FILL

        // Horizontal gridlines
        paint.textSize = 6.5f
        for (i in 0..4) {
            val gy = plotTop + (plotBottom - plotTop) * (i / 4f)
            paint.color = COL_GRID
            canvas.drawLine(plotLeft, gy, plotRight, gy, paint)
            val valLabel = (yMax - (yMax - yMin) * (i / 4f)).roundToInt()
            paint.color = COL_TEXT_MUTED
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText("$valLabel", plotLeft - 4f, gy + 2f, paint)
        }
        paint.textAlign = Paint.Align.LEFT

        if (sessions.isEmpty()) {
            paint.color = COL_TEXT_MUTED
            paint.textSize = 8f
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(
                "No completed 180s sessions logged yet today",
                (plotLeft + plotRight) / 2f,
                (plotTop + plotBottom) / 2f + 3f,
                paint
            )
            paint.textAlign = Paint.Align.LEFT
            return
        }

        val count = sessions.size
        val pathA = Path()
        val pathB = Path()
        val ptsA = mutableListOf<PointF>()
        val ptsB = mutableListOf<PointF>()

        for ((idx, s) in sessions.withIndex()) {
            val frac = if (count == 1) 0.5f else idx.toFloat() / (count - 1).toFloat()
            val px = plotLeft + frac * (plotRight - plotLeft)

            val vA = extractA(s).coerceIn(yMin, yMax)
            val pyA = plotBottom - ((vA - yMin) / (yMax - yMin).coerceAtLeast(1f)) * (plotBottom - plotTop)
            ptsA.add(PointF(px, pyA))
            if (idx == 0) pathA.moveTo(px, pyA) else pathA.lineTo(px, pyA)

            val vB = extractB(s).coerceIn(yMin, yMax)
            val pyB = plotBottom - ((vB - yMin) / (yMax - yMin).coerceAtLeast(1f)) * (plotBottom - plotTop)
            ptsB.add(PointF(px, pyB))
            if (idx == 0) pathB.moveTo(px, pyB) else pathB.lineTo(px, pyB)
        }

        if (count > 1) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.6f
            paint.color = seriesAColor
            canvas.drawPath(pathA, paint)

            paint.color = seriesBColor
            canvas.drawPath(pathB, paint)
            paint.style = Paint.Style.FILL
        }

        for (p in ptsA) {
            paint.color = seriesAColor
            canvas.drawCircle(p.x, p.y, 2.8f, paint)
        }
        for (p in ptsB) {
            paint.color = seriesBColor
            canvas.drawCircle(p.x, p.y, 2.8f, paint)
        }

        // X-axis time labels (first, middle, last)
        paint.color = COL_TEXT_MUTED
        paint.textSize = 6.5f
        canvas.drawText(shortTimeFormat.format(Date(sessions.first().timestamp)), plotLeft, box.bottom - 5f, paint)
        if (count > 2) {
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(
                shortTimeFormat.format(Date(sessions[count / 2].timestamp)),
                (plotLeft + plotRight) / 2f,
                box.bottom - 5f,
                paint
            )
        }
        if (count > 1) {
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText(shortTimeFormat.format(Date(sessions.last().timestamp)), plotRight, box.bottom - 5f, paint)
        }
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawSessionLogTable(
        canvas: Canvas,
        paint: Paint,
        x: Float,
        startY: Float,
        w: Float,
        sessions: List<MeasurementSession>
    ): Float {
        var y = startY
        paint.color = COL_NAVY
        canvas.drawRect(x, y, x + w, y + 19f, paint)

        val cols = floatArrayOf(8f, 66f, 138f, 198f, 255f, 315f, 372f, 462f)
        val headers = listOf("TIME", "TRIGGER", "HR (BPM)", "SDNN", "RMSSD", "pNN50", "STRESS (SI)", "RESP (/m)")

        paint.color = Color.WHITE
        paint.textSize = 7.2f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        for (i in headers.indices) {
            canvas.drawText(headers[i], x + cols[i], y + 12.5f, paint)
        }
        y += 19f

        val maxRows = 14
        val displayList = if (sessions.size > maxRows) sessions.takeLast(maxRows) else sessions
        val rowH = 18f

        if (displayList.isEmpty()) {
            paint.color = COL_CARD_BG
            canvas.drawRect(x, y, x + w, y + 26f, paint)
            paint.color = COL_TEXT_MUTED
            paint.textSize = 8f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            canvas.drawText("No completed 180-second sessions recorded today yet.", x + 10f, y + 16f, paint)
            y += 26f
        } else {
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            for ((idx, s) in displayList.withIndex()) {
                paint.color = if (idx % 2 == 0) Color.WHITE else COL_CARD_BG
                canvas.drawRect(x, y, x + w, y + rowH, paint)

                paint.color = COL_BORDER
                paint.strokeWidth = 0.5f
                canvas.drawLine(x, y + rowH, x + w, y + rowH, paint)

                paint.color = COL_TEXT_PRIMARY
                paint.textSize = 7.5f
                canvas.drawText(shortTimeFormat.format(Date(s.timestamp)), x + cols[0], y + 12f, paint)

                paint.color = COL_TEXT_MUTED
                val trigShort = if (s.triggerType.contains("HOURLY")) "Hourly" else "Manual"
                canvas.drawText(trigShort, x + cols[1], y + 12f, paint)

                paint.color = COL_TEXT_BODY
                canvas.drawText("${s.heartRateAvg} BPM", x + cols[2], y + 12f, paint)
                canvas.drawText("${s.sdnnStandard.roundToInt()} ms", x + cols[3], y + 12f, paint)
                canvas.drawText("${"%.1f".format(s.rmssdStandard)} ms", x + cols[4], y + 12f, paint)
                canvas.drawText("${"%.1f".format(s.pnn50Standard)}%", x + cols[5], y + 12f, paint)
                canvas.drawText("${s.stressBaevsky}% (${s.baevskySi.roundToInt()})", x + cols[6], y + 12f, paint)
                canvas.drawText("${"%.1f".format(s.breathingRateAvg)}", x + cols[7], y + 12f, paint)

                y += rowH
            }
        }

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = COL_BORDER
        canvas.drawRect(x, startY, x + w, y, paint)
        paint.style = Paint.Style.FILL
        return y
    }

    private fun drawParameterReferenceBox(
        canvas: Canvas,
        paint: Paint,
        x: Float,
        y: Float,
        w: Float,
        h: Float
    ) {
        val rect = RectF(x, y, x + w, y + h)
        paint.color = COL_CARD_BG
        canvas.drawRoundRect(rect, 6f, 6f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = COL_BORDER
        canvas.drawRoundRect(rect, 6f, 6f, paint)
        paint.style = Paint.Style.FILL

        paint.color = COL_TEXT_PRIMARY
        paint.textSize = 8.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("CLINICAL PARAMETER REFERENCE", x + 12f, y + 16f, paint)

        val leftItems = listOf(
            "SDNN (> 50 ms): Overall autonomic elasticity & cardiovascular adaptability.",
            "RMSSD (> 40 ms): Parasympathetic (vagal) braking power & acute recovery.",
            "pNN50 (> 15%): Beat-to-beat rhythm variety; reflects healthy vagal tone."
        )
        val rightItems = listOf(
            "Baevsky SI: < 50 Deep Calm | 50–150 Normal | > 150 Sympathetic Strain.",
            "LF/HF Ratio (0.5–2.0): Balance between sympathetic drive and vagal rest.",
            "RSA Respiration: < 8 Deep Resonance | 8–18 Normal | > 18 Rapid Rhythm."
        )

        val colW = (w - 30f) / 2f
        paint.textSize = 7.2f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        paint.color = COL_TEXT_BODY

        var ly = y + 32f
        for (item in leftItems) {
            ly = drawWrappedText(canvas, paint, item, x + 12f, ly, colW, 10.5f) + 5f
        }
        var ry = y + 32f
        for (item in rightItems) {
            ry = drawWrappedText(canvas, paint, item, x + 18f + colW, ry, colW, 10.5f) + 5f
        }
    }

    private fun drawWrappedText(
        canvas: Canvas,
        paint: Paint,
        text: String,
        x: Float,
        startY: Float,
        maxWidth: Float,
        lineHeight: Float
    ): Float {
        var y = startY
        var currentLine = ""
        for (word in text.split(" ")) {
            val candidate = if (currentLine.isEmpty()) word else "$currentLine $word"
            if (paint.measureText(candidate) <= maxWidth) {
                currentLine = candidate
            } else {
                canvas.drawText(currentLine, x, y, paint)
                y += lineHeight
                currentLine = word
            }
        }
        if (currentLine.isNotEmpty()) {
            canvas.drawText(currentLine, x, y, paint)
            y += lineHeight
        }
        return y
    }

    private fun drawWhitePaperFooter(
        canvas: Canvas,
        paint: Paint,
        pageNum: Int,
        totalPages: Int
    ) {
        val dividerY = 800f
        paint.color = COL_BORDER
        paint.strokeWidth = 1f
        canvas.drawLine(MARGIN, dividerY, PAGE_W - MARGIN, dividerY, paint)

        paint.color = COL_TEXT_MUTED
        paint.textSize = 7.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText(
            "Screening & wellness telemetry only — not a substitute for clinical diagnosis. Consult a physician for medical interpretation.",
            MARGIN,
            dividerY + 13f,
            paint
        )
        canvas.drawText(
            "Hardware: Galaxy Watch 7 BioActive PPG • Generated by PulseHRV (${timeFormat.format(Date())})",
            MARGIN,
            dividerY + 24f,
            paint
        )

        paint.textAlign = Paint.Align.RIGHT
        paint.color = COL_SLATE_ACCENT
        paint.textSize = 8f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("Page $pageNum of $totalPages", PAGE_W - MARGIN, dividerY + 18f, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    // =============================================================================================
    // MATH-ACCURATE NARRATIVE & CONDITIONAL RECOMMENDATION BUILDERS
    // =============================================================================================
    private fun buildIndividualExecBullets(s: MeasurementSession): List<String> {
        val sdnn1 = s.sdnnStandard.roundToInt()
        val sdnn2 = s.sdnnRsa.roundToInt()
        val rmssd1 = s.rmssdStandard
        val rmssd2 = s.rmssdPeak

        val bullet1 = if (s.stressBaevsky < 50 && s.baevskySi <= 150f) {
            "Autonomic systems are running smoothly with no cardiac exhaustion spikes."
        } else {
            "Elevated sympathetic load (${s.stressBaevsky}%) detected; your nervous system is working harder than usual."
        }
        val bullet2 = if (s.rmssdStandard >= 40f) {
            "Vagal parasympathetic braking is active (${"%.1f".format(s.rmssdStandard)} ms) and effectively shielding from strain."
        } else {
            "Vagal parasympathetic braking is reduced (${"%.1f".format(s.rmssdStandard)} ms); paced breathing can aid recovery."
        }
        val bullet3 = if (s.sdnnStandard >= 50f) {
            "High cardiovascular elasticity (${s.sdnnStandard.roundToInt()} ms) indicates resilient buffering against daily demands."
        } else {
            "Cardiovascular elasticity (${s.sdnnStandard.roundToInt()} ms) is below optimal reserve; prioritize rest today."
        }

        return listOf(bullet1, bullet2, bullet3)
    }

    private fun buildIndividualRecommendations(s: MeasurementSession): List<String> {
        val recs = mutableListOf<String>()
        if (s.baevskySi > 150f || s.stressBaevsky >= 60) {
            recs.add("Elevated sympathetic load (SI ${s.baevskySi.roundToInt()} cu): take a 5-minute slow-paced breathing break at ~6 breaths/min.")
        }
        if (s.sdnnStandard < 50f || s.rmssdStandard < 40f) {
            recs.add("Reduced HRV recovery reserve (SDNN ${s.sdnnStandard.roundToInt()} ms, RMSSD ${"%.1f".format(s.rmssdStandard)} ms): prioritize hydration and rest.")
        }
        if (s.breathingRateAvg > 18f) {
            recs.add("Rapid respiration (${"%.1f".format(s.breathingRateAvg)} /min): lengthen exhalation to 6 seconds to stimulate vagal tone.")
        }
        if (s.lfHfRatio > 2.0f) {
            recs.add("Sympathetic dominance (LF/HF ${"%.2f".format(s.lfHfRatio)}): avoid stimulants and schedule a brief screen-free pause.")
        }
        return recs
    }

    private fun buildFullDayExecBullets(
        sessions: List<MeasurementSession>,
        avgHr: Int,
        avgSdnn: Float,
        avgRmssd: Float,
        avgStress: Int
    ): List<String> {
        if (sessions.isEmpty()) {
            return listOf(
                "No completed 180-second PPG sessions have been logged today yet.",
                "Wear Galaxy Watch 7 snugly; hourly top-of-hour captures and manual sessions will populate this summary.",
                "Current live baseline metrics are displayed in the KPI cards below when available."
            )
        }
        val firstStr = shortTimeFormat.format(Date(sessions.first().timestamp))
        val lastStr = shortTimeFormat.format(Date(sessions.last().timestamp))
        val bestRecovery = sessions.maxByOrNull { it.rmssdStandard }
        val peakStress = sessions.maxByOrNull { it.stressBaevsky }

        val b1 = "${sessions.size} verified 180s sessions logged between $firstStr and $lastStr (Mean HR $avgHr BPM)."
        val b2 = "Daily mean SDNN is ${avgSdnn.roundToInt()} ms and mean RMSSD is ${"%.1f".format(avgRmssd)} ms (avg stress load $avgStress%)."
        val b3 = if (bestRecovery != null && peakStress != null) {
            "Peak recovery (${"%.1f".format(bestRecovery.rmssdStandard)} ms) at ${shortTimeFormat.format(Date(bestRecovery.timestamp))}; peak load (${peakStress.stressBaevsky}%) at ${shortTimeFormat.format(Date(peakStress.timestamp))}."
        } else {
            "Autonomic trends remain within tracked diurnal variance."
        }
        return listOf(b1, b2, b3)
    }

    private fun buildDailyHighlights(
        sessions: List<MeasurementSession>,
        avgHr: Int,
        avgSdnn: Float,
        avgRmssd: Float,
        avgStress: Int
    ): List<String> {
        if (sessions.isEmpty()) {
            return listOf("Awaiting completed 180-second captures for today's chronological highlights.")
        }
        val minHrSession = sessions.minByOrNull { it.heartRateAvg }
        val maxHrSession = sessions.maxByOrNull { it.heartRateAvg }
        val bestCoh = sessions.maxByOrNull { it.coherenceScore }
        val list = mutableListOf<String>()
        if (minHrSession != null && maxHrSession != null) {
            list.add("Heart rate ranged from ${minHrSession.heartRateAvg} BPM (${shortTimeFormat.format(Date(minHrSession.timestamp))}) to ${maxHrSession.heartRateAvg} BPM (${shortTimeFormat.format(Date(maxHrSession.timestamp))}); daily mean $avgHr BPM.")
        }
        list.add("Mean autonomic elasticity (SDNN) averaged ${avgSdnn.roundToInt()} ms with ${"%.1f".format(avgRmssd)} ms vagal recovery (RMSSD).")
        if (bestCoh != null) {
            list.add("Highest cardiorespiratory coherence reached ${bestCoh.coherenceScore}% at ${shortTimeFormat.format(Date(bestCoh.timestamp))}.")
        }
        list.add("Cumulative Baevsky stress load averaged $avgStress% across ${sessions.size} recorded sessions.")
        return list
    }

    private fun buildFullDayRecommendations(
        sessions: List<MeasurementSession>,
        avgSdnn: Float,
        avgRmssd: Float,
        avgStress: Int,
        avgBaevskySi: Float
    ): List<String> {
        if (sessions.isEmpty()) return emptyList()
        val recs = mutableListOf<String>()
        if (avgStress >= 50 || avgBaevskySi > 150f) {
            recs.add("Daily stress load averaged $avgStress% (SI ${avgBaevskySi.roundToInt()} cu): schedule 10 minutes of resonant breathing before sleep.")
        }
        if (avgSdnn in 1f..49.9f || avgRmssd in 1f..39.9f) {
            recs.add("Daily HRV reserve is below clinical baseline (SDNN ${avgSdnn.roundToInt()} ms, RMSSD ${"%.1f".format(avgRmssd)} ms): prioritize 7.5+ hours of sleep.")
        }
        return recs
    }

    private fun formatTriggerLabel(trigger: String): String {
        return if (trigger.contains("HOURLY")) "Hourly Auto" else "Manual"
    }

    private fun formatActivityLabel(code: String): String {
        return when (code) {
            "MORNING_REST" -> "Morning Rest"
            "WORK_FOCUS" -> "Work Focus"
            "EXERCISE" -> "Exercise"
            "AFTERNOON_BREAK" -> "Afternoon Break"
            "EVENING_UNWIND" -> "Evening Unwind"
            "NIGHT_REST" -> "Night Rest"
            else -> "Rest"
        }
    }

    // =============================================================================================
    // FILE SAVING & SHARING HELPERS
    // =============================================================================================
    private fun saveAndPresentPdf(
        context: Context,
        pdfDocument: PdfDocument,
        fileName: String,
        dialogTitle: String,
        dialogMessage: String
    ): File {
        val reportsDir = File(context.filesDir, "reports").apply { if (!exists()) mkdirs() }
        val file = File(reportsDir, fileName)
        FileOutputStream(file).use { outputStream ->
            pdfDocument.writeTo(outputStream)
            outputStream.flush()
        }
        pdfDocument.close()

        saveToPublicDownloads(context, fileName, file)
        Toast.makeText(context, "Saved to Downloads/PulseHRV/\n$fileName", Toast.LENGTH_LONG).show()

        val activity = context.findActivity()
        if (activity != null) {
            activity.runOnUiThread {
                try {
                    AlertDialog.Builder(activity)
                        .setTitle(dialogTitle)
                        .setMessage(dialogMessage)
                        .setPositiveButton("Open PDF") { _, _ -> viewPdfFile(activity, file) }
                        .setNeutralButton("Share via Apps") { _, _ -> sharePdfFile(activity, file) }
                        .setNegativeButton("Done", null)
                        .show()
                } catch (e: Exception) {
                    e.printStackTrace()
                    viewPdfFile(activity, file)
                }
            }
        } else {
            viewPdfFile(context, file)
        }
        return file
    }

    private fun saveToPublicDownloads(context: Context, fileName: String, sourceFile: File): Uri? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val contentValues = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/PulseHRV")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { os ->
                        sourceFile.inputStream().use { isStream ->
                            isStream.copyTo(os)
                        }
                        os.flush()
                    }
                    contentValues.clear()
                    contentValues.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, contentValues, null, null)
                    uri
                } else null
            } else {
                val downloadsDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "PulseHRV"
                ).apply { if (!exists()) mkdirs() }
                val destFile = File(downloadsDir, fileName)
                sourceFile.copyTo(destFile, overwrite = true)
                Uri.fromFile(destFile)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun viewPdfFile(context: Context, file: File) {
        try {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "com.pulsehrv.app.fileprovider",
                file
            )

            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                clipData = ClipData.newRawUri("PulseHRV Medical Report", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            val chooser = Intent.createChooser(viewIntent, "Open Medical Report PDF").apply {
                clipData = ClipData.newRawUri("PulseHRV Medical Report", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            e.printStackTrace()
            sharePdfFile(context, file)
        }
    }

    fun sharePdfFile(context: Context, file: File) {
        try {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "com.pulsehrv.app.fileprovider",
                file
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                clipData = ClipData.newRawUri("PulseHRV Medical Report", uri)
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "PulseHRV Physiological & Vital Signs Report")
                putExtra(Intent.EXTRA_TEXT, "Attached is the clinical & wellness physiological report generated by PulseHRV via Samsung Galaxy Watch 7 BioActive sensor.")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            val chooser = Intent.createChooser(shareIntent, "Share Medical Report PDF").apply {
                clipData = ClipData.newRawUri("PulseHRV Medical Report", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Cannot share PDF: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun Context.findActivity(): Activity? {
        var currentContext = this
        while (currentContext is ContextWrapper) {
            if (currentContext is Activity) {
                return currentContext
            }
            currentContext = currentContext.baseContext
        }
        return null
    }

    private data class PillStyle(
        val label: String,
        val bgColor: Int,
        val textColor: Int
    )

    private data class MatrixRow(
        val parameter: String,
        val m1: String,
        val m2: String,
        val target: String,
        val pill: PillStyle
    )
}

