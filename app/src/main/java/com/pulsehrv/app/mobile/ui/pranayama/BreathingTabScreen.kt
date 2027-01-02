package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.ExerciseInfos
import com.pulsehrv.app.mobile.pranayama.MudraCatalog
import com.pulsehrv.app.mobile.pranayama.PracticeSection
import com.pulsehrv.app.mobile.pranayama.PracticeStats
import com.pulsehrv.app.mobile.ui.common.*

enum class BreathingExtra { BEST_PACE, PLANS, HOLD_CHECK, REMINDERS }

private fun icon(s: PracticeSection) = when (s) {
    PracticeSection.CALM -> AppIcons.calm; PracticeSection.SLEEP -> AppIcons.moon; PracticeSection.BALANCE -> AppIcons.scales
    PracticeSection.TEMPERATURE -> AppIcons.thermometer; PracticeSection.FOCUS -> AppIcons.target; PracticeSection.ENERGY -> AppIcons.energy
}

/** Two practices named under each group, as on the approved screen. */
private val EXAMPLES = mapOf(
    PracticeSection.CALM to "Calm Six, Long Out-breath", PracticeSection.SLEEP to "Sleep Unwind, Humming Bee", PracticeSection.BALANCE to "Side-to-Side, Ocean Breath",
    PracticeSection.TEMPERATURE to "Cooling Left, Cool Tongue", PracticeSection.FOCUS to "Four Corners, Focus Holds", PracticeSection.ENERGY to "Sudarshan Kriya, Lung Builder"
)

/** The Breathe tab: search by feeling, one suggestion with its reason, the six groups, My practice and the mudras. */
@Composable
fun BreathingTabScreen(modifier: Modifier = Modifier, onOpen: (PranayamaRoute) -> Unit, viewModel: BreathingViewModel = viewModel(factory = BreathingViewModel.Factory)) {
    val s by viewModel.state.collectAsState()
    LaunchedEffect(Unit) { viewModel.refreshSuggestion() }
    BreathingTabContent(s, viewModel::search, onOpen, modifier, onStartNow = { onOpen(viewModel.startNow(it)) }, onMeasureHrv = viewModel::setMeasureHrv)
}

