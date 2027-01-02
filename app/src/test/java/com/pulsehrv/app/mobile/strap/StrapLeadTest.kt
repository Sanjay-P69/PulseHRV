package com.pulsehrv.app.mobile.strap

import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.insights.NightInsight
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class StrapLeadTest {
    private val hour = 3_600_000L
    private val day = Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, 20, 0, 0) }.timeInMillis

    private fun reading(id: String, at: Long, rmssd: Float, strap: Boolean = false) = MeasurementSession(
        id = id, timestamp = at, rmssdStandard = rmssd, heartRateAvg = 60,
        sensorSource = if (strap) StrapPairs.SOURCE else "Watch"
    )

    @Test fun watchOfTheSameMomentStandsBesideTheStrap() {
        val all = listOf(reading("s", day, 47f, strap = true), reading("w", day + 20_000, 43f), reading("other", day + hour, 39f))
        assertEquals("w", StrapPairs.companions(all)["s"]?.id)
        assertEquals(listOf("s", "other"), StrapPairs.counted(all).map { it.id })
    }

    @Test fun deletingTheStrapReadingTakesItsWatchReadingToo() {
        val all = listOf(reading("s", day, 47f, strap = true), reading("w", day + 20_000, 43f), reading("other", day + hour, 39f))
        assertEquals(setOf("s", "w"), StrapPairs.deleteTogether(setOf("s"), all))
        assertEquals(setOf("other"), StrapPairs.deleteTogether(setOf("other"), all))
    }

    /** One beat a second for [minutes] from [from], alternating so that HRV is [swing] ms. */
    private fun night(from: Long, minutes: Int, swing: Int = 40) = StrapSession(
        from, from + minutes * 60_000L, "Night",
        (0 until minutes * 60).map { listOf(it, 1000 + if (it % 2 == 0) swing / 2 else -swing / 2, it) }
    )

    @Test fun aWellRecordedNightLeadsAndAPatchyOneDoesNot() {
        val window = (day - hour) to (day + 6 * hour)
        val good = StrapNights.figures(listOf(night(day - hour, 7 * 60)), day, window)
        assertNotNull(good)
        assertEquals(40, good!!.hrv)
        assertEquals(60, good.average)
        assertNull(StrapNights.figures(listOf(night(day - hour, 3 * 60)), day, window))
    }

    private fun summary(strapNights: Int): NightInsight.Summary {
        // Seven earlier watch nights at 40 ms and tonight at 44; the strap reads 60 before and 66 tonight.
        val points = (0..7).flatMap { k -> (0..3).map { i -> NightInsight.Point(day - k * 24 * hour + i * hour, if (k == 0) 44f else 40f, 58, 0f, 20, false) } }
        return NightInsight.summarize(day, points, { null }, 60f, 100f, strapFor = { d, _ ->
            val k = ((day - d) / (24 * hour)).toInt()
            if (k <= strapNights) NightInsight.Strap(if (k == 0) 66 else 60, 55, 50) else null
        })
    }

    @Test fun strapLeadsButNormalStaysWatchAgainstWatchAtFirst() {
        val s = summary(strapNights = 3)
        assertTrue(s.strapLed)
        assertEquals(66f, s.avgRmssd!!, 0.01f)
        assertEquals(44f, s.watchRmssd!!, 0.01f)
        assertEquals(50, s.lowestHr)
        assertEquals(58, s.watchLowestHr)
        assertEquals(10, s.pctVsNormal) // 44 against 40, not 66 against 40
    }

    @Test fun afterEnoughStrapNightsTheStrapHasItsOwnNormal() {
        val s = summary(strapNights = NightInsight.STRAP_NORMAL_NIGHTS)
        assertEquals(60f, s.normalNightRmssd!!, 0.01f)
        assertEquals(10, s.pctVsNormal) // 66 against 60
    }

    @Test fun withoutAStrapNothingChanges() {
        val s = summary(strapNights = -1)
        assertFalse(s.strapLed)
        assertEquals(44f, s.avgRmssd!!, 0.01f)
        assertEquals(10, s.pctVsNormal)
    }

    @Test fun `graph circles use only the watch partners of the readings on the line`() {
        val day = com.pulsehrv.app.mobile.ReadingTrends.dayStart(1_797_500_000_000L)
        val base = com.pulsehrv.app.mobile.screenshots.SampleSessions.latest
        val morning = base.copy(id = "m", timestamp = day + 7 * 3_600_000L, rmssdStandard = 50f, sensorSource = StrapPairs.SOURCE, triggerType = "MORNING")
        val evening = morning.copy(id = "e", timestamp = day + 19 * 3_600_000L, triggerType = "MANUAL")
        val partners = mapOf("m" to morning.copy(id = "wm", sensorSource = "Watch", rmssdStandard = 45f), "e" to evening.copy(id = "we", sensorSource = "Watch", rmssdStandard = 25f))
        val all = listOf(morning, evening)
        val stats = com.pulsehrv.app.mobile.insights.HistoryPeriod.stats(all, com.pulsehrv.app.mobile.insights.HistoryMetric.HRV, false, true,
            com.pulsehrv.app.mobile.ReadingInsights.baseline(all), day + 20 * 3_600_000L)
        org.junit.Assert.assertEquals(45f, com.pulsehrv.app.mobile.insights.HistoryPeriod.beside(all, partners, stats).last()!!, 0.01f)
    }
}
