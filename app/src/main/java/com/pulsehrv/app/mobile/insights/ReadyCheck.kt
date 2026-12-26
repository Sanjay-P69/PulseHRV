package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.PersonalNormal
import com.pulsehrv.app.mobile.PersonalNormal.Place
import com.pulsehrv.app.mobile.workout.DayEffort
import com.pulsehrv.app.mobile.workout.Effort
import kotlin.math.roundToInt

/**
 * "Ready for exercise?": the one advice for the day. Last night's average HRV sets it, the week steadies it, and
 * the average of the last awake readings may move it one step (owner, 26 Dec 2026). No single reading decides. Pure.
 */
sealed interface Ready {
    /** Still getting to know the user: [done] of [NightHrv.MIN_NIGHTS] nights ([camera]: mornings). */
    data class Learning(val done: Int, val camera: Boolean = false) : Ready
    data class NoReading(val why: String) : Ready
    data class Verdict(
        val level: ReadyCheck.Level, val reason: String, val tip: String, val checks: List<ReadyCheck.Check>,
        /** What the night alone said; differs from [level] once the day has moved it. */
        val morning: ReadyCheck.Level,
        val input: ReadyCheck.Input
    ) : Ready
}

object ReadyCheck {
    /** A night this much under the usual counts as short. */
    const val SHORT_SLEEP_MIN = 30
    /** Awake readings averaged together before they may move the advice. */
    const val DAY_READINGS = 3

    enum class Level(val word: String) { EASY("Easy"), NORMAL("Normal"), HARD("Hard") }
    /** [UNKNOWN]: there is something to check but no value for it, so it can never lead to Hard. */
    enum class Mark { FINE, NOT_FINE, UNKNOWN }
    data class Check(val name: String, val detail: String, val value: String, val mark: Mark)

    data class Input(
        /** Nights before the last one that could be used. */
        val nights: Int,
        /** Last night's average HRV; null = too few good readings, or no sleep record ([missing] says which). */
        val hrv: Float?,
        val usual: PersonalNormal.Range?,
        /** Average of the last 7 nights. */
        val week: Float? = null,
        val asleepMin: Long? = null,
        val usualAsleepMin: Long? = null,
        /** Null when workouts are switched off in Settings: then effort is not part of the answer. */
        val yesterday: DayEffort? = null,
        val usualEffort: PersonalNormal.Range? = null,
        val unwell: Boolean = false,
        /** Average of the last [DAY_READINGS] awake readings, and the daytime normal it is set beside. */
        val day: Float? = null,
        val dayUsual: PersonalNormal.Range? = null,
        /** How many readings last night's average came from. */
        val readings: Int = 0,
        /** No watch: mornings with the phone camera stand in for nights. */
        val camera: Boolean = false,
        val missing: String = "Not enough data from last night."
    )

    /** Whole numbers throughout, so the words always agree with the figures on the card. */
    private fun place(v: Float, r: PersonalNormal.Range): Place = v.roundToInt().let { n ->
        when { n < r.low.roundToInt() -> Place.BELOW; n > r.high.roundToInt() -> Place.ABOVE; else -> Place.WITHIN }
    }

    /** The night's answer, before sleep, effort and the day are looked at. */
    fun night(last: Place, week: Place?): Level = when (last) {
        Place.BELOW -> Level.EASY
        Place.WITHIN -> if (week == Place.BELOW) Level.EASY else Level.NORMAL
        Place.ABOVE -> if (week == null || week == Place.BELOW) Level.NORMAL else Level.HARD
    }

