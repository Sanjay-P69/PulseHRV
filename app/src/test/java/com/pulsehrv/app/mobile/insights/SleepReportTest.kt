package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.HealthConnectRepository.Sleep
import com.pulsehrv.app.mobile.HealthConnectRepository.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SleepReportTest {
    private fun at(min: Int) = min * 60_000L

    @Test fun normalSleepFollowsAge() {
        assertEquals(420L to 540L, SleepScore.need(58))
        assertEquals(420L to 480L, SleepScore.need(65))
        assertEquals(420L to 540L, SleepScore.need(0)) // age not entered
    }

    @Test fun fourPartsWithTheirSums() {
        // 5 h 26 asleep of 5 h 48 in bed, 1 h 41 after the usual time, lowest heart 1 above usual.
        val s = SleepScore.of(asleepMin = 326, inBedMin = 348, lateMin = 101, lowest = 57, usualLowest = 56, needMin = 420)
        assertEquals(listOf(19, 5, 23, 22), s.parts.map { it.points })
        assertEquals(69, s.total)
        assertEquals("326 ÷ 420 min × 25 = 19", s.parts[0].working)
    }

    @Test fun aPartWithoutHistoryIsLeftOutAndTheRestRescaled() {
        val s = SleepScore.of(asleepMin = 420, inBedMin = 420, lateMin = null, lowest = 57, usualLowest = null, needMin = 420)
        assertNull(s.parts[1].points)
        assertEquals(100, s.total)
    }

    @Test fun noStagesMeansNothingIsKnownAboutWaking() {
        val s = SleepScore.of(420, 420, null, null, null, 420, hasStages = false)
        assertNull(s.parts[2].points)
        assertEquals(100, s.total)
    }

    @Test fun wakeUpsAreOnlyThoseBetweenSleep() {
        val line = listOf("Awake" to 5, "Light" to 30, "Awake" to 3, "Deep" to 20, "Awake" to 8, "REM" to 10, "Awake" to 4)
        var t = 0
        val night = Sleep(0, at(80), emptyMap(), 0, line.map { (n, m) -> Stage(at(t), at(t + m), n).also { t += m } })
        assertEquals(listOf(3L, 8L), NightShape.wakeUps(night).map { (it.to - it.from) / 60_000 })
    }

    @Test fun averagesOfEarlierNightsNeedTwoNights() {
        val day = 40 * 86_400_000L
        // Nights ending 01:00 to 08:00 of each day; heart rate 60 last night, 62 the one before, 70 four nights back.
        fun night(back: Int) = Sleep(day - back * 86_400_000L + at(60), day - back * 86_400_000L + at(480), emptyMap(), 420)
        val nights = listOf(0, 1, 2, 4).map(::night)
        val heart = nights.zip(listOf(99, 60, 62, 70)).associate { (n, bpm) -> n.start to listOf(n.start to bpm) }
        assertEquals(listOf(61, 64, 64), SleepReport.of(day, nights, heart, 58)!!.pastAverages)
        assertEquals(listOf(null, null, null), SleepReport.of(day, listOf(night(0)), heart, 58)!!.pastAverages)
    }

    @Test fun usualCurveIsTheMiddleOfEarlierNights() {
        val nights = listOf(60, 62, 70).map { bpm -> at(0) to listOf(at(1) to bpm, at(20) to bpm - 2) }
        assertEquals(listOf(62, 60), NightShape.usualCurve(nights, stepMin = 15).map { it.second })
    }
}