@Composable
internal fun BreathingTabContent(s: BreathingUiState, onSearch: (String) -> Unit, onOpen: (PranayamaRoute) -> Unit, modifier: Modifier = Modifier,
                                 onStartNow: (PracticeStats.Recent) -> Unit = {},
                                 onMeasureHrv: (PracticeStats.Recent, Boolean) -> Unit = { _, _ -> }) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 112.dp)) {
        item { BigTitle("Breathe", Modifier.padding(horizontal = 4.dp)) }
        item {
            TextField(
                value = s.query, onValueChange = onSearch, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp).heightIn(min = 56.dp),
                placeholder = { Text("How do you feel? e.g. can't sleep", fontSize = TypeScale.body) },
                leadingIcon = { Icon(AppIcons.search, null, Modifier.padding(start = 8.dp)) },
                trailingIcon = { if (s.query.isNotEmpty()) IconButton(onClick = { onSearch("") }) { Icon(AppIcons.close, "Clear search") } },
                shape = CircleShape, colors = TextFieldDefaults.colors(focusedContainerColor = HealthColors.innerSurface, unfocusedContainerColor = HealthColors.innerSurface,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent)
            )
        }
        if (s.query.isNotBlank()) {
            item { Text(if (s.results.isEmpty()) "Nothing found. Try a word like stress, sleep, cold or focus." else "${s.results.size} found", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)) }
            items(s.results.size, key = { s.results[it].id }) { i ->
                val p = s.results[i]
                ListRow(p.name, ExerciseInfos.of(p.id)?.goodFor, i, s.results.size, onClick = { onOpen(PranayamaRoute.Exercise(p.id)) }, value = practiceTime(p), valueColor = HealthColors.subtitleColor)
            }
            return@LazyColumn
        }
        if (s.recent.isNotEmpty()) item { RecentRow(s.recent, onStartNow, onMeasureHrv) { onOpen(PranayamaRoute.Exercise(it)) } }
        s.suggestion?.let { g ->
            item {
                if (s.recent.isNotEmpty()) Text("For you now", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp))
                Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            if (s.recent.isEmpty()) Text("For you now", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, lineHeight = 18.sp)
                            Text(g.practice.name, color = HealthColors.titleColor, fontSize = TypeScale.section, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
                            Text("${practiceTime(g.practice)} · ${g.practice.subtitle.replaceFirstChar { it.lowercase() }}", color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 21.sp)
                            Text(doneLine(g.practice.id) ?: "Not done yet", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, lineHeight = 18.sp)
                            if (g.why.isNotEmpty()) Text("Why: ${g.why.joinToString("; ")}.", color = HealthColors.titleColor, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp))
                        }
                        Button(onClick = { onOpen(PranayamaRoute.Setup(g.practice.id)) }, modifier = Modifier.padding(start = 12.dp).heightIn(min = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = HealthColors.teal, contentColor = HealthColors.onAccent)) { Text("Start", fontSize = TypeScale.body, fontWeight = FontWeight.Medium) }
                    }
                }
            }
        }
        item { SectionHead("Practices", action = "All exercises", onAction = { onOpen(PranayamaRoute.Exercises()) }) }
        items(PracticeSection.entries.size) { i ->
            val sec = PracticeSection.entries[i]
            ListRow(sec.label, EXAMPLES[sec], i, PracticeSection.entries.size, icon = icon(sec), onClick = { onOpen(PranayamaRoute.Exercises(sec)) })
        }
        item { ListRow("My practice", "Calendar, streak, plans, best pace", 0, 1, Modifier.padding(top = 12.dp), icon = AppIcons.calendar, color = HealthColors.cardBackground, onClick = { onOpen(PranayamaRoute.MyPractice) }) }
        item {
            SectionHead("Mudras", action = "All hand positions", onAction = { onOpen(PranayamaRoute.Mudras()) })
            // Every hand position, side by side; the fifth peeks in so it is clear the row moves.
            val first = listOf("gyan", "vayu", "shunya", "anjali")
            val mudras = remember { MudraCatalog.all.sortedBy { first.indexOf(it.id).takeIf { i -> i >= 0 } ?: first.size } }
            androidx.compose.foundation.lazy.LazyRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(mudras.size, key = { mudras[it].id }) { i ->
                    val m = mudras[i]
                    Column(Modifier.width(72.dp).clickable { onOpen(PranayamaRoute.MudraPage(m.id)) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        MudraPicture(m, Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).semantics { contentDescription = m.name }, corner = 20.dp)
                        Text(m.name.removeSuffix(" Mudra"), color = HealthColors.subtitleColor, fontSize = TypeScale.caption, lineHeight = 18.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

/** The practices done lately, side by side: own length, when last done, times this month, and a Start that begins at once. */
@Composable
private fun RecentRow(list: List<PracticeStats.Recent>, onStart: (PracticeStats.Recent) -> Unit, onMeasureHrv: (PracticeStats.Recent, Boolean) -> Unit, onOpen: (String) -> Unit) {
    Text("Recent", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
    val month = remember { java.time.LocalDate.now().month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault()) }
    // A row with keys stays at the card it showed, which hid a practice just done off to the left (owner's video, 26 Dec 2026).
    val row = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(list.first().practice.id, list.first().lastDone) { row.scrollToItem(0) }
    androidx.compose.foundation.lazy.LazyRow(state = row, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list.size, key = { list[it].practice.id }) { i ->
            val r = list[i]; val first = i == 0
            Surface(onClick = { onOpen(r.practice.id) }, shape = RoundedCornerShape(28.dp), color = if (first) HealthColors.measure else HealthColors.cardBackground, contentColor = if (first) HealthColors.onMeasure else HealthColors.titleColor, modifier = Modifier.width(236.dp)) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).androidxBackground(if (first) HealthColors.teal else HealthColors.tile), contentAlignment = Alignment.Center) {
                            Icon(icon(r.practice.section), null, tint = if (first) HealthColors.onAccent else HealthColors.onTile, modifier = Modifier.size(22.dp))
                        }
                        Text(com.pulsehrv.app.mobile.pranayama.BreathTimeline.durationText(r.totalSec), fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
                    }
                    Text(r.practice.name, fontSize = TypeScale.section, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(top = 12.dp))
                    Text(whenText(r.lastDone), fontSize = TypeScale.body)
                    Text(if (r.thisMonth == 0) "Not yet in $month" else "${r.thisMonth} ${if (r.thisMonth == 1) "time" else "times"} in $month", fontSize = TypeScale.body)
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp).toggleable(r.config.measureHrv, role = androidx.compose.ui.semantics.Role.Switch) { onMeasureHrv(r, it) }, verticalAlignment = Alignment.CenterVertically) {
                        Text("Measure HRV", fontSize = TypeScale.body, modifier = Modifier.weight(1f))
                        Switch(r.config.measureHrv, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = HealthColors.teal, checkedThumbColor = HealthColors.onAccent))
                    }
                    Button(onClick = { onStart(r) }, modifier = Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = if (first) HealthColors.teal else HealthColors.tile, contentColor = if (first) HealthColors.onAccent else HealthColors.onTile)) {
                        Icon(AppIcons.play, null, Modifier.size(18.dp)); Text("  Start", fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

private fun Modifier.androidxBackground(c: Color) = this.background(c)

/** "Today, 3:14 pm", "Yesterday, 9:20 pm", "Sat 19 Dec". */
private fun whenText(t: Long): String {
    val d = java.time.Instant.ofEpochMilli(t).atZone(java.time.ZoneId.systemDefault()).toLocalDate(); val today = java.time.LocalDate.now()
    val time = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date(t))
    return when (d) { today -> "Today, $time"; today.minusDays(1) -> "Yesterday, $time"; else -> java.text.SimpleDateFormat("EEE d MMM", java.util.Locale.getDefault()).format(java.util.Date(t)) }
}
