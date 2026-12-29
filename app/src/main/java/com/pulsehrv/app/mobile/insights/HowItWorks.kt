package com.pulsehrv.app.mobile.insights

import com.pulsehrv.app.mobile.PersonalNormal
import com.pulsehrv.app.mobile.ReadingInsights
import com.pulsehrv.app.mobile.data.DayGuide
import com.pulsehrv.app.mobile.insights.NightHrv.MIN_NIGHTS
import com.pulsehrv.app.mobile.insights.NightHrv.RANGE_DAYS
import com.pulsehrv.app.mobile.insights.NightHrv.WEEK_MIN
import com.pulsehrv.app.mobile.insights.ReadyCheck.DAY_READINGS
import kotlin.math.roundToInt

/**
 * Every rule and assumption behind the app's words, for Settings > How PulseHRV works. Numbers come from the constants
 * the sums use, so the page cannot say something else than the app does. Change a rule: change [CHANGED] and [WHAT] too.
 */
object HowItWorks {
    const val CHANGED = "29 December 2026"
    const val WHAT = "A chest strap now leads, with the watch shown beside it."

    /** [research]: a published source supports it; otherwise PulseHRV set the value itself and says so. */
    data class Rule(val text: String, val research: Boolean, val why: String, val link: String? = null)

    private const val AIS = "https://www.ais.gov.au/__data/assets/pdf_file/0013/1130260/HRV-BPG_FINAL.pdf"
    private const val SAMSUNG = "https://pmc.ncbi.nlm.nih.gov/articles/PMC9731465"
    private const val BREATHING = "https://pmc.ncbi.nlm.nih.gov/articles/PMC8656666"
    private const val EXERCISE = "https://pmc.ncbi.nlm.nih.gov/articles/PMC5447093"
    private const val SLEEP = "https://pmc.ncbi.nlm.nih.gov/articles/PMC4434546/"
    private const val EFFORT = "https://arxiv.org/abs/2503.14841"
    private const val AVERAGES = "https://pmc.ncbi.nlm.nih.gov/articles/PMC6538885"
    private const val CADENCE = "https://pmc.ncbi.nlm.nih.gov/articles/PMC6029645"
    private const val MINE = "To be checked against your own days over time."

    enum class Topic(val title: String, val rules: List<Rule>) {
        NORMAL("Your normal range", listOf(
            Rule("HRV is measured as RMSSD: how much the time between heartbeats changes from beat to beat.", true, "The measure the Australian Institute of Sport recommends.", AIS),
            Rule("Your normal night is your average, plus or minus half of your usual variation.", true, "The same guidelines use this size of change as the smallest that matters.", AIS),
            Rule("It looks back over $RANGE_DAYS days.", false, "Follows recent changes sooner. The guidelines use 60 days and say the ideal is not known.", AIS),
            Rule("Single readings are set beside the middle half of your readings at that time of day, over 30 days. At least ${PersonalNormal.MIN_READINGS} are needed.", false, "Ignores the odd unusual reading. Used for the words Recovered, Balanced, Busy and Strained."),
            Rule("Busy means HRV below your normal, or stress of ${ReadingInsights.HIGH_STRESS}% or more even when HRV is normal. Both together mean Strained.", false, MINE)
        )),
        ADVICE("Advice for the day", listOf(
            Rule("Last night's average HRV sets the advice. One reading never does.", true, "A test of a Samsung watch found HRV acceptable during sleep, with high errors while awake.", SAMSUNG),
            Rule("The average of your last 7 nights steadies it. At least $WEEK_MIN nights are needed.", true, "Weekly averages show real change better than single days.", AIS),
            Rule("Easy: last night is below your normal, or it is normal but the week is below.\nNormal: last night and the week are normal, or last night is above and the week is below.\nHard: last night is above your normal and the week is normal or above.", false, MINE),
            Rule("Hard becomes Normal when you slept more than ${ReadyCheck.SHORT_SLEEP_MIN} minutes less than usual, when yesterday's workout was above your usual, or when either is not known.", false, "On the safe side."),
            Rule("A night needs at least ${NightHrv.MIN_READINGS} good readings, and advice starts after $MIN_NIGHTS nights.", false, "Enough to begin with. Your range gets better up to $RANGE_DAYS nights."),
            Rule("If you note Unwell today, the advice is Easy, even when your HRV is good.", false, "How you feel comes before any number."),
            Rule("Without a watch, the average of your last 3 camera mornings stands in for the night.", false, "The phone cannot measure while you sleep.")
        )),
        DAY("Changes during the day", listOf(
            Rule("Your last $DAY_READINGS good readings after waking are averaged and set beside your daytime normal. Below it, the advice goes down one step. Above it, up one step.", false, MINE),
            Rule("It stays within one step of the morning's advice, so Easy never becomes Hard on the same day.", false, "Daytime readings are less exact, so they may adjust the night but not replace it.", SAMSUNG)
        )),
        SLEEP_SCORE("Sleep score", listOf(
            Rule("Length, 25 points: full marks for the hours an adult needs, 7 or more.", true, "Sleep medicine consensus for adults.", SLEEP),
            Rule("Timing, 25 points: full marks within 30 minutes of your usual time, none at 2 hours.", false, "Regular times matter; the exact limits are ours."),
            Rule("Unbroken, 25 points: full marks when asleep 95% of the time in bed, none at 75%.", false, "The exact limits are ours."),
            Rule("Heart, 25 points: full marks at or under your usual lowest heart rate, 3 off for each beat above.", false, "A higher resting pulse at night often means less recovery. The points are ours.")
        )),
        EFFORT_SCORE("Exercise effort", listOf(
            Rule("Minutes in each of five heart rate zones, times 1 for light up to 5 for very hard, added up.", true, "A training load method from 1993 (Edwards).", EFFORT),
            Rule("It is high, medium or light beside the middle half of your own workout days.", false, "So it is about you, not other people."),
            Rule("You are asked how hard it was only on a day with a workout. The question goes after ${ExerciseQuestion.HOURS} hours, or at midnight.", false, "Your own feeling is most exact soon after.")
        )),
        GRAPH("The heart rate graph", listOf(
            Rule("A walk is marked where you took at least ${Movement.WALK_STEPS} steps in ${Movement.SLICE_MIN} minutes.", false, "Studies count about 100 steps a minute as brisk walking, so this is walking for half of the time.", CADENCE),
            Rule("Where heart rate is missing for over 20 minutes, the graph says Charging or Off wrist if the watch reported it at its hourly check.", false, "The exact minute is not known. Without a report it says No heart data.")
        )),
        STRAP("Strap and watch together", listOf(
            Rule("When both measure at the same time, you see both. The strap is used for your averages and advice. The watch is shown only for comparison. When there is no good strap reading, the watch reading is used.", false, "The strap times each heartbeat more directly than the wrist."),
            Rule("At night the strap leads for HRV and heart rate when it heard at least 80% of the night. Sleep stages, sleep time and the sleep score stay with the watch.", false, "A patchy recording is not relied on."),
            Rule("Your normal night compares watch with watch until there are ${NightInsight.STRAP_NORMAL_NIGHTS} strap nights, then strap with strap.", false, "The two read a little differently, so switching must not look like a change in you.")
        )),
        LEFT_OUT("What is not counted", listOf(
            Rule("Readings during a breathing practice.", true, "Slow breathing raises RMSSD while you do it.", BREATHING),
            Rule("Readings during exercise and for ${DayGuide.AFTER_EXERCISE / 3_600_000} hours after it.", true, "HRV stays low after exercise, longer after harder exercise. Research gives no single time; the two hours are our choice.", EXERCISE),
            Rule("Readings with a fair or poor signal do not change the advice.", false, "Movement or a loose watch makes them less exact.")
        )),
        LIMITS("Limits", listOf(
            Rule("Night HRV is not proven better than morning HRV. PulseHRV uses the night because the watch is more exact in sleep.", true, "The guidelines say both can be used.", AIS),
            Rule("Averages can hide a short-term change in one person, so last night is always shown beside the week.", true, "Found in a study of trained athletes.", AVERAGES),
            Rule("HRV says little about how well a workout will go. The advice is a guide, not a prediction.", true, "The same study found only a weak link.", AVERAGES),
            Rule("PulseHRV is not a medical device. See a doctor about symptoms.", false, "It is made for wellness only.")
        ))
    }

