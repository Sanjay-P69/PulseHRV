package com.pulsehrv.app.mobile.ui.notes

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.data.DailyData
import com.pulsehrv.app.mobile.data.DayEntry
import com.pulsehrv.app.mobile.data.DayNotes
import com.pulsehrv.app.mobile.insights.Days
import com.pulsehrv.app.mobile.ui.common.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun said(day: Long, pattern: String) = Days.date(day).format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))

/** All notes of the last week; tap a day to change it. It opens on yesterday, the day the question on Today is about. */
@Composable
internal fun ColumnScope.NotesContent(log: DailyData, today: Long, lateFromSleep: (Long) -> Boolean?, onChange: (String, (DayEntry) -> DayEntry) -> Unit, /** Null until "What helps you" has something to say: then the row is not there. */ onHelps: (() -> Unit)?) {
    var day by remember(today) { mutableStateOf(Days.plus(today, -1)) }
    var typing by remember { mutableStateOf(false) }
    var own by remember { mutableStateOf("") }
    val entry = log.day(Days.key(day))
    val notes = entry.notes.orEmpty()
    fun change(how: (DayEntry) -> DayEntry) = onChange(Days.key(day), how)
    fun late(d: Long) = log.day(Days.key(d)).asleepLate ?: lateFromSleep(d) ?: false
    PageCard {
        val name = when (day) { today -> "Today, "; Days.plus(today, -1) -> "Yesterday, "; else -> "" }
        Text(name + said(day, "EEEE, d MMM"), color = HealthColors.titleColor, fontSize = TypeScale.section, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        Small("Tap what was different. Tap again to remove it.")
        val names = (DayNotes.presets + DayNotes.own(log).take(12) + notes).distinct()
        Chips(names.map { n ->
            if (n == DayNotes.ASLEEP_LATE) Chip(n, late(day)) { val was = late(day); change { it.copy(asleepLate = !was) } }
            else Chip(n, n in notes) { change { it.copy(notes = DayNotes.toggled(it.notes, n)) } }
        }, Modifier.padding(top = Space.s))
        Small("\u201C${DayNotes.ASLEEP_LATE}\u201D fills in by itself from your sleep record, when you slept more than 45 minutes later than usual.", Modifier.padding(top = Space.xs))
        fun add() {
            DayNotes.clean(own, names)?.let { n ->
                if (n == DayNotes.ASLEEP_LATE) change { it.copy(asleepLate = true) } else change { if (n in it.notes.orEmpty()) it else it.copy(notes = it.notes.orEmpty() + n) }
            }
            own = ""; typing = false
        }
        if (typing) Row(Modifier.padding(top = Space.s), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(own, { own = it.take(24) }, Modifier.weight(1f), singleLine = true, label = { Text("Your own note") },
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }))
            TextButton(onClick = ::add, modifier = Modifier.heightIn(min = 48.dp)) { Text("Add", color = HealthColors.teal, fontSize = TypeScale.body) }
        } else FilledTonalButton(onClick = { typing = true }, modifier = Modifier.fillMaxWidth().padding(top = Space.s).heightIn(min = 48.dp),
            colors = ButtonDefaults.filledTonalButtonColors(HealthColors.tile, HealthColors.onTile)) { Text("Add your own", fontSize = TypeScale.body, fontWeight = FontWeight.Medium) }
    }
    GroupHead("Last 7 days")
    Column {
        val days = (0..6).map { Days.plus(today, -it) }
        days.forEachIndexed { i, d ->
            ListRow(said(d, "EEE d MMM"), notesLine(log.day(Days.key(d)), late(d)) ?: "Nothing noted", i, days.size, onClick = { day = d; typing = false },
                arrow = if (d == day) AppIcons.check else AppIcons.next)
        }
    }
    if (onHelps != null) ListRow("What helps you", "Which habits came before your better mornings", 0, 1, onClick = onHelps, icon = AppIcons.chart)
    Small("Notes stay on your phone and in your own backup. \u201CUnwell\u201D is about the day you tap it: that day's morning card then says Easy, even when your HRV is good.", Modifier.padding(horizontal = Space.xs))
}
