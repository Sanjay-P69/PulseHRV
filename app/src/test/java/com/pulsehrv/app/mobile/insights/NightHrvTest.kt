package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.HealthConnectRepository.Sleep
import com.pulsehrv.app.mobile.HealthConnectRepository.Stage
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.SleepData
import com.pulsehrv.app.mobile.insights.ExerciseQuestion.Show
import org.junit.Assert.*
import org.junit.Test

class NightHrvTest {
    private val min = 60_000L; private val hour = 60 * min
    private val day = Days.startOf(1_798_260_000_000L) // Saturday 26 Dec 2026
    private val night = Sleep(day + 14 * min, day + 7 * hour + 38 * min, emptyMap())
    private fun r(h: Int, m: Int, hrv: Float, artifacts: Float = 0.05f, beats: Int = 200) =
        MeasurementSession(id = "$h-$m", timestamp = day + h * hour + m * min, triggerType = "HOURLY_SCHEDULED", rmssdStandard = hrv, heartRateAvg = 65, durationSeconds = 180, artifactRatio = artifacts, validIbiCount = beats)
    /** The owner's own night of 26 December. */
    private val his = listOf(24f, 29f, 35f, 40f, 21f, 30f, 36f).mapIndexed { i, v -> r(i + 1, 3, v) }

    @Test fun theNightIsTheAverageOfItsReadingsWhileAsleep() {
        val n = NightHrv.of(his + r(8, 3, 47f) + r(0, 15, 90f), night)!! // after waking; begun before falling asleep
        assertEquals(7, n.count); assertEquals(30.7f, n.average, 0.05f)
    }

    @Test fun aNightNeedsFourGoodReadings() {
        assertNull(NightHrv.of(his.take(3), night)); assertNotNull(NightHrv.of(his.take(4), night))
        assertNull(NightHrv.of(his.take(3) + r(4, 3, 40f, artifacts = 0.3f), night)) // a fair signal does not count
        assertNotNull(NightHrv.of(his.take(3) + r(4, 3, 40f, beats = 0), night)) // from before the signal was recorded
    }

    @Test fun normalIsHalfTheUsualVariationEitherSide() {
        assertNull(NightHrv.usual(List(13) { 40f }))
        val u = NightHrv.usual(List(10) { 36f } + List(10) { 50f })!!
        assertEquals(42.4f, u.mid, 0.1f); assertEquals(39.0f, u.low, 0.2f); assertEquals(46.2f, u.high, 0.2f)
        assertNull(NightHrv.week(listOf(40f, 41f))); assertEquals(41f, NightHrv.week(listOf(40f, 41f, 42f))!!, 0.01f)
    }

    @Test fun shortPiecesOfSleepAddUpToTheWholeNight() {
        // 100 pieces of 90 seconds: rounding each down lost 50 of the 150 minutes.
        val names = listOf("Light", "Awake", "Deep", "REM")
        val line = (0 until 100).map { Stage(it * 90_000L, (it + 1) * 90_000L, names[it % 4]) }
        val s = HealthConnectRepository.stageMinutes(line)
        assertEquals(150L, s.values.sum()); assertTrue(s.values.all { it in 37..38 })
        val kept = SleepData(listOf(Sleep(0, 150 * min, mapOf("Light" to 25L, "Awake" to 25L), 25, line)))
        assertEquals(s, SleepData.fromJson(kept.toJson()).nights.single().stages) // older nights are put right when read
    }

    @Test fun missingHeartRateIsFoundAtTheStartAndInTheMiddle() {
        val from = 0L; val samples = (46..400).filter { it !in 200..230 }.map { it * min to 65 }
        assertEquals(listOf(0L to 46 * min, 199 * min to 231 * min), HeartTimeline.gaps(samples, from, 410 * min))
    }

    @Test fun theExerciseQuestionIsOnlyForTodaysWorkoutAndNotForLong() {
        val end = day + 10 * hour; val w = listOf(end - 30 * min to end)
        assertEquals(Show.NOTHING, ExerciseQuestion.of(emptyList(), day, end, null))
        assertEquals(Show.NOTHING, ExerciseQuestion.of(emptyList(), day, end, 3)) // an answer without a workout says nothing
        assertEquals(Show.NOTHING, ExerciseQuestion.of(w, day, end - min, null))
        assertEquals(Show.QUESTION, ExerciseQuestion.of(w, day, end + 4 * hour - 1, null))
        assertEquals(Show.NOTHING, ExerciseQuestion.of(w, day, end + 4 * hour, null))
        assertEquals(Show.ANSWER, ExerciseQuestion.of(w, day, end + 9 * hour, 3))
        val late = listOf(day + 22 * hour to day + 23 * hour)
        assertEquals(Show.QUESTION, ExerciseQuestion.of(late, day, day + 24 * hour - 1, null))
        assertEquals(Show.NOTHING, ExerciseQuestion.of(late, day, Days.plus(day, 1), null))
    }
}
