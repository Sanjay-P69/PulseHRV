package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.*
import com.pulsehrv.app.mobile.ui.common.*
import kotlin.math.roundToInt

/** Everything a tap on the setup page can do. */
internal class SetupActions(
    val onBack: () -> Unit = {}, val onInfo: () -> Unit = {}, val onStart: () -> Unit = {}, val onFavourite: () -> Unit = {},
    val onDuration: (Double) -> Unit = {}, val onStage: (Int, Int) -> Unit = { _, _ -> }, val onRounds: (Int) -> Unit = {}, val onRest: (Boolean) -> Unit = {},
    val onSets: (Int) -> Unit = {}, val onRamp: (Int, Double) -> Unit = { _, _ -> }, val onPace: (Difficulty) -> Unit = {}, val onMeasureHrv: (Boolean) -> Unit = {}
)

/** Practice setup: how long, how fast, and whether to measure HRV. The mudra is chosen after Start. */
@Composable
fun PranayamaSetupScreen(
    practiceId: String, mudraId: String?, onBack: () -> Unit, onInfo: () -> Unit, onStart: (SessionConfig, List<Mudra>, Int) -> Unit,
    viewModel: PranayamaSetupViewModel = viewModel(factory = PranayamaSetupViewModel.Factory)
) {
    LaunchedEffect(practiceId, mudraId) { viewModel.load(practiceId, mudraId) }
    DisposableEffect(practiceId) { onDispose { viewModel.rememberIfChanged() } }
    val state by viewModel.state.collectAsState()
    val s = state?.takeIf { it.practice.id == practiceId } ?: return
    val go = SetupActions(
        onBack, onInfo, { viewModel.rememberCurrent(); onStart(s.config, s.mudras, s.selectedMudra) }, viewModel::toggleFavourite,
        viewModel::setDurationSec, viewModel::stepStage, viewModel::setRounds, viewModel::setRest, viewModel::stepSets, viewModel::stepRamp,
        viewModel::setDifficulty, viewModel::setMeasureHrv
    )
    SetupContent(s, go) {
        if (s.practice.isMultiStage) {
            SetsBlock(s, go, go.onSets)
            if (s.practice.finish != null) KriyaExtras(s, go)
        }
        s.config.ramp?.let { RampBlock(it, go.onRamp) }
        AdjustBreathBlock(s, viewModel)
    }
}

/** One screen without scrolling at normal text size; [more] holds everything seldom changed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SetupContent(s: PranayamaSetupUiState, go: SetupActions, more: @Composable () -> Unit = {}) {
    val p = s.practice
    var consent by remember(p.id) { mutableStateOf(false) }
    var open by remember(p.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        BackBar(p.name, go.onBack, strong = true) {
            IconButton(onClick = go.onFavourite, modifier = Modifier.size(48.dp)) {
                Icon(if (s.isFavourite) AppIcons.starFull else AppIcons.star, if (s.isFavourite) "Remove from favourites" else "Add to favourites", tint = HealthColors.teal)
            }
        }
        // Scrolls only when very large text or a caution leaves no room.
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            s.caution?.let { Restrictions(listOf(it)) }
            val count = if (p.isMultiStage) s.config.passes.let { "$it ${if (it == 1) "set" else "sets"}" } else "${s.config.cycles} breaths"
            if (p.isMultiStage) BigStepper("Sets", "${s.config.passes}", BreathTimeline.durationText(s.totalSec), "sets", { go.onSets(-1) }, { go.onSets(1) })
            else BigStepper("How long", BreathTimeline.durationText(s.totalSec), count, "how long",
                { go.onDuration(((s.totalSec / 60).roundToInt() - 1).coerceAtLeast(1) * 60.0) },
                { go.onDuration(((s.totalSec / 60).roundToInt() + 1).coerceAtMost(30) * 60.0) })
            // Sudarshan Kriya and own seconds keep their timing; they are changed under More.
            if (p.id != PranayamaCatalog.SUDARSHAN_KRIYA && !s.config.isAdvanced) {
                val paces = listOf(Difficulty.L1, Difficulty.L2, Difficulty.L3)
                val i = paces.indexOf(s.config.difficulty).coerceAtLeast(0)
                val sec = s.config.secondsOf(0)
                BigStepper("Pace", listOf("Easy", "Standard", "Deep")[i], "in ${BreathTimeline.fmt(sec[0])} s, out ${BreathTimeline.fmt(sec[2])} s", "pace",
                    { go.onPace(paces[(i - 1).coerceAtLeast(0)]) }, { go.onPace(paces[(i + 1).coerceAtMost(2)]) })
            }
            Surface(shape = RoundedCornerShape(22.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.toggleable(s.config.measureHrv, role = Role.Switch, onValueChange = go.onMeasureHrv).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Also measure HRV", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
                        Text("Wear the watch and keep that arm still", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                    }
                    Switch(checked = s.config.measureHrv, onCheckedChange = null)
                }
            }
            Surface(onClick = { open = true }, shape = RoundedCornerShape(18.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
                Text("More: own seconds, saved versions", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(16.dp))
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (p.advanced) AdvancedConsent(consent) { consent = it }
            MainButton("Start · ${BreathTimeline.durationText(s.totalSec)}", icon = AppIcons.play, enabled = !p.advanced || consent, onClick = go.onStart)
        }
    }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }, containerColor = HealthColors.background) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 32.dp)) { more() }
    }
}

/** A name, then a large − value + row. */
@Composable
private fun BigStepper(name: String, value: String, hint: String, what: String, onLess: () -> Unit, onMore: () -> Unit) =
    Surface(shape = RoundedCornerShape(26.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(name, color = HealthColors.subtitleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton(AppIcons.minus, "Less: $what", onLess, Modifier.size(64.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(value, color = HealthColors.titleColor, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(hint, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, textAlign = TextAlign.Center)
                }
                RoundButton(AppIcons.plus, "More: $what", onMore, Modifier.size(64.dp))
            }
        }
    }

/** Sudarshan Kriya: the rest at the end and its care note. */
@Composable
private fun KriyaExtras(s: PranayamaSetupUiState, go: SetupActions) = Column(Modifier.padding(top = 12.dp)) {
    SwitchRow("Rest at the end", "5 minutes lying down, with music only", s.config.restSec > 0, 0, 1, onChange = go.onRest)
    Surface(shape = RoundedCornerShape(20.dp), color = HealthColors.row, modifier = Modifier.padding(top = 12.dp).fillMaxWidth()) {
        Text(PranayamaCatalog.KRIYA_CARE, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, lineHeight = 20.sp, modifier = Modifier.padding(16.dp))
    }
}
