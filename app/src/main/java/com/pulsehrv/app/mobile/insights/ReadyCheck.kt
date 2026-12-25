package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.PersonalNormal
import com.pulsehrv.app.mobile.workout.DayEffort
import com.pulsehrv.app.mobile.workout.Effort
import kotlin.math.roundToInt

/** "Ready for exercise?": this morning's HRV beside the user's own usual, with sleep and yesterday's effort. Pure. */
sealed interface Ready {
    /** Still getting to know the user: [done] of [ReadyCheck.MORNINGS] mornings. */
    data class Learning(val done: Int) : Ready
    data object NoReading : Ready
    data class Verdict(val level: ReadyCheck.Level, val reason: String, val tip: String, val checks: List<ReadyCheck.Check>,
                       val hrv: Int, val low: Int, val high: Int) : Ready
}

object ReadyCheck {
    /** Mornings with a reading before the card gives an answer (owner, 25 Dec). */
    const val MORNINGS = 14
    /** A night this much under the usual counts as short. */
    const val SHORT_SLEEP_MIN = 30

    enum class Level(val word: String) { EASY("Easy"), NORMAL("Normal"), HARD("Hard") }
    /** [UNKNOWN]: there is something to check but no value for it, so it can never lead to Hard. */
    enum class Mark { FINE, NOT_FINE, UNKNOWN }
    data class Check(val name: String, val detail: String, val value: String, val mark: Mark)

    data class Input(
        val mornings: Int,
        /** This morning's HRV; null = no clear reading. */
        val hrv: Float?,
        val usual: PersonalNormal.Range?,
        val asleepMin: Long? = null,
        val usualAsleepMin: Long? = null,
        /** Null when workouts are switched off in Settings: then effort is not part of the answer. */
        val yesterday: DayEffort? = null,
        val usualEffort: PersonalNormal.Range? = null,
        val unwell: Boolean = false
    )

    fun of(i: Input): Ready {
        if (i.mornings < MORNINGS) return Ready.Learning(i.mornings)
        if (i.hrv == null) return Ready.NoReading
        val usual = i.usual ?: return Ready.Learning(i.mornings.coerceAtMost(MORNINGS - 1))
        // Whole numbers throughout, so the words always agree with the figures on the card.
        val v = i.hrv.roundToInt(); val low = usual.low.roundToInt(); val high = usual.high.roundToInt()
        val below = v < low
        val farAbove = v > high + (high - low).coerceAtLeast(1)
        val checks = listOfNotNull(
            Check("Morning HRV", when { below -> "Below your usual, $low to $high ms"; v > high -> "Above your usual, $low to $high ms"; else -> "Inside your usual, $low to $high ms" },
                "$v ms", if (below) Mark.NOT_FINE else Mark.FINE),
            i.asleepMin?.let { sleep(it, i.usualAsleepMin) },
            i.yesterday?.let { effort(it, i.usualEffort) }
        )
        val others = checks.drop(1)
        val off = others.count { it.mark == Mark.NOT_FINE }
        val level = when {
            below || i.unwell || off >= 2 -> Level.EASY
            // Hard needs the night to be known and nothing left open.
            off == 0 && !farAbove && i.asleepMin != null && others.none { it.mark == Mark.UNKNOWN } -> Level.HARD
            else -> Level.NORMAL
        }
        val (reason, tip) = when {
            i.unwell && below -> "Your HRV is low, $v ms, and you feel unwell." to "Rest today, or take a gentle walk."
            i.unwell -> "Your HRV is good, $v ms, but you feel unwell." to "Keep your workout easy today. Rest if you need to."
            below -> "Your HRV is below your usual this morning." to "Try a walk, stretching or a breathing practice."
            level == Level.EASY -> "Your HRV is fine, but the night was short and yesterday was hard." to "Keep it light today."
            farAbove -> "Your HRV is far above your usual." to "Keep to your usual workout today."
            level == Level.HARD -> "All your checks are fine." to "A hard workout is fine today."
            off > 0 -> "Your HRV is fine, but ${if (others.first { it.mark == Mark.NOT_FINE }.name == SLEEP) "the night was short" else "yesterday was hard"}." to "Your usual workout is fine. Skip the hardest set."
            else -> "Your HRV is fine." to "Your usual workout is fine."
        }
        return Ready.Verdict(level, reason, tip, checks, v, low, high)
    }

    private const val SLEEP = "Sleep"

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

    private fun effort(e: DayEffort, usual: PersonalNormal.Range?): Check {
        val name = "Yesterday's effort"
        return when (e) {
            DayEffort.Rest -> Check(name, "No workout", "Rest", Mark.FINE)
            DayEffort.Unknown -> Check(name, "No heart rate for the workout", "–", Mark.UNKNOWN)
            is DayEffort.Points -> when (Effort.word(e.result.points, usual)) {
                null -> Check(name, "Not enough workouts yet to compare", "${e.result.points}", Mark.UNKNOWN)
                "high" -> Check(name, "High for you", "${e.result.points}", Mark.NOT_FINE)
                "light" -> Check(name, "Light for you", "${e.result.points}", Mark.FINE)
                else -> Check(name, "Medium for you", "${e.result.points}", Mark.FINE)
            }
        }
    }
}
