package com.pulsehrv.app.mobile.insights

/** When "How hard was today's exercise?" is on Today (owner, 26 Dec 2026): only for today's workout, and not for long. Pure. */
object ExerciseQuestion {
    const val HOURS = 4

    enum class Show { NOTHING, QUESTION, ANSWER }

    /** [spans]: today's exercise, start to end. An answer stays until midnight; an unanswered question goes [HOURS] after the last workout. */
    fun of(spans: List<Pair<Long, Long>>, day: Long, now: Long, answer: Int?): Show {
        val end = spans.maxOfOrNull { it.second } ?: return Show.NOTHING
        if (now < end || now >= Days.plus(day, 1)) return Show.NOTHING
        return when {
            answer != null && answer > 0 -> Show.ANSWER
            now < end + HOURS * 3_600_000L -> Show.QUESTION
            else -> Show.NOTHING
        }
    }
}
