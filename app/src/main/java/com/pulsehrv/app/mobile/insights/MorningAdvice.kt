package com.pulsehrv.app.mobile.insights

/** What the morning page says, from the night's score and the week's sleep. */
object MorningAdvice {
    data class Line(val title: String, val tag: String, /** 0 good, 1 fair, 2 poor. */ val level: Int, val text: String)
    data class Advice(val headline: String, val summary: String, val lines: List<Line>)

    /** [ready]: the day's advice on Today (0 easy, 1 normal, 2 hard). When there is one, this page gives no other. */
    fun of(r: SleepReport, ready: Int? = null): Advice {
        // A night an hour or more under your need is never "good to go", whatever the other parts say.
        val level = maxOf(when { r.score.total >= 80 -> 0; r.score.total >= 60 -> 1; else -> 2 }, if (r.asleepMin <= r.needMin - 60) 1 else 0)
        val slept = if (r.asleepMin < r.needMin) "The night was short." else "You slept enough."
        val heart = when {
            r.lowest == null || r.usualLowest == null -> ""
            r.lowest <= r.usualLowest + 2 -> " Your heart settled as usual."
            else -> " Your heart stayed higher than usual."
        }
        val given = ready?.let { ReadyCheck.Level.entries.getOrNull(it) }
        val short = r.week.count { n -> n.sleep?.let { SleepTrend.asleepMinutes(it) < r.needMin } == true }
        return Advice(
            when (given) { ReadyCheck.Level.EASY -> "Take it easy today"; ReadyCheck.Level.NORMAL -> "A normal day"; ReadyCheck.Level.HARD -> "Good to go today"; null -> listOf("Good to go today", "Go steady today", "Take it easy today")[level] }, slept + heart,
            listOfNotNull(
                given?.let { Line("Exercise", it.word, if (it == ReadyCheck.Level.EASY) 1 else 0, "The same advice as on Today.") } ?: Line("Exercise", listOf("As planned", "Moderate", "Go easy")[level], level, listOf("Your usual session is fine.", "Keep it moderate.", "A walk or a light session.")[level]),
                if (given != null) null else Line("Readiness", listOf("Good", "Fair", "Low")[level], level, listOf("A good day for demanding work.", "Pace yourself, with short breaks.", "Keep heavy decisions for later.")[level]),
                if (short >= 3) Line("This week", "Watch", 1, "$short of the last 7 nights were short.")
                else Line("This week", "Steady", 0, if (short == 0) "No short nights in the last 7." else "$short short ${if (short == 1) "night" else "nights"} in the last 7.")
            )
        )
    }
}
