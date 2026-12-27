package com.pulsehrv.app.mobile.insights

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Calendar steps between midnights, right also on the days the clocks change. */
object Days {
    private val zone get() = ZoneId.systemDefault()
    fun date(t: Long): LocalDate = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
    fun start(d: LocalDate): Long = d.atStartOfDay(zone).toInstant().toEpochMilli()
    fun startOf(t: Long): Long = start(date(t))
    fun plus(day: Long, n: Int): Long = start(date(day).plusDays(n.toLong()))
    fun monday(t: Long): Long = start(date(t).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
    /** The key [com.pulsehrv.app.mobile.data.DailyLog] uses. */
    fun key(t: Long): String = date(t).toString()
}
