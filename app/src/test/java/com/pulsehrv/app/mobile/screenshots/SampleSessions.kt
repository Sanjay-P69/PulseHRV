package com.pulsehrv.app.mobile.screenshots

import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.ReadingTrends
import com.pulsehrv.app.mobile.SkippedReadings

/**
 * Fixed sample readings for screenshot tests.
 *
 * Times are relative to the start of *today*. Several screens read the real clock (e.g. "today",
 * dates in headers), so absolute dates would drift. CI draws the base branch and the PR in the same
 * run, so both sides see the same "today" and only real UI changes show up as differences.
 */
object SampleSessions {
    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR

    val today: Long = ReadingTrends.dayStart(System.currentTimeMillis())

    private fun reading(
        id: String,
        dayOffset: Int,
        hour: Int,
        rmssd: Float,
        hr: Int,
        stress: Int,
        energy: Int,
        trigger: String = "HOURLY_SCHEDULED",
        interval: String = "1H",
        lowQuality: Boolean = false,
        tags: String = "",
    ) = MeasurementSession(
        id = id,
        timestamp = today - dayOffset * DAY + hour * HOUR,
        triggerType = trigger,
        intervalMode = if (trigger == "HOURLY_SCHEDULED") interval else "",
        durationSeconds = if (trigger == "MORNING") 120 else 180,
        heartRateAvg = hr, heartRateMin = hr - 6, heartRateMax = hr + 9,
        meanIbiMs = 60_000 / hr,
        rawIbiCount = 190, validIbiCount = if (lowQuality) 72 else 184,
        artifactRatio = if (lowQuality) 0.31f else 0.03f,
        isLowQuality = lowQuality,
        rmssdStandard = rmssd, sdnnStandard = rmssd * 1.25f, pnn50Standard = rmssd / 3f,
        stressBaevsky = stress, energyWelltory = energy,
        baevskySi = stress * 2.5f, modaMs = 60_000 / hr, amo50Pct = 38f, mxdmnSec = 0.21f,
        lfHfRatio = 1.4f, coherenceScore = 46, breathingRateAvg = 14.5f,
        tags = tags,
    )

    /** 14 days: one morning and three auto readings a day, a slow upward trend, a few bad days. */
    val history: List<MeasurementSession> = (13 downTo 0).flatMap { d ->
        val trend = (13 - d) * 0.8f
        val badDay = d == 9 || d == 4
        listOf(
            reading("m$d", d, 7, 42f + trend, 58, 34, 71, trigger = "MORNING"),
            reading("a${d}_10", d, 10, (if (badDay) 24f else 36f) + trend, if (badDay) 78 else 66, if (badDay) 61 else 42, if (badDay) 38 else 60,
                tags = if (badDay) "poor sleep,coffee" else ""),
            reading("a${d}_14", d, 14, 33f + trend, 70, 47, 55, lowQuality = d == 2),
            reading("a${d}_18", d, 18, 38f + trend, 64, 39, 63, tags = if (d % 3 == 0) "exercise" else ""),
        )
    }.filter { it.timestamp <= System.currentTimeMillis() || it.timestamp < today }

    /** Night auto readings (hours 0–5) for the last 7 nights; last night rises through the night. */
    val nights: List<MeasurementSession> = (6 downTo 0).flatMap { d ->
        (0..5).map { h ->
            val base = if (d == 3) 30f else 40f
            val rise = if (d == 0) h * 3f else h * 1f
            reading("n${d}_$h", d, h, base + rise, 56 - h, 30, 65, interval = "NIGHT")
        }
    }

    /** Readings from today, fixed so the "today" cards always have content. */
    val todayReadings: List<MeasurementSession> = listOf(
        reading("t1", 0, 7, 53f, 57, 30, 76, trigger = "MORNING"),
        reading("t2", 0, 9, 47f, 62, 36, 68, trigger = "MANUAL_180S", tags = "coffee"),
        reading("t3", 0, 11, 31f, 72, 55, 44, lowQuality = true),
    )

    val latest: MeasurementSession = todayReadings[1]
    val lowQuality: MeasurementSession = todayReadings[2]

    val baseline: ReadingInsights.Baseline = ReadingInsights.baseline(history, today + 12 * HOUR)

    fun at(hour: Int): Long = today + hour * HOUR

    /** The day of the approved Today design: a good morning, then one low reading at 1 PM. */
    fun todayState(upToHour: Int): com.pulsehrv.app.mobile.ui.today.TodayUiState {
        val mornings = listOf(41f, 44f, 39f, 47f, 45f, 49f)
        val past = (1..30).flatMap { d ->
            listOf(reading("pm$d", d, 7, if (d <= 6) mornings[6 - d] else 38f + d % 9, 58, 34, 66, trigger = "MORNING"),
                reading("pa$d", d, 11, 34f + d % 7, 64, 40, 60), reading("pb$d", d, 16, 41f + d % 8, 62, 38, 62))
        }
        val day = listOf(
            reading("t0", 0, 2, 50f, 56, 30, 70, interval = "NIGHT"), reading("t1", 0, 4, 54f, 54, 28, 72, interval = "NIGHT"),
            reading("t2", 0, 7, 53f, 57, 36, 68, trigger = "MORNING"), reading("t3", 0, 9, 44f, 66, 42, 61),
            reading("t4", 0, 13, 31f, 78, 58, 44)
        ).filter { it.timestamp <= at(upToHour) }
        val sleep = com.pulsehrv.app.mobile.HealthConnectRepository.Sleep(today - HOUR, today + 6 * HOUR + 40 * 60_000L, mapOf("Deep" to 70L, "REM" to 95L, "Light" to 260L, "Awake" to 35L))
        val walk = com.pulsehrv.app.mobile.HealthConnectRepository.Workout(at(8), at(8) + 32 * 60_000L, "Walking", null)
        val all = past + day
        val b = ReadingInsights.baseline(all, at(upToHour))
        return com.pulsehrv.app.mobile.ui.today.TodayUiState(b,
            com.pulsehrv.app.mobile.insights.TodaySummary.of(all, b, listOf(sleep), listOf(walk), at(upToHour)), all)
    }

    val skips: List<SkippedReadings.Skip> = listOf(
        // Production reason codes, so the picture shows the real wording from SkippedReadings.describe().
        SkippedReadings.Skip(today + 2 * HOUR, "CHARGING"),
        SkippedReadings.Skip(today + 4 * HOUR, "OFF_BODY"),
    )
}
