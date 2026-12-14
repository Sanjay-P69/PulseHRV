package com.pulsehrv.app.mobile

import org.junit.Assert.*
import org.junit.Test

class PeriodReportTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = ReadingTrends.dayStart(System.currentTimeMillis()) + 12 * 3600_000L
    private val b = ReadingInsights.Baseline(40f, 50f, 15f, 65f, 40f, 14f, 120f, days = 10)

    private fun s(id: String, t: Long, rm: Float, stress: Int = 40, tags: String = "") =
        MeasurementSession(id = id, timestamp = t, rmssdStandard = rm, sdnnStandard = rm, heartRateAvg = 65, stressBaevsky = stress, energyWelltory = 60, tags = tags)

    @Test
    fun changeIsAgainstThePreviousPeriod() {
        val list = listOf(s("p1", now - 9 * day, 40f), s("p2", now - 8 * day, 40f), s("c1", now - day, 50f), s("c2", now, 50f))
        val st = PeriodReport.stats(list, PeriodReport.Metric.RMSSD, 7, b, now)
        assertEquals(50f, st.average!!, 0.01f)
        assertEquals(25, st.changePct)
        assertEquals(PeriodReport.Verdict.GOOD, st.verdict)
        assertTrue(st.sentence.contains("up 25%"))
    }

    @Test
    fun verdictUsesDirectionOfMetric() {
        assertEquals(PeriodReport.Verdict.GOOD, PeriodReport.verdict(PeriodReport.Metric.STRESS, 20f, b))
        assertEquals(PeriodReport.Verdict.LOW, PeriodReport.verdict(PeriodReport.Metric.RMSSD, 20f, b))
        assertEquals(PeriodReport.Verdict.NORMAL, PeriodReport.verdict(PeriodReport.Metric.HR, 66f, b))
    }

    @Test
    fun summaryScoresNullWithoutReadings() {
        assertNull(PeriodReport.summaryScores(emptyList(), 7, b, null, now))
        val sc = PeriodReport.summaryScores(listOf(s("a", now, 40f, 30)), 7, b, 8f, now)!!
        assertEquals(70, sc[0].value)
        assertEquals(70, sc[1].value)
    }

    @Test
    fun learningWaitsForFourteenDays() {
        val few = (0 until 5).map { s("d$it", now - it * day, 40f) }
        val r = PersonalLearning.learn(few, now = now)
        assertFalse(r.ready); assertEquals(9, r.daysNeeded)
    }

    @Test
    fun learningFindsTagEffectAndOutlook() {
        val list = (0 until 20).flatMap { d ->
            listOf(s("a$d", now - d * day, 45f), s("b$d", now - d * day - 3600_000L, if (d % 4 == 0) 30f else 44f, tags = if (d % 4 == 0) "alcohol" else ""))
        }
        val r = PersonalLearning.learn(list, now = now)
        assertTrue(r.ready)
        assertNotNull(r.outlook)
        assertTrue(r.insights.any { it.title.contains("Alcohol") && it.title.contains("lowers") })
    }

    @Test
    fun statsCarryTagsAndAFourteenDayBaselineBand() {
        val list = (0 until 8).map { d -> s("d$d", now - d * day, 40f + d, tags = if (d == 0) "coffee" else "") }
        val st = PeriodReport.stats(list, PeriodReport.Metric.RMSSD, 7, b, now)
        assertEquals(listOf("coffee"), st.points.last().tags)
        val band = st.band!!
        assertEquals(43.5f, band.mean, 0.01f) // daily values 40..47
        assertEquals(8, band.days)
    }

    @Test
    fun noBaselineBandUnderSevenDays() {
        val list = (0 until 6).map { d -> s("d$d", now - d * day, 40f) }
        assertNull(PeriodReport.stats(list, PeriodReport.Metric.RMSSD, 7, b, now).band)
    }
}
