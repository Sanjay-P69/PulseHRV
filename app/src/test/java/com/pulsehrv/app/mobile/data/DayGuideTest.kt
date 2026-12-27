package com.pulsehrv.app.mobile.data

import com.pulsehrv.app.mobile.HealthConnectRepository.Sleep
import com.pulsehrv.app.mobile.HealthConnectRepository.Workout
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.fitify.FitifyImportService
import com.pulsehrv.app.mobile.fitify.FitifyWorkout
import com.pulsehrv.app.mobile.insights.Days
import com.pulsehrv.app.mobile.insights.HelpsYou
import com.pulsehrv.app.mobile.insights.Ready
import com.pulsehrv.app.mobile.insights.ReadyCheck
import com.pulsehrv.app.mobile.pranayama.PracticeRecord
import com.pulsehrv.app.mobile.workout.DayEffort
import com.pulsehrv.app.mobile.workout.WorkoutEffect
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class DayGuideTest {
    private val min = 60_000L; private val hour = 60 * min
    private val today = Days.startOf(1_798_200_000_000L) // Friday 25 Dec 2026
    private fun day(back: Int) = Days.plus(today, -back)
    private fun reading(day: Long, h: Int, m: Int, hrv: Float, trigger: String = "MORNING") =
        MeasurementSession(id = "$day-$h-$m-$trigger", timestamp = day + h * hour + m * min, triggerType = trigger, rmssdStandard = hrv, heartRateAvg = 60, durationSeconds = 180)
    private fun fitify(day: Long, h: Int, minutes: Int) = FitifyWorkout(day + h * hour, "Strength", minutes, 200, emptyList(), 0)
    private val none: suspend (Long, Long) -> List<Pair<Long, Int>> = { _, _ -> emptyList() }
    private val steady: suspend (Long, Long) -> List<Pair<Long, Int>> = { a, b -> (a..b step min).map { it to 110 } }
    private fun book(f: List<FitifyWorkout> = emptyList(), w: List<Workout> = emptyList(), heart: suspend (Long, Long) -> List<Pair<Long, Int>> = steady) = EffortBook(f, w, 58, heart)

    @Test fun aWorkoutSeenByBothAppsCountsOnceAndWalksDoNot() = runBlocking {
        val b = book(listOf(fitify(today, 10, 30)), listOf(Workout(today + 10 * hour - 2 * min, today + 10 * hour + 33 * min, "Cycling", null), Workout(today + 17 * hour, today + 18 * hour, "Walking", null)))
        assertEquals(1, b.spans(today).size); assertTrue(b.others(today).isEmpty())
        assertEquals(60, b.of(today).points) // 30 minutes at 110: zone 2 for age 58
        assertEquals(DayEffort.Rest, b.of(day(1)))
        assertEquals(DayEffort.Unknown, book(listOf(fitify(today, 10, 30)), heart = none).of(today))
    }

    @Test fun theMorningIsNeverAReadingTakenSoonAfterExercise() {
        val late = reading(today, 8, 3, 20f, "HOURLY_SCHEDULED"); val early = reading(today, 6, 3, 40f, "HOURLY_SCHEDULED")
        val spans = listOf(today + 7 * hour to today + 7 * hour + 30 * min)
        assertNull(DayGuide.morning(listOf(late), today, true, spans))
        assertEquals(early, DayGuide.morning(listOf(late, early), today, true, spans))
        assertEquals(late, DayGuide.morning(listOf(late), today, true, emptyList()))
    }

    @Test fun nothingFromNineOnStandsInForTheMorning() {
        assertNull(DayGuide.morning(listOf(reading(today, 9, 3, 40f, "HOURLY_SCHEDULED")), today, true, emptyList()))
    }

    @Test fun watchAndCameraAreNotMixed() {
        val cam = reading(today, 7, 0, 40f, MeasurementSession.CAMERA_TRIGGER)
        assertNull(DayGuide.morning(listOf(cam), today, true, emptyList()))
        assertEquals(cam, DayGuide.morning(listOf(cam), today, false, emptyList()))
    }

    private fun auto(day: Long, h: Int, hrv: Float) = reading(day, h, 3, hrv, "HOURLY_SCHEDULED")
    private fun nights(n: Int) = (0..n).flatMap { d -> (1..6).map { h -> auto(day(d), h, 38f + (d + 2) % 5 + h % 2) } }
    private val slept = (0..20).map { Sleep(day(it) + 10 * min, day(it) + (if (it == 0) 400 else 435) * min, emptyMap()) }

    @Test fun theWholeWayFromRecordsToAnAnswer() = runBlocking {
        val all = nights(20) + (1..10).map { auto(day(it), 14, 30f + it) }
        val base = ReadingInsights.baseline(all, today + 8 * hour)
        suspend fun input(l: List<MeasurementSession>, b: EffortBook = book()) = DayGuide.readyInput(l, base, slept, b, today, hasWatch = true, workouts = true)
        val i = input(all)
        assertEquals(20, i.nights); assertEquals(6, i.readings); assertEquals(40.5f, i.hrv!!, 0.01f); assertEquals(390L, i.asleepMin); assertEquals(425L, i.usualAsleepMin)
        assertNull(i.day)
        assertEquals(ReadyCheck.Level.NORMAL, (ReadyCheck.of(i) as Ready.Verdict).level)
        // One low reading after waking changes nothing; the average of three does.
        val low = listOf(auto(today, 8, 15f), auto(today, 9, 16f), auto(today, 10, 14f))
        assertNull(input(all + low.take(2)).day)
        assertEquals(15f, input(all + low).day!!, 0.01f)
        assertEquals(ReadyCheck.Level.EASY, (ReadyCheck.of(input(all + low)) as Ready.Verdict).level)
        // The reading within an hour after a workout does not count.
        assertNull(input(all + low, book(listOf(fitify(today, 9, 20)))).day)
        assertEquals(Ready.Learning(9), ReadyCheck.of(input(nights(9))))
        val few = ReadyCheck.of(input(all.filterNot { it.timestamp > today + 3 * hour + 30 * min })) as Ready.NoReading
        assertEquals("Not enough data: 3 good readings last night, and 4 are needed.", few.why)
    }

    @Test fun withoutAWatchThreeCameraMorningsStandIn() = runBlocking {
        val cams = (0..20).map { reading(day(it), 7, 0, 40f + it % 3, MeasurementSession.CAMERA_TRIGGER) }
        val i = DayGuide.readyInput(cams, ReadingInsights.baseline(cams, today + 8 * hour), emptyList(), book(), today, hasWatch = false, workouts = false)
        assertTrue(i.camera); assertEquals(41f, i.hrv!!, 0.01f); assertEquals(20, i.nights)
        assertTrue(ReadyCheck.of(i) is Ready.Verdict)
    }

    @Test fun theOldAndTheNewWayAreComparedOnFinishedDays() = runBlocking {
        // Single readings jump up and down all day; their average does not leave the normal range.
        val all = nights(20) + (1..20).flatMap { d -> listOf(30f, 44f, 18f, 40f, 28f, 47f, 33f, 16f, 42f, 36f).mapIndexed { n, v -> auto(day(d), 9 + n, v) } }
        val c = DayGuide.compare(all, ReadingInsights.baseline(all, today + 8 * hour), slept, book(), today, back = 5)!!
        assertEquals(5, c.days); assertTrue("$c", c.single > 3f && c.advice < c.single / 2)
    }

    @Test fun aHabitIsSetBesideTheNextMorning() = runBlocking {
        // Breathing on every second day; the morning after it is 6 ms higher.
        val practised = (1..41).filter { it % 2 == 1 }
        val practices = practised.map { PracticeRecord("long_out", 60, 600, 4.0, null, day(it) + 20 * hour, true) }
        val mornings = (0..39).map { reading(day(it), 7, 3, (if ((it + 1) % 2 == 1) 44f else 38f) + it % 3) }
        val r = DayGuide.helps(mornings, emptyList(), practices, DailyData(), book(), today, true, true)
        assertEquals("Breathing, 10 min or more", r.clear.single().name); assertEquals(6, r.clear.single().diff)
    }

    @Test fun daysBeforeTheFirstNoteAreNotCountedAsWithout() = runBlocking {
        val mornings = (0..39).map { reading(day(it), 7, 3, 40f + it % 3) }
        val log = DailyData((1..10).map { DayEntry(Days.key(day(it)), notes = if (it <= 7) listOf("Tea") else emptyList()) })
        val r = DayGuide.helps(mornings, emptyList(), emptyList(), log, book(), today, true, true)
        assertEquals(HelpsYou.Waiting("Tea", 7, 3), r.waiting.single())
    }

    @Test fun theReportSeesTheWeekTheRecoveryAndTheExactEnd() = runBlocking {
        val normal = (1..12).map { reading(day(it), 13, 3, 32f + it, "HOURLY_SCHEDULED") }
        val after = listOf(reading(today, 9, 3, 36f, "HOURLY_SCHEDULED"), reading(today, 12, 3, 22f, "HOURLY_SCHEDULED"), reading(today, 14, 3, 40f, "HOURLY_SCHEDULED"))
        val all = normal + after; val now = today + 20 * hour
        val end = today + 10 * hour + 29 * min + 40_000
        val shared = listOf(Workout(today + 10 * hour, end, "Strength", null, "com.sec.android.app.shealth"), Workout(today + 10 * hour, end + 5 * min, "Strength", null, FitifyImportService.FITIFY_PACKAGE))
        val heart: suspend (Long, Long) -> List<Pair<Long, Int>> = { a, b -> (a..b step 5000).map { it to if (it <= end) 148 else 120 } }
        val fit = listOf(fitify(today, 10, 30), fitify(day(1), 10, 30))
        val b = EffortBook(fit, shared, 58, heart)
        val x = WorkoutExtrasLoader.load(today, now, all, com.pulsehrv.app.mobile.PersonalNormal.ranges(all, now), shared, b, heart)
        assertEquals(listOf(true, true), listOf(x.week[5] == null, x.week[6] == null)) // Saturday and Sunday are still to come
        assertTrue(x.week[3] is DayEffort.Points && x.week[4] is DayEffort.Points && x.week[0] == DayEffort.Rest)
        assertEquals(2, x.recovery!!.after.size); assertEquals(today + 14 * hour + 3 * min, x.recovery!!.backAt)
        assertEquals(28, (x.drop as WorkoutEffect.Drop.Measured).beats)
    }
}
