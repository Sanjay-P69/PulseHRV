package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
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
    BreathingTabContent(s, viewModel::search, onOpen, modifier)
}

@Composable
internal fun BreathingTabContent(s: BreathingUiState, onSearch: (String) -> Unit, onOpen: (PranayamaRoute) -> Unit, modifier: Modifier = Modifier) {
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
                ListRow(p.name, ExerciseInfos.of(p.id)?.goodFor, i, s.results.size, onClick = { onOpen(PranayamaRoute.Setup(p.id)) }, value = practiceTime(p), valueColor = HealthColors.subtitleColor)
            }
            return@LazyColumn
        }
        s.suggestion?.let { g ->
            item {
                Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("For you now · ${g.reason}", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, lineHeight = 18.sp)
                            Text(g.practice.name, color = HealthColors.titleColor, fontSize = TypeScale.section, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
                            Text("${practiceTime(g.practice)} · ${g.practice.subtitle.replaceFirstChar { it.lowercase() }}", color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 21.sp)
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
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf("gyan", "vayu", "shunya", "anjali").mapNotNull { MudraCatalog.byId(it) }.forEach { m ->
                    MudraPicture(m, Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(20.dp)).clickable { onOpen(PranayamaRoute.MudraPage(m.id)) }.semantics { contentDescription = m.name }, corner = 20.dp)
                }
            }
        }
    }
}