    fun of(i: Input): Ready {
        val usual = i.usual
        if (i.nights < NightHrv.MIN_NIGHTS || usual == null) return Ready.Learning(i.nights.coerceAtMost(NightHrv.MIN_NIGHTS - 1), i.camera)
        if (i.hrv == null) return Ready.NoReading(i.missing)
        val last = place(i.hrv, usual)
        val week = i.week?.let { place(it, usual) }
        val v = i.hrv.roundToInt(); val low = usual.low.roundToInt(); val high = usual.high.roundToInt()
        val checks = listOfNotNull(
            Check(if (i.camera) "Morning HRV" else "Night HRV", "${word(last)} your normal, $low to $high ms", "$v ms", if (last == Place.BELOW) Mark.NOT_FINE else Mark.FINE),
            if (i.week != null && week != null) Check(if (i.camera) "Last 7 mornings" else "Last 7 nights", "${word(week)} your normal", "${i.week.roundToInt()} ms", if (week == Place.BELOW) Mark.NOT_FINE else Mark.FINE) else null,
            i.asleepMin?.let { sleep(it, i.usualAsleepMin) },
            i.yesterday?.let { effort(it, i.usualEffort) }
        )
        val others = checks.filter { it.name == SLEEP || it.name == EFFORT }
        val shortSleep = others.any { it.name == SLEEP && it.mark == Mark.NOT_FINE }
        val hardDay = others.any { it.name == EFFORT && it.mark == Mark.NOT_FINE }
        // Hard needs the night to be known and nothing left open.
        val top = if (others.all { it.mark == Mark.FINE } && i.asleepMin != null) Level.HARD else Level.NORMAL
        val morning = if (i.unwell) Level.EASY else minOf(night(last, week), top)
        val dayPlace = if (i.day != null && i.dayUsual != null) place(i.day, i.dayUsual) else null
        val step = when (dayPlace) { Place.BELOW -> -1; Place.ABOVE -> 1; else -> 0 }
        val level = if (i.unwell) Level.EASY else minOf(Level.entries[(morning.ordinal + step).coerceIn(0, 2)], top)
        val source = if (i.camera) "Your morning HRV" else "Your night HRV"
        val reason = when {
            i.unwell && last == Place.BELOW -> "$source is low, and you feel unwell."
            i.unwell -> "$source is good, but you feel unwell."
            level > morning -> "Moved up to ${level.word}: your last $DAY_READINGS readings are above your usual."
            level < morning -> "Moved down to ${level.word}: your last $DAY_READINGS readings are below your usual."
            last == Place.BELOW -> "$source is below your normal."
            week == Place.BELOW -> "Your last 7 ${if (i.camera) "mornings" else "nights"} are below your normal."
            level == Level.HARD -> "$source is above your normal, and the week is good."
            last == Place.ABOVE && shortSleep -> "$source is good, but the night was short."
            last == Place.ABOVE && hardDay -> "$source is good, but yesterday was hard."
            else -> "$source is ${if (last == Place.ABOVE) "above" else "inside"} your normal."
        }
        val tip = when {
            i.unwell && last == Place.BELOW -> "Rest today, or take a gentle walk."
            i.unwell -> "Keep your workout easy today. Rest if you need to."
            level == Level.EASY -> "Try a walk, stretching or a breathing practice."
            level == Level.HARD -> "A hard workout is fine today."
            else -> "Your usual workout is fine."
        }
        return Ready.Verdict(level, reason, tip, checks, morning, i)
    }

    private fun word(p: Place) = when (p) { Place.BELOW -> "Below"; Place.WITHIN -> "Inside"; Place.ABOVE -> "Above" }

    private const val SLEEP = "Sleep"
    private const val EFFORT = "Yesterday's effort"

    private fun sleep(asleep: Long, usual: Long?): Check {
        val value = "${asleep / 60} h ${asleep % 60} m"
        if (usual == null) return Check(SLEEP, "Not enough nights yet to compare", value, Mark.UNKNOWN)
        val less = usual - asleep
        return when {
            less > SHORT_SLEEP_MIN -> Check(SLEEP, "${span(less)} less than your usual", value, Mark.NOT_FINE)
            less < -SHORT_SLEEP_MIN -> Check(SLEEP, "${span(-less)} more than your usual", value, Mark.FINE)
            else -> Check(SLEEP, "About your usual", value, Mark.FINE)
        }
    }

    private fun span(min: Long) = if (min < 60) "$min min" else "${min / 60} h ${min % 60} m"

    private fun effort(e: DayEffort, usual: PersonalNormal.Range?): Check = when (e) {
        DayEffort.Rest -> Check(EFFORT, "No workout", "Rest", Mark.FINE)
        DayEffort.Unknown -> Check(EFFORT, "No heart rate for the workout", "–", Mark.UNKNOWN)
        is DayEffort.Points -> when (Effort.word(e.result.points, usual)) {
            null -> Check(EFFORT, "Not enough workouts yet to compare", "${e.result.points}", Mark.UNKNOWN)
            "high" -> Check(EFFORT, "High for you", "${e.result.points}", Mark.NOT_FINE)
            "light" -> Check(EFFORT, "Light for you", "${e.result.points}", Mark.FINE)
            else -> Check(EFFORT, "Medium for you", "${e.result.points}", Mark.FINE)
        }
    }
}
