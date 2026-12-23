package com.pulsehrv.app.mobile.pranayama

/**
 * Picks a breathing practice and the best 3 mudras for right now. Pure scoring, no Android:
 * tags that fit the time of day, the chosen context, and the latest reading (RMSSD against
 * "your normal", Baevsky stress %). Safety rules remove practices before scoring, never after.
 */
object PranayamaRecommender {
    enum class DayPart(val label: String) { MORNING("Morning"), WORKDAY("Workday"), EVENING("Evening"), NIGHT("Night") }

    /** Stress % at which the app's reading card says "High" (ReadingPillars). */
    const val HIGH_STRESS_PCT = 65
    /** Assumed bedtime when nothing better is known; "near bedtime" is the 3 hours before it. */
    const val DEFAULT_BEDTIME_HOUR = 22

    data class Input(
        val hour: Int,
        /** Latest clean RMSSD (ms), or null with no reading. */
        val rmssd: Float? = null,
        /** "Your normal" RMSSD band (25th–75th percentile, 30 days), or null if not learnt yet. */
        val normalLow: Float? = null,
        val normalHigh: Float? = null,
        val stressPct: Int? = null,
        val contextTag: String? = null,
        val bedtimeHour: Int = DEFAULT_BEDTIME_HOUR
    ) {
        val highStress: Boolean get() = (stressPct ?: 0) >= HIGH_STRESS_PCT
        val lowHrv: Boolean get() = rmssd != null && normalLow != null && rmssd < normalLow
        val highHrv: Boolean get() = rmssd != null && normalHigh != null && rmssd > normalHigh
        val nearBedtime: Boolean get() {
            val hoursToBed = ((bedtimeHour - hour) + 24) % 24
            return hoursToBed in 0..3 || hour >= bedtimeHour || hour < 5
        }
    }

    data class Result(val practice: PranayamaPractice, val mudras: List<Mudra>, val reason: String)

    fun dayPart(hour: Int): DayPart = when (hour) {
        in 5..10 -> DayPart.MORNING
        in 11..17 -> DayPart.WORKDAY
        in 18..20 -> DayPart.EVENING
        else -> DayPart.NIGHT
    }

    private val CALM = setOf("High Stress", "Anxiety", "Before Sleep", "Poor Sleep", "Wind Down", "Evening")
    private val ENERGY = setOf("Morning Rest", "Morning Power", "Pre-Workout", "Afternoon Dip")

    private fun partTags(part: DayPart): Set<String> = when (part) {
        DayPart.MORNING -> setOf("Morning Rest", "Morning Power", "Pre-Workout", "Daily Balance")
        DayPart.WORKDAY -> setOf("Work Focus", "Office Break", "Afternoon Dip", "Midday", "Quick Reset")
        DayPart.EVENING -> setOf("Evening", "Wind Down", "Exercise")
        DayPart.NIGHT -> setOf("Before Sleep", "Poor Sleep", "Wind Down")
    }

    /** The practice is safe for this moment (night and stress rules). */
    fun allowed(p: PranayamaPractice, i: Input): Boolean =
        !(p.avoidAtNight && i.nearBedtime) && !(i.highStress && (p.avoidHighStress || p.hasLongHold))

    fun allowed(m: Mudra, i: Input): Boolean = !(m.avoidAtNight && i.nearBedtime) && !(i.highStress && m.avoidHighStress)

    fun scorePractice(p: PranayamaPractice, i: Input): Double {
        val tags = p.tags.toSet()
        var s = 0.0
        if (i.contextTag != null && i.contextTag in tags) s += 3.0
        s += 2.0 * tags.count { it in partTags(dayPart(i.hour)) }.coerceAtMost(1)
        val calm = tags.any { it in CALM }
        if (i.highStress || i.lowHrv) s += if (calm) 2.0 else -1.0
        if (i.highHrv && tags.any { it in ENERGY } && !i.nearBedtime) s += 0.5
        if (p.group == PracticeGroup.FEATURED) s += 0.25   // small nudge to the curated ones on a tie
        return s
    }

    /** Highest first; ties keep catalogue order. */
    fun rankPractices(i: Input, all: List<PranayamaPractice> = PranayamaCatalog.all): List<PranayamaPractice> =
        all.filter { allowed(it, i) }.sortedByDescending { scorePractice(it, i) }

    fun scoreMudra(m: Mudra, practice: PranayamaPractice, i: Input): Double {
        val tags = practice.tags.toSet() + partTags(dayPart(i.hour)) + listOfNotNull(i.contextTag)
        var s = tags.sumOf { m.tagWeights[it] ?: 0.0 }
        practice.tags.forEach { s += m.tagWeights[it] ?: 0.0 }  // the practice's own tags count double
        if (practice.nostrils != NostrilPattern.NONE && m.id == MudraCatalog.VISHNU) s += 10.0
        if (practice.stages.any { st -> st.cues.any { it.sound == "Hmmm" || it.sound == "Ommm" } } && m.id == MudraCatalog.SHANKH) s += 3.0
        if (i.highStress || i.lowHrv) s += when (m.category) {
            MudraCategory.CALM_SLEEP, MudraCategory.STRESS_RELIEF, MudraCategory.HEART_RECOVERY -> 1.0
            MudraCategory.ENERGY -> -1.0
            else -> 0.0
        }
        return s
    }

    fun topMudras(practice: PranayamaPractice, i: Input, n: Int = 3): List<Mudra> =
        MudraCatalog.all.filter { allowed(it, i) }.sortedByDescending { scoreMudra(it, practice, i) }.take(n)

    fun recommend(i: Input): Result {
        // Never suggested on its own: practices that need a teacher or a health check first.
        val practice = rankPractices(i).firstOrNull { !it.advanced && it.id != PranayamaCatalog.SUDARSHAN_KRIYA } ?: PranayamaCatalog.byId("box")!!
        val why = when {
            i.highStress -> "Stress is high, so a calming pattern"
            i.lowHrv -> "HRV is below your normal, so a calming pattern"
            else -> "Fits the ${dayPart(i.hour).label.lowercase()}"
        }
        return Result(practice, topMudras(practice, i), why)
    }
}
