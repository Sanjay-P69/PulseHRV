package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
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
    val onBack: () -> Unit = {}, val onInfo: () -> Unit = {}, val onAllMudras: () -> Unit = {}, val onStart: () -> Unit = {}, val onFavourite: () -> Unit = {},
    val onDuration: (Double) -> Unit = {}, val onMudra: (Int) -> Unit = {}, val onStage: (Int, Int) -> Unit = { _, _ -> }, val onRounds: (Int) -> Unit = {}, val onRest: (Boolean) -> Unit = {}
)

/** Practice setup: how long, which mudra, and the breath itself for those who want to adjust it. */
@Composable
fun PranayamaSetupScreen(
    practiceId: String, mudraId: String?, onBack: () -> Unit, onInfo: () -> Unit, onAllMudras: () -> Unit, onStart: (SessionConfig, List<Mudra>, Int) -> Unit,
    viewModel: PranayamaSetupViewModel = viewModel(factory = PranayamaSetupViewModel.Factory)
) {
    LaunchedEffect(practiceId, mudraId) { viewModel.load(practiceId, mudraId) }
    DisposableEffect(practiceId) { onDispose { viewModel.rememberIfChanged() } }
    val state by viewModel.state.collectAsState()
    val s = state?.takeIf { it.practice.id == practiceId } ?: return
    val go = SetupActions(
        onBack, onInfo, onAllMudras, { viewModel.rememberCurrent(); onStart(s.config, s.mudras, s.selectedMudra) }, viewModel::toggleFavourite,
        viewModel::setDurationSec, viewModel::selectMudra, viewModel::stepStage, viewModel::setRounds, viewModel::setRest
    )
    SetupContent(s, go) { AdjustBreath(s, viewModel) }
}

