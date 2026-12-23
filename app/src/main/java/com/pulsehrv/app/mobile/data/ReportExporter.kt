package com.pulsehrv.app.mobile.data

import android.content.Context
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.PdfReportGenerator
import com.pulsehrv.app.mobile.NightPdfReport
import com.pulsehrv.app.mobile.TelemetryPacket
import com.pulsehrv.app.mobile.insights.NightInsight

/**
 * Makes a PDF and offers it to the user. [screen] must be the screen's own context (the Activity):
 * the "Report ready" Open / Share dialog needs it. Replaced by a fake in tests.
 */
interface ReportExporter {
    fun shareDay(screen: Context, readings: List<MeasurementSession>, packet: TelemetryPacket)
    fun shareReading(screen: Context, session: MeasurementSession)
    /** Opens one reading's PDF at once; nothing is saved to Downloads. */
    fun viewReading(screen: Context, session: MeasurementSession)
    /** The 7- or 30-day report from all readings. */
    fun sharePeriod(screen: Context, sessions: List<MeasurementSession>, days: Int)
    /** One night: verdict, night HRV chart, sleep, balance, last 7 nights and the night's readings. */
    fun shareNight(screen: Context, night: NightInsight.Summary, readings: List<MeasurementSession>)
}

class PdfReportExporter : ReportExporter {
    override fun shareDay(screen: Context, readings: List<MeasurementSession>, packet: TelemetryPacket) {
        PdfReportGenerator.generateFullDaySummaryReport(screen, readings, packet)
    }
    override fun shareReading(screen: Context, session: MeasurementSession) {
        PdfReportGenerator.generateAndShareReport(screen, session)
    }
    override fun viewReading(screen: Context, session: MeasurementSession) {
        PdfReportGenerator.generateAndShareReport(screen, session, viewOnly = true)
    }
    override fun sharePeriod(screen: Context, sessions: List<MeasurementSession>, days: Int) {
        PdfReportGenerator.generatePeriodReport(screen, sessions, days)
    }
    override fun shareNight(screen: Context, night: NightInsight.Summary, readings: List<MeasurementSession>) {
        NightPdfReport.generate(screen, night, readings)
    }
}
