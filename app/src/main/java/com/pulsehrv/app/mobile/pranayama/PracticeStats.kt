package com.pulsehrv.app.mobile.pranayama

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What the Breathe tab says about practices done: the user's own length, the recent ones, last done and times this month. Pure. */
object PracticeStats {
    /** The session as the user last set it up (or as the practice is made). */
    fun configFor(p: PranayamaPractice, saved: SavedSettings?): SessionConfig {
        if (saved == null) return SessionConfig(p)
        val d = Difficulty.entries.firstOrNull { it.name == saved.difficulty }?.let { if (it == Difficulty.L4) Difficulty.L3 else it } ?: Difficulty.L2
        return SessionConfig(p, baseInhaleSec = saved.baseInhaleSec, cycles = saved.cycles, difficulty = d, stageCycles = saved.stageCycles, restSec = saved.restSec,
            parts = saved.parts?.takeIf { p.id != PranayamaCatalog.SUDARSHAN_KRIYA },
            ramp = saved.ramp?.takeIf { it.size == 3 }?.let { Ramp(it[0], it[1], it[2]) } ?: p.defaultRamp(),
            grow = saved.autoIncrease, measureHrv = saved.hrv ?: true, build = saved.build ?: BuildUp())
    }

    data class Recent(val practice: PranayamaPractice, val config: SessionConfig, val totalSec: Double, val lastDone: Long, val thisMonth: Int)

    private fun date(t: Long) = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).toLocalDate()

    /** Finished practices only, counted from the 1st of this month. */
    fun timesThisMonth(id: String, history: List<PracticeRecord>, today: LocalDate): Int =
        history.count { it.practiceId == id && it.completed && date(it.timestamp).let { d -> d.year == today.year && d.month == today.month } }

    fun lastDone(id: String, history: List<PracticeRecord>): Long? = history.filter { it.practiceId == id && it.completed }.maxOfOrNull { it.timestamp }

    /** The practices started or finished lately, newest first, each once. */
    fun recent(data: PracticeData, today: LocalDate, max: Int = 6): List<Recent> {
        val used = (data.history.filter { it.completed }.map { it.practiceId to it.timestamp } + data.lastStarted.toList())
            .filterNot { it.first == PranayamaCatalog.PACE_TEST }
        return used.sortedByDescending { it.second }.distinctBy { it.first }.take(max).mapNotNull { (id, at) ->
            val p = PranayamaCatalog.byId(id) ?: return@mapNotNull null
            val c = configFor(p, data.settings[p.id])
            Recent(p, c, BreathTimeline.totalSec(c), at, timesThisMonth(p.id, data.history, today))
        }
    }
}
