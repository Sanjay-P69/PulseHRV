package com.pulsehrv.app.mobile.ui.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.data.DayEntry
import com.pulsehrv.app.mobile.data.DayNotes
import com.pulsehrv.app.mobile.ui.common.*

/** One note: its name, whether it is chosen, and what a tap does. */
internal data class Chip(val name: String, val on: Boolean, val tap: () -> Unit)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Chips(chips: List<Chip>, modifier: Modifier = Modifier, more: (() -> Unit)? = null) =
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
        chips.forEach { c ->
            FilterChip(selected = c.on, onClick = c.tap, shape = CircleShape, modifier = Modifier.heightIn(min = 48.dp),
                label = { Text(c.name, fontSize = TypeScale.body) },
                leadingIcon = if (c.on) ({ Icon(AppIcons.check, null, Modifier.size(18.dp)) }) else null,
                colors = FilterChipDefaults.filterChipColors(labelColor = HealthColors.titleColor, selectedContainerColor = HealthColors.teal, selectedLabelColor = HealthColors.onAccent, selectedLeadingIconColor = HealthColors.onAccent))
        }
        if (more != null) TextButton(onClick = more, modifier = Modifier.heightIn(min = 48.dp)) { Text("More", color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium) }
    }

/** What the day's notes say in one line. [late]: fell asleep late, from the sleep record or the user. */
internal fun notesLine(e: DayEntry, late: Boolean): String? =
    (e.notes.orEmpty() + if (late) listOf(DayNotes.ASLEEP_LATE) else emptyList()).takeIf { it.isNotEmpty() }?.joinToString(", ")

/**
 * "Anything different yesterday?" on Today: one line that opens with a tap, and once answered shows only what was
 * chosen (owner, 26 Dec 2026). Notes go to yesterday, "Unwell today" to today, where it changes the card above.
 */
@Composable
internal fun NotesCard(yesterday: DayEntry, today: DayEntry, lateFromSleep: Boolean?, onYesterday: ((DayEntry) -> DayEntry) -> Unit, onToday: ((DayEntry) -> DayEntry) -> Unit,
                       onMore: () -> Unit, modifier: Modifier = Modifier, startOpen: Boolean = false, onOpen: (Boolean) -> Unit = {}) {
    var open by rememberSaveable(yesterday.date) { mutableStateOf(startOpen) }
    fun show(on: Boolean) { open = on; onOpen(on) }
    val late = yesterday.asleepLate ?: lateFromSleep ?: false
    val unwell = DayNotes.UNWELL in today.notes.orEmpty()
    PageCard(modifier) {
        Row(Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Close" else "Open the notes") { show(!open) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Anything different yesterday?", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.semantics { heading() })
                val said = notesLine(yesterday, late) ?: if (yesterday.notes != null) "Nothing different" else null
                if (!open) listOfNotNull(said, if (unwell) "Today: unwell" else null).forEach { Body(it) }
            }
            Icon(if (open) AppIcons.up else AppIcons.down, null, tint = HealthColors.subtitleColor)
        }
        if (!open) return@PageCard
        fun plain(name: String) = Chip(name, name in yesterday.notes.orEmpty()) { onYesterday { it.copy(notes = DayNotes.toggled(it.notes, name)) } }
        val shown = listOf(DayNotes.LATE_DINNER, "Tea", "Travel")
        Chips(listOf(plain(DayNotes.LATE_DINNER), Chip(DayNotes.ASLEEP_LATE, late) { onYesterday { it.copy(asleepLate = !late) } }, plain("Tea"), plain("Travel")) +
            yesterday.notes.orEmpty().filterNot { it in shown }.map(::plain) +
            Chip("Unwell today", unwell) { onToday { it.copy(notes = DayNotes.toggled(it.notes, DayNotes.UNWELL)) } },
            Modifier.padding(top = Space.s)) { show(false); onMore() }
        if (yesterday.asleepLate == null && lateFromSleep == true) Small("\u201C${DayNotes.ASLEEP_LATE}\u201D was filled in from your sleep record. Tap it if that is wrong.", Modifier.padding(top = Space.xs))
        FilledTonalButton(onClick = { onYesterday { it.copy(notes = it.notes ?: emptyList()) }; show(false) }, modifier = Modifier.fillMaxWidth().padding(top = Space.s).heightIn(min = 48.dp),
            colors = ButtonDefaults.filledTonalButtonColors(HealthColors.tile, HealthColors.onTile)) {
            Text(if (notesLine(yesterday, late) == null && !unwell) "Nothing different" else "Done", fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
        }
    }
}
