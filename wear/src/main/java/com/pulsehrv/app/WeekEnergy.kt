package com.pulsehrv.app

import java.util.Calendar

/**
 * The last 7 days of Energy for the tile's mini strip. Stored as "timestamp:energy" pairs; each day
 * shows its latest reading. Pure logic (no Android), so it is unit-tested.
 */
object WeekEnergy {
    private const val KEEP_MS = 8L * 24 * 60 * 60 * 1000

    fun encode(entries: List<Pair<Long, Int>>): String = entries.joinToString(",") { "${it.first}:${it.second}" }

    fun decode(s: String?): List<Pair<Long, Int>> = s.orEmpty().split(",").mapNotNull {
        val p = it.split(":")
        val t = p.getOrNull(0)?.toLongOrNull(); val e = p.getOrNull(1)?.toIntOrNull()
        if (t != null && e != null) t to e else null
    }

    /** Adds a reading and drops anything older than 8 days. */
    fun add(entries: List<Pair<Long, Int>>, ts: Long, energy: Int): List<Pair<Long, Int>> =
        (entries + (ts to energy)).filter { it.first > ts - KEEP_MS }.sortedBy { it.first }

    /** Seven values, oldest day first, today last; null for a day without a reading. */
    fun days(entries: List<Pair<Long, Int>>, now: Long): List<Int?> {
        fun dayStart(t: Long) = Calendar.getInstance().apply {
            timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val today = dayStart(now)
        val byDay = entries.groupBy { dayStart(it.first) }
        return (6 downTo 0).map { back ->
            val d = Calendar.getInstance().apply { timeInMillis = today; add(Calendar.DAY_OF_YEAR, -back) }.timeInMillis
            byDay[d]?.maxByOrNull { it.first }?.second
        }
    }
}
