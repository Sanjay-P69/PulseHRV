package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.PranayamaCatalog
import com.pulsehrv.app.mobile.ui.common.*
import java.time.LocalDate

/** Calendar and streak, what works for you, favourites, and the tools: best pace, plans, breath-hold, reminders. */
@Composable
fun MyPracticeScreen(modifier: Modifier, onBack: () -> Unit, onOpen: (String) -> Unit, onExtra: (BreathingExtra) -> Unit,
                     viewModel: BreathingViewModel = viewModel(factory = BreathingViewModel.Factory)) {
    val s by viewModel.state.collectAsState()
    MyPracticeContent(s, modifier, onBack, onOpen, onExtra)
}

@Composable
internal fun MyPracticeContent(s: BreathingUiState, modifier: Modifier, onBack: () -> Unit, onOpen: (String) -> Unit, onExtra: (BreathingExtra) -> Unit) {
    var day by remember { mutableStateOf<LocalDate?>(null) }
    Column(modifier) {
        BackBar("Breathe", onBack)
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
            item { BigTitle("My practice", Modifier.padding(start = 4.dp, bottom = 12.dp)) }
            item { BreathingCalendar(s.practiceDays, s.streak, s.monthMinutes) { day = it } }
            item {
                GroupHead("What works for you")
                val best = s.effects.take(4)
                if (best.isEmpty()) ListRow("Not enough to tell yet", "After 3 practices with a reading before and after, the best ones for you are listed here.", 0, 1)
                best.forEachIndexed { i, e ->
                    ListRow(PranayamaCatalog.byId(e.practiceId)?.name ?: e.practiceId, "Average HRV change, ${e.pairs} times", i, best.size, onClick = { onOpen(e.practiceId) },
                        value = "%+.0f ms".format(e.avgRmssdChangeMs), valueColor = if (e.avgRmssdChangeMs >= 0) HealthColors.optimal else HealthColors.moderate)
                }
            }
            if (s.favourites.isNotEmpty()) item {
                GroupHead("Favourites")
                s.favourites.forEachIndexed { i, p -> ListRow(p.name, p.subtitle, i, s.favourites.size, onClick = { onOpen(p.id) }) }
            }
            item {
                GroupHead("Tools")
                val tools = listOf(
                    Triple(BreathingExtra.BEST_PACE, "Best pace", s.data.bestPaceBpm?.let { "$it breaths a minute" } ?: "Find the pace that raises your HRV most"),
                    Triple(BreathingExtra.PLANS, "Plans", if (s.data.activePlan != null) "A plan is running" else "7 or 14 days, one practice a day"),
                    Triple(BreathingExtra.HOLD_CHECK, "Breath-hold check", s.data.holdChecks.lastOrNull()?.let { "Last time ${it.second} s" } ?: "How long you can rest with empty lungs"),
                    Triple(BreathingExtra.REMINDERS, "Reminders", s.data.reminderMinuteOfDay?.let { "Every day at %d:%02d".format(it / 60, it % 60) } ?: "Daily reminder is off")
                )
                tools.forEachIndexed { i, (k, name, sub) -> ListRow(name, sub, i, tools.size, onClick = { onExtra(k) }) }
            }
            item { Text("Compared with your own readings before and after each practice.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.padding(start = 4.dp, top = 12.dp)) }
        }
    }
    day?.let { d -> DaySessionsSheet(d, s.sessionsOn(d), s.readings) { day = null } }
}
