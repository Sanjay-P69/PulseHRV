package com.pulsehrv.app.mobile.insights

/**
 * The owner's own order of Today for four times of day (30 Dec 2026): each card open, closed or hidden. Latest reading
 * is always first and is not listed. Pure, unit-tested; the choice is kept until it is changed.
 */
object TodayCustom {
    enum class Slot(val label: String) { EARLY("1–10 am"), LATE_MORNING("10 am–1 pm"), AFTERNOON("1–5 pm"), EVENING("5 pm–1 am") }
    enum class Show(val label: String) { OPEN("Open"), CLOSED("Closed"), HIDDEN("Hide") }
    data class Row(val box: TodayLayout.Box, val show: Show)

    /** [page] already moves an exercise before 10 am on to the day's page. */
    fun slot(page: TodayLayout.Page, hour: Int): Slot = when (page) {
        TodayLayout.Page.MORNING -> Slot.EARLY
        TodayLayout.Page.EVENING -> Slot.EVENING
        TodayLayout.Page.DAY -> if (hour < 13) Slot.LATE_MORNING else Slot.AFTERNOON
    }

    fun standard(slot: Slot): List<Row> {
        val page = when (slot) { Slot.EARLY -> TodayLayout.Page.MORNING; Slot.EVENING -> TodayLayout.Page.EVENING; else -> TodayLayout.Page.DAY }
        return TodayLayout.of(page, breathe = slot == Slot.EVENING).drop(1).map { Row(it.box, if (it.open) Show.OPEN else Show.CLOSED) }
    }

    fun write(rows: List<Row>): String = rows.joinToString(",") { "${it.box.name}:${it.show.name}" }

    /** The saved rows, in their order. A card this version added, or one not in [saved], goes to the end. */
    fun read(slot: Slot, saved: String?): List<Row> {
        val standard = standard(slot)
        val kept = saved.orEmpty().split(',').mapNotNull { part ->
            val (box, show) = part.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
            val row = standard.firstOrNull { it.box.name == box } ?: return@mapNotNull null
            Show.entries.firstOrNull { it.name == show }?.let { row.copy(show = it) }
        }.distinctBy { it.box }
        return kept + standard.filter { s -> kept.none { it.box == s.box } }
    }

    /** [places] as the hour would have them, put in the owner's order. A card not due now stays away. */
    fun apply(places: List<TodayLayout.Place>, rows: List<Row>): List<TodayLayout.Place> =
        places.filter { it.box == TodayLayout.Box.LATEST } +
            rows.filter { r -> r.show != Show.HIDDEN && places.any { it.box == r.box } }.map { TodayLayout.Place(it.box, it.show == Show.OPEN) }

    fun <T> moved(list: List<T>, from: Int, to: Int): List<T> =
        if (from !in list.indices || to !in list.indices || from == to) list else list.toMutableList().apply { add(to, removeAt(from)) }
}
