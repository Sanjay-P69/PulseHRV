package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.ReadingTrends
import org.junit.Assert.*
import org.junit.Test

class TodaySummaryTest {
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val today = ReadingTrends.dayStart(1_797_500_000_000L)
    private val now = today + 15 * hour

    private fun s(id: String, daysAgo: Int, atHour: Int, rmssd: Float, trigger: String = "HOURLY_SCHEDULED", low: Boolean = false) =
        MeasurementSession(id = id, timestamp = today - daysAgo * day + atHour * hour, rmssdStandard = rmssd, heartRateAvg = 60, triggerType = trigger, isLowQuality = low)

    private val past = (1..10).flatMap { listOf(s("m$it", it, 7, 40f + it, "MORNING"), s("d$it", it, 14, 34f + it)) } // daytime 35..44
    private val morning = s("m", 0, 7, 53f, "MORNING")
    private val noon = s("n", 0, 12, 40f)
    private val lowNow = s("low", 0, 13, 20f)

    private fun of(list: List<MeasurementSession>, handled: String? = null, sleep: List<HealthConnectRepository.Sleep> = emptyList(), workouts: List<HealthConnectRepository.Workout> = emptyList()) =
        TodaySummary.of(list, ReadingInsights.baseline(list, now), sleep, workouts, now, handled)

    @Test fun mainResultIsTheLatestClearReading() = assertEquals("low", of(past + morning + noon + lowNow).main?.id)
    @Test fun thisMorningStaysInItsOwnLine() = assertEquals("m", of(past + morning + noon + lowNow).morning?.reading?.id)
    @Test fun mainResult_withoutMorning_isTodaysLatestClean() = assertEquals("n", of(past + noon + s("bad", 0, 14, 5f, low = true)).main?.id)
    @Test fun mainResult_withNothingToday_isTheLastReading() = assertEquals("d1", of(past).main?.id)
    @Test fun noReadings() { val t = of(emptyList()); assertNull(t.main); assertNull(t.lowReading); assertTrue(t.readings.isEmpty()) }

    @Test fun readingsAreNewestFirst() = assertEquals(listOf("low", "n", "m"), of(past + morning + noon + lowNow).readings.map { it.id })

    @Test fun aMissedMorning_theNextClearOneStandsIn_andSaysWhy() {
        val skip = com.pulsehrv.app.mobile.SkippedReadings.Skip(today + 7 * hour + 180_000, "OFF_BODY")
        val eight = s("e", 0, 8, 38f)
        val t = TodaySummary.of(past + eight + noon, ReadingInsights.baseline(past, now), emptyList(), emptyList(), now, skips = listOf(skip))
        assertEquals("e", t.morning?.reading?.id); assertTrue(t.morning!!.late); assertEquals("not on the wrist", t.morning!!.missed)
        assertTrue("a stand-in also in the week", t.week.days.last().late); assertEquals(38f, t.week.days.last().rmssd)
        assertEquals(listOf(TodaySummary.Why.OFF_WRIST), t.notTaken.map { it.why })
    }

    @Test fun poorAndZeroReadingsAreNotTaken_neverInTheList() {
        val zero = s("z", 0, 9, 0f, low = true); val poor = s("p", 0, 10, 12f, low = true)
        val t = of(past + morning + zero + poor + noon)
        assertEquals(listOf("n", "m"), t.readings.map { it.id })
        assertEquals(2, t.notTaken.size); assertTrue(t.notTaken.all { it.why == TodaySummary.Why.POOR })
        assertTrue(t.notTaken.last().detail.contains("0 ms"))
    }

    @Test fun aReadingSoonAfterAWorkoutIsMarked() {
        val t = TodaySummary.of(past + noon, ReadingInsights.baseline(past, now), emptyList(), emptyList(), now, workoutEnds = listOf(today + 11 * hour + 30 * 60_000))
        assertEquals(setOf("n"), t.afterWorkout)
    }

    @Test fun nextStep_onlyWhenLatestCleanReadingIsBelowNormal() {
        assertNull(of(past + morning + noon).lowReading)
        assertEquals("low", of(past + morning + noon + lowNow).lowReading?.id)
        assertNull("a later normal reading clears it", of(past + lowNow + s("ok", 0, 14, 40f)).lowReading)
        assertNull("poor readings never trigger it", of(past + noon + s("bad", 0, 14, 5f, low = true)).lowReading)
        assertNull("yesterday's low reading doesn't", of(past + s("y", 1, 20, 10f)).lowReading)
    }

    @Test fun nextStep_staysHiddenUntilANewLowReading() {
        assertNull(of(past + lowNow, handled = "low").lowReading)
        assertEquals("low2", of(past + lowNow + s("low2", 0, 14, 21f), handled = "low").lowReading?.id)
    }

    @Test fun lastSevenMornings_oldestFirst_withGaps() {
        val w = of(past.filter { it.id != "m3" } + morning + noon).week
        assertTrue(w.mornings)
        assertEquals(listOf(46f, 45f, 44f, null, 42f, 41f, 53f), w.days.map { it.rmssd })
        assertEquals(today, w.days.last().dayStart)
    }

    @Test fun withoutMorningReadings_dailyMiddleValuesAreShown() {
        val w = of(past.filter { !it.isMorning } + noon).week
        assertFalse(w.mornings)
        assertEquals(40f, w.days.last().rmssd)
    }

    @Test fun sleepIsTimeAsleep_notTimeInBed_andOnlyWalksCount() {
        val sleep = HealthConnectRepository.Sleep(today - hour, today + 7 * hour, mapOf("Awake" to 35L, "Deep" to 90L))
        val walk = HealthConnectRepository.Workout(today + 8 * hour, today + 8 * hour + 32 * 60_000, "Walking", null)
        val run = HealthConnectRepository.Workout(today + 9 * hour, today + 10 * hour, "Running", null)
        val t = of(past + morning, sleep = listOf(sleep), workouts = listOf(walk, run))
        assertEquals(445L, t.asleepMin)
        assertEquals(32L, t.walkedMin)
    }

    /** Build list 1.3: for the same day, Today, History and the PDF give one word and one sentence. */
    @Test fun todayAndTheDailySummaryAgree() {
        val all = past + morning + noon + lowNow
        val b = ReadingInsights.baseline(all, now)
        val word = ReadingInsights.state(of(all).main!!, b)
        val brief = ReadingInsights.dailyBriefing(all.filter { it.timestamp >= today }, nightSummary(all, b, emptyList(), today), b, now)
        assertEquals("${word.title}. ${word.sentence}", brief.headline)
        assertTrue(brief.recommended.startsWith(word.advice))
    }
}
