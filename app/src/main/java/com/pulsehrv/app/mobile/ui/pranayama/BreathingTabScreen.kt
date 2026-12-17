package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.BreathTimeline
import com.pulsehrv.app.mobile.pranayama.MudraCatalog
import com.pulsehrv.app.mobile.pranayama.PracticeSection
import com.pulsehrv.app.mobile.pranayama.PranayamaCatalog
import com.pulsehrv.app.mobile.pranayama.PranayamaPractice
import com.pulsehrv.app.mobile.pranayama.SessionConfig
import java.time.LocalDate

private val SITUATIONS = listOf("Stressed", "Can't sleep", "After exercise", "Feeling cold", "Feeling hot", "Feeling low", "Need focus", "Morning", "Craving", "Headache")

/** The Breathing tab: search by situation, calendar, favourites, six sections of practice cards, hand positions. */
@Composable
fun BreathingTabScreen(
    modifier: Modifier = Modifier,
    onOpen: (String) -> Unit,
    onExtra: (BreathingExtra) -> Unit,
    viewModel: BreathingViewModel = viewModel(factory = BreathingViewModel.Factory)
) {
    val s by viewModel.state.collectAsState()
    var day by remember { mutableStateOf<LocalDate?>(null) }
    var mudraOpen by remember { mutableStateOf<String?>(null) }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
        item { Text("Breathing", color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold) }
        item {
            OutlinedTextField(
                value = s.query, onValueChange = viewModel::search, singleLine = true, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("How do you feel? e.g. can't sleep") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = { if (s.query.isNotEmpty()) IconButton(onClick = { viewModel.search("") }) { Icon(Icons.Filled.Close, "Clear search") } },
                shape = RoundedCornerShape(28.dp)
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                items(SITUATIONS) { t ->
                    FilterChip(selected = s.query.equals(t, true), onClick = { viewModel.search(if (s.query.equals(t, true)) "" else t) },
                        label = { Text(t, fontSize = TypeScale.body) }, modifier = Modifier.height(40.dp))
                }
            }
        }
        if (s.query.isNotBlank()) {
            item { Text("${s.results.size} found", color = HealthColors.subtitleColor, fontSize = TypeScale.body) }
            items(s.results, key = { "r_" + it.id }) { p -> PracticeRow(p, s.effects.firstOrNull { it.practiceId == p.id }) { onOpen(p.id) } }
            return@LazyColumn
        }
        item { BreathingCalendar(s.practiceDays, s.streak, s.monthMinutes) { day = it } }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                items(listOf(BreathingExtra.BEST_PACE to "Find my best pace", BreathingExtra.PLANS to "Plans",
                    BreathingExtra.HOLD_CHECK to "Breath-hold check", BreathingExtra.REMINDERS to "Reminders")) { (e, label) ->
                    AssistChip(onClick = { onExtra(e) }, label = { Text(label, fontSize = TypeScale.body) }, modifier = Modifier.heightIn(min = 48.dp))
                }
            }
        }
        if (s.effects.isNotEmpty()) item { WhatWorksCard(s.effects) }
        if (s.favourites.isNotEmpty()) item { Shelf("Favourites", s.favourites, onOpen) }
        PracticeSection.entries.forEach { sec ->
            item(key = sec.name) { Shelf(sec.label, PranayamaCatalog.inSection(sec), onOpen) }
        }
        item { Text("Hand positions", color = HealthColors.titleColor, fontSize = TypeScale.section, fontWeight = FontWeight.SemiBold) }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                items(MudraCatalog.all, key = { it.id }) { m ->
                    Surface(onClick = { mudraOpen = m.id }, shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground,
                        border = BorderStroke(1.dp, HealthColors.cardBorder), modifier = Modifier.width(140.dp)) {
                        Column(Modifier.padding(Space.s), horizontalAlignment = Alignment.CenterHorizontally) {
                            MudraIcon(m, HealthColors.bodyColor, size = 112.dp)
                            Text(m.name, color = HealthColors.titleColor, fontSize = TypeScale.body, maxLines = 1)
                            Text(m.category.label, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    day?.let { d -> DaySessionsDialog(d, s.sessionsOn(d), s.readings) { day = null } }
    mudraOpen?.let { id -> MudraCatalog.byId(id)?.let { MudraStepsDialog(it) { mudraOpen = null } } }
}

enum class BreathingExtra { BEST_PACE, PLANS, HOLD_CHECK, REMINDERS }

@Composable
private fun Shelf(title: String, list: List<PranayamaPractice>, onOpen: (String) -> Unit) = Column {
    Text(title, color = HealthColors.titleColor, fontSize = TypeScale.section, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(Space.s))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        items(list, key = { title + it.id }) { p -> PracticeCard(p) { onOpen(p.id) } }
    }
}

@Composable
private fun PracticeCard(p: PranayamaPractice, onClick: () -> Unit) {
    val cfg = SessionConfig(p)
    val first = remember(p.id) { BreathTimeline.build(cfg.copy(cycles = 1)).firstOrNull()?.cycleSec ?: emptyList() }
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, if (p.advanced) HealthColors.moderate.copy(alpha = 0.6f) else HealthColors.cardBorder),
        modifier = Modifier.width(176.dp).height(150.dp)) {
        Column(Modifier.padding(Space.m)) {
            BreathShape(first, Modifier.fillMaxWidth().height(32.dp))
            Spacer(Modifier.height(Space.s))
            Text(p.name, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(p.guide?.traditionalName ?: p.subtitle, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, maxLines = 1)
            Text("${BreathTimeline.durationText(BreathTimeline.totalSec(cfg))}" + if (p.advanced) " · Advanced" else "",
                color = if (p.advanced) HealthColors.moderate else HealthColors.captionColor, fontSize = TypeScale.caption)
        }
    }
}

@Composable
private fun PracticeRow(p: PranayamaPractice, effect: com.pulsehrv.app.mobile.pranayama.PracticeEffects.Effect?, onClick: () -> Unit) =
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.m)) {
            Text(p.name, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            Text("${p.guide?.traditionalName ?: ""} · ${BreathTimeline.durationText(BreathTimeline.totalSec(SessionConfig(p)))}",
                color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            Text(p.guide?.benefits ?: p.subtitle, color = HealthColors.bodyColor, fontSize = TypeScale.body, maxLines = 2)
            effect?.let { Text("For you: HRV %+.0f ms on average after %d sessions".format(it.avgRmssdChangeMs, it.pairs), color = HealthColors.teal, fontSize = TypeScale.caption) }
        }
    }

/** "What works for you": average HRV change after each practice, from the user's own before/after readings. */
@Composable
private fun WhatWorksCard(effects: List<com.pulsehrv.app.mobile.pranayama.PracticeEffects.Effect>) =
    Surface(shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Text("What works for you", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            Text("Your HRV in the reading after a practice, compared with the reading before it.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            effects.take(4).forEach { e ->
                Row {
                    Text(PranayamaCatalog.byId(e.practiceId)?.name ?: e.practiceId, color = HealthColors.bodyColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
                    Text("%+.0f ms · %d times".format(e.avgRmssdChangeMs, e.pairs),
                        color = if (e.avgRmssdChangeMs >= 0) HealthColors.optimal else HealthColors.strained, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

@Composable
private fun DaySessionsDialog(day: LocalDate, list: List<com.pulsehrv.app.mobile.pranayama.PracticeRecord>,
                              readings: List<com.pulsehrv.app.mobile.MeasurementSession>, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    title = { Text(day.toString()) },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
            list.forEach { r ->
                val pair = com.pulsehrv.app.mobile.pranayama.PracticeEffects.pairFor(r, readings)
                val time = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date(r.timestamp))
                Column {
                    Text("${r.name ?: PranayamaCatalog.byId(r.practiceId)?.name ?: r.practiceId} · $time", fontWeight = FontWeight.SemiBold)
                    Text("${r.completedCycles} cycles · ${BreathTimeline.durationText(r.durationSec.toDouble())}" +
                        (r.mudraUsed?.let { " · $it" } ?: "") + if (!r.completed) " · stopped early" else "")
                    pair?.let { Text("HRV ${it.before.rmssdStandard.toInt()} → ${it.after.rmssdStandard.toInt()} ms", color = HealthColors.teal) }
                }
            }
        }
    }
)
