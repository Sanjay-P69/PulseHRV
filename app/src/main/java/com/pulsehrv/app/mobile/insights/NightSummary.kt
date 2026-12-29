package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ReadingInsights

private const val HOUR_MS = 60 * 60 * 1000L

/** Samsung sleep for the night ending on [day]: the longest session ending 18:00 the day before to 14:00 on [day]. */
fun sleepFor(sleep: List<HealthConnectRepository.Sleep>, day: Long): NightInsight.SleepInfo? =
    sleep.filter { it.end in (day - 6 * HOUR_MS)..(day + 14 * HOUR_MS) }.maxByOrNull { it.durationMin }
        ?.let { NightInsight.SleepInfo(it.start, it.end, it.stages, it.awakenings) }

/** The night that ends on the morning of [day] (a midnight). The only place it is worked out: Today, History and the PDFs all use this. */
fun nightSummary(
    sessions: List<MeasurementSession>, baseline: ReadingInsights.Baseline, sleep: List<HealthConnectRepository.Sleep>, day: Long
): NightInsight.Summary = NightInsight.summarize(
    day,
    sessions.filter { !it.isExercise }.map {
        NightInsight.Point(it.timestamp, it.rmssdStandard, it.heartRateAvg, it.baevskySi, it.stressBaevsky, it.isLowQuality)
    },
    { d -> sleepFor(sleep, d) },
    baseline.hr, baseline.si,
    strapFor = com.pulsehrv.app.mobile.strap.StrapNights::figures
)
