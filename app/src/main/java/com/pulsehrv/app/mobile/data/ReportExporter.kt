package com.pulsehrv.app.mobile.data

import android.content.Context
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.PdfReportGenerator
import com.pulsehrv.app.mobile.TelemetryPacket

/**
 * Makes a PDF and offers it to the user. [screen] must be the screen's own context (the Activity):
 * the "Report ready" Open / Share dialog needs it. Replaced by a fake in tests.
 */
interface ReportExporter {
    fun shareDay(screen: Context, readings: List<MeasurementSession>, packet: TelemetryPacket)
    fun shareReading(screen: Context, session: MeasurementSession)
    /** The 7/30/90-day report from all readings. */
    fun sharePeriod(screen: Context, sessions: List<MeasurementSession>, days: Int)
}

class PdfReportExporter : ReportExporter {
    override fun shareDay(screen: Context, readings: List<MeasurementSession>, packet: TelemetryPacket) {
        PdfReportGenerator.generateFullDaySummaryReport(screen, readings, packet)
    }
    override fun shareReading(screen: Context, session: MeasurementSession) {
        PdfReportGenerator.generateAndShareReport(screen, session, emptyList())
    }
    override fun sharePeriod(screen: Context, sessions: List<MeasurementSession>, days: Int) {
        PdfReportGenerator.generatePeriodReport(screen, sessions, days)
    }
}
