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
    val onSets: (Int) -> Unit = {}, val onRamp: (Int, Double) -> Unit = { _, _ -> }, val onPace: (Difficulty) -> Unit = {}, val onMeasureHrv: (Boolean) -> Unit = {},
    val onPart: (Int, Int, Double) -> Unit = { _, _, _ -> }, val onGrow: (Boolean) -> Unit = {}
)

/** Practice setup: how long, how fast, and whether to measure HRV. The mudra is chosen after Start. */
@Composable
fun PranayamaSetupScreen(
    practiceId: String, mudraId: String?, onBack: () -> Unit, onInfo: () -> Unit, onStart: (SessionConfig, List<Mudra>, Int) -> Unit,
    viewModel: PranayamaSetupViewModel = viewModel(factory = PranayamaSetupViewModel.Factory)
) {
    LaunchedEffect(practiceId, mudraId) { viewModel.load(practiceId, mudraId) }
    val state by viewModel.state.collectAsState()
    val s = state?.takeIf { it.practice.id == practiceId } ?: return
    val go = SetupActions(
        onBack, onInfo, { viewModel.rememberCurrent(); onStart(s.config, s.mudras, s.selectedMudra) }, viewModel::toggleFavourite,
        viewModel::setDurationSec, viewModel::stepStage, viewModel::setRounds, viewModel::setRest, viewModel::stepSets, viewModel::stepRamp,
        viewModel::setLevel, viewModel::setMeasureHrv, viewModel::stepPart, viewModel::setGrow
    )
    SetupContent(s, go) { MoreSettings(s, go, viewModel) }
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
            // Sudarshan Kriya keeps its timing as taught.
            if (p.id != PranayamaCatalog.SUDARSHAN_KRIYA) {
                val levels = listOf(Difficulty.L1 to "Easy", Difficulty.L2 to "Standard", Difficulty.L3 to "Deep")
                Segments(levels, if (s.config.isAdvanced) Difficulty.L4 else s.config.difficulty, onPick = go.onPace)
                if (s.config.isAdvanced) Text("Your own seconds. Tap a level to go back to it.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            }
            if (p.isMultiStage) {
                StageRows(s, go)
                BigStepper("Sets", "${s.config.passes}", BreathTimeline.durationText(s.totalSec), "sets", { go.onSets(-1) }, { go.onSets(1) })
            } else {
                PartRows(s.config, 0, go.onPart)
                BigStepper("How long", BreathTimeline.durationText(s.totalSec), "${s.config.cycles} breaths", "how long",
                    { go.onDuration(((s.totalSec / 60).roundToInt() - 1).coerceAtLeast(1) * 60.0) },
                    { go.onDuration(((s.totalSec / 60).roundToInt() + 1).coerceAtMost(30) * 60.0) })
            }
            if (s.config.canGrow) Surface(shape = RoundedCornerShape(22.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
                SwitchRow("Get slower as you go", "Every 5 breaths a little longer, up to a fifth more", s.config.grow, 0, 1, onChange = go.onGrow)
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
            TextButton(onClick = { open = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("More settings", fontSize = TypeScale.body, color = HealthColors.teal) }
            if (s.isRemembered) Text("✓ Your changes are saved", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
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