    /** The user's own numbers today for a topic; null when there is nothing to show yet. */
    fun mine(t: Topic, ready: Ready?, score: SleepScore.Score?): String? {
        val v = ready as? Ready.Verdict; val i = v?.input
        fun range(r: PersonalNormal.Range) = "${r.low.roundToInt()} to ${r.high.roundToInt()} ms"
        val unit = if (i?.camera == true) "mornings" else "nights"
        return when (t) {
            Topic.NORMAL -> i?.usual?.let { "Your normal is ${range(it)}, from ${it.count} $unit." }
            Topic.ADVICE -> when (ready) {
                is Ready.Verdict -> listOfNotNull(
                    if (ready.input.camera) "Average of your last 3 mornings: ${ready.input.hrv!!.roundToInt()} ms." else "Last night: ${ready.input.hrv!!.roundToInt()} ms, from ${ready.input.readings} good readings.",
                    ready.input.usual?.let { "Your normal: ${range(it)}." }, ready.input.week?.let { "Last 7 $unit: ${it.roundToInt()} ms." }, "Advice this morning: ${ready.morning.word}.").joinToString("\n")
                is Ready.Learning -> "${ready.done} of $MIN_NIGHTS ${if (ready.camera) "mornings" else "nights"} so far."
                is Ready.NoReading -> ready.why
                null -> null
            }
            Topic.DAY -> if (i == null || i.camera) null else if (i.day == null) "Not yet $DAY_READINGS good readings since you woke." else
                "Last $DAY_READINGS readings: ${i.day.roundToInt()} ms." + (i.dayUsual?.let { " Your daytime normal: ${range(it)}." } ?: "") + if (v.level == v.morning) " No change to the advice." else " Advice moved from ${v.morning.word} to ${v.level.word}."
            Topic.SLEEP_SCORE -> score?.let { s ->
                val known = s.parts.mapNotNull { it.points }
                s.parts.joinToString("\n") { p -> "${p.name}: ${p.points ?: "left out"}. ${p.working}." } + "\nTotal ${known.joinToString(" + ")} = ${known.sum()}" + if (known.size < 4) " of ${25 * known.size}, scaled to ${s.total}." else "."
            }
            Topic.EFFORT_SCORE -> v?.checks?.firstOrNull { it.name == "Yesterday's effort" }?.let { "Yesterday: ${it.value}. ${it.detail}." }
            else -> null
        }
    }
}