@Composable
internal fun SetupContent(s: PranayamaSetupUiState, go: SetupActions, adjust: @Composable () -> Unit = {}) {
    val p = s.practice
    var consent by remember(p.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        BackBar(p.name, go.onBack, strong = true) {
            IconButton(onClick = go.onFavourite, modifier = Modifier.size(48.dp)) {
                Icon(if (s.isFavourite) AppIcons.starFull else AppIcons.star, if (s.isFavourite) "Remove from favourites" else "Add to favourites", tint = HealthColors.teal)
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            item {
                Column(Modifier.padding(start = 44.dp)) {
                    Text(p.subtitle, color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp)
                    TextButton(onClick = go.onInfo, contentPadding = PaddingValues(0.dp), modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Benefits and how to do it", color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                    }
                }
            }
            s.caution?.let { msg -> item { Restrictions(listOf(msg)); Spacer(Modifier.height(12.dp)) } }
            when {
                p.finish != null -> item { KriyaRounds(s, go) }
                p.id == PranayamaCatalog.MORNING -> item { MorningSets(s, go) }
                else -> item { HowLong(s, go.onDuration) }
            }
            item { MudraPicker(s, go) }
            item { adjust() }
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (p.advanced) AdvancedConsent(consent) { consent = it }
            MainButton("Start practice · ${BreathTimeline.durationText(s.totalSec)}", icon = AppIcons.play, enabled = !p.advanced || consent, onClick = go.onStart)
        }
    }
}

@Composable
private fun HowLong(s: PranayamaSetupUiState, onDuration: (Double) -> Unit) = Column(Modifier.padding(horizontal = 4.dp)) {
    val p = s.practice
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("How long?", color = HealthColors.titleColor, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Text(BreathTimeline.durationText(s.totalSec), color = HealthColors.teal, fontSize = TypeScale.headline, fontWeight = FontWeight.Medium)
    }
    val count = if (p.isMultiStage) s.config.passes.let { "$it ${if (it == 1) "round" else "rounds"}" } else "${s.config.cycles} breaths"
    SlimSlider((s.totalSec / 60).toFloat().coerceIn(1f, MAX_MIN), 1f..MAX_MIN, onChange = { onDuration(it.roundToInt() * 60.0) },
        modifier = Modifier.semantics { contentDescription = "How long"; stateDescription = "${BreathTimeline.durationText(s.totalSec)}, $count" })
    Row {
        Text("1 min", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, modifier = Modifier.weight(1f))
        Text(count, color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
        Text("${MAX_MIN.toInt()} min", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
    }
}

private const val MAX_MIN = 30f

/** Sudarshan Kriya: breaths of each part, rounds, and the rest at the end. */
@Composable
private fun KriyaRounds(s: PranayamaSetupUiState, go: SetupActions) = Column {
    val c = s.config
    SectionHead("Each round")
    val rows = c.stages + listOfNotNull(c.finish)
    rows.forEachIndexed { i, st ->
        val last = i == rows.size - 1
        if (last) Spacer(Modifier.height(8.dp))
        val sec = BreathTimeline.fmt(st.ratio[0] * c.effectiveBaseSec)
        ListRow(if (last) "Slow finish, once" else st.name, "$sec s in, $sec s out", if (last) 0 else i, if (last) 1 else rows.size - 1, color = HealthColors.cardBackground,
            trailing = { Stepper("${st.cycles} breaths", { go.onStage(i, -1) }, { go.onStage(i, 1) }, st.name) })
    }
    Row(Modifier.padding(start = 4.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Rounds", color = HealthColors.titleColor, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(end = 16.dp))
        Segments(listOf(1 to "1", 2 to "2", 3 to "3"), c.passes, onPick = go.onRounds)
    }
    Spacer(Modifier.height(12.dp))
    SwitchRow("Rest at the end", "5 minutes lying down, with music only", c.restSec > 0, 0, 1, onChange = go.onRest)
    Surface(shape = RoundedCornerShape(20.dp), color = HealthColors.row, modifier = Modifier.padding(top = 12.dp).fillMaxWidth()) {
        Text(PranayamaCatalog.KRIYA_CARE, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, lineHeight = 20.sp, modifier = Modifier.padding(16.dp))
    }
}

/** Morning Wake-Up: how many of each breath in a set, and how many sets. "Reset to default" brings back the 8, 2, 10, 3, 10, 2. */
@Composable
private fun MorningSets(s: PranayamaSetupUiState, go: SetupActions) = Column {
    val c = s.config
    SectionHead("Each set, ${c.stages.sumOf { it.cycles }} cycles")
    c.stages.forEachIndexed { i, st ->
        val (a, hold, out, rest) = st.ratio.map { BreathTimeline.fmt(it * c.effectiveBaseSec) }
        val breath = if (st.ratio.distinct().size == 1) "$a s each part" else if (st.ratio[1] > 0.0) "In $a, hold $hold, out $out, hold $rest s" else "$a s in, $out s out"
        ListRow(st.name, breath, i, c.stages.size, color = HealthColors.cardBackground,
            trailing = { Stepper("${st.cycles}", { go.onStage(i, -1) }, { go.onStage(i, 1) }, st.name) })
    }
    Row(Modifier.padding(start = 4.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Sets", color = HealthColors.titleColor, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(end = 16.dp))
        Segments(listOf(1 to "1", 2 to "2", 3 to "3"), c.passes, onPick = go.onRounds)
    }
}

/** Three mudras that suit the practice, the chosen one large; "All hand positions" opens the rest. */
@Composable
private fun MudraPicker(s: PranayamaSetupUiState, go: SetupActions) = Column(Modifier.padding(top = 8.dp)) {
    SectionHead("Mudras", action = "All hand positions", onAction = go.onAllMudras)
    Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        s.mudras.forEachIndexed { i, m ->
            val on = i == s.selectedMudra
            val shape = RoundedCornerShape(28.dp)
            MudraPicture(m, Modifier.weight(if (on) 1.45f else 1f).aspectRatio(1f).then(if (on) Modifier.border(2.dp, HealthColors.teal, shape).padding(4.dp) else Modifier)
                .clip(shape).clickable { go.onMudra(i) }.semantics { contentDescription = m.name; selected = on }, ring = true)
        }
    }
    s.mudras.getOrNull(s.selectedMudra)?.let { m ->
        Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp)) {
            Text(m.name, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium)
            Text(m.steps.first(), color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp)
            MudraInfos.of(m.id)?.let { Text(it.use, color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 22.sp) }
        }
    }
}

/** "Adjust breath (4 s in, 8 s out)": the in-breath, cycles, level, auto-increase and saved versions, closed by default. */
@Composable
private fun AdjustBreath(s: PranayamaSetupUiState, vm: PranayamaSetupViewModel) {
    val c = s.config; val p = s.practice
    var open by remember(p.id) { mutableStateOf(false) }
    var versions by remember(p.id) { mutableStateOf(vm.ownVersions()) }
    val first = BreathTimeline.build(c.copy(warmUp = false)).filter { it.cycle == 1 }.map { it.type to it.durationSec }
    Column(Modifier.padding(top = 16.dp)) {
        HorizontalDivider(color = HealthColors.divider)
        Row(Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Close" else "Open") { open = !open }.heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (open) AppIcons.down else AppIcons.next, null, tint = HealthColors.subtitleColor, modifier = Modifier.size(20.dp))
            Text("Adjust breath", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(start = 12.dp))
            Text("  (${breathText(first).replaceFirstChar { it.lowercase() }})", color = HealthColors.subtitleColor, fontSize = TypeScale.body, maxLines = 1, modifier = Modifier.weight(1f))
        }
        HorizontalDivider(color = HealthColors.divider)
        if (open) Column(Modifier.padding(horizontal = 4.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Line("In-breath") { Stepper("${BreathTimeline.fmt(c.baseInhaleSec)} s", { vm.stepBase(-0.5) }, { vm.stepBase(0.5) }, "in-breath") }
            if (p.finish == null && p.id != PranayamaCatalog.MORNING) Line("Cycles") { Stepper("${c.cycles}", { vm.stepCycles(false) }, { vm.stepCycles(true) }, "cycles") }
            Text("The other parts of the breath keep their share of the in-breath.", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            Text("Level", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
            Segments(Difficulty.entries.map { it to it.label.substringAfter(' ') }, c.difficulty, onPick = vm::setDifficulty)
            SwitchRow("Increase slowly", "Starts each session gently, and adds half a second after every 3 full sessions (${s.completions} done)", s.autoIncrease, 0, 1, onChange = vm::setAutoIncrease)
            MyVersionsRow(versions, s.isRemembered, onApply = vm::applyOwnVersion,
                onDelete = { vm.deleteOwnVersion(it); versions = vm.ownVersions() },
                onSave = { vm.saveOwnVersion(it); versions = vm.ownVersions() }, onReset = vm::resetToDefault)
        }
    }
}

@Composable
private fun Line(label: String, control: @Composable () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(label, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f)); control()
}
