package com.pulsehrv.app.mobile.ui.pranayama

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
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
import com.pulsehrv.app.mobile.pranayama.Difficulty
import com.pulsehrv.app.mobile.pranayama.Mudra
import com.pulsehrv.app.mobile.pranayama.SessionConfig

/** Practice setup: stages, inhale base, cycles ⇄ duration, difficulty, and the 3 suggested mudras. */
@Composable
fun PranayamaSetupScreen(
    practiceId: String,
    onBack: () -> Unit,
    onStart: (SessionConfig, List<Mudra>, Int) -> Unit,
    viewModel: PranayamaSetupViewModel = viewModel(factory = PranayamaSetupViewModel.Factory)
) {
    LaunchedEffect(practiceId) { viewModel.load(practiceId) }
    val state by viewModel.state.collectAsState()
    BackHandler(onBack = onBack)
    val s = state ?: return
    val c = s.config
    val p = s.practice
    var stagesOpen by remember { mutableStateOf(false) }
    var consent by remember(p.id) { mutableStateOf(false) }
    var versions by remember(p.id) { mutableStateOf(viewModel.ownVersions()) }

    Column(Modifier.fillMaxSize().background(HealthColors.background).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(Space.s), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = HealthColors.titleColor) }
            Column(Modifier.weight(1f)) {
                Text(p.name, color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold)
                Text("${p.subtitle} · ${BreathTimeline.durationText(s.totalSec)} · ${c.cycles} cycles",
                    color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            }
            if (s.autoIncrease && s.progressionLevel > 0) {
                Surface(shape = RoundedCornerShape(50), color = HealthColors.teal.copy(alpha = 0.15f)) {
                    Text("Level ${s.progressionLevel + 1}", color = HealthColors.teal, fontSize = TypeScale.caption,
                        modifier = Modifier.padding(horizontal = Space.s, vertical = Space.xs))
                }
                Spacer(Modifier.width(Space.s))
            }
            IconButton(onClick = viewModel::toggleFavourite) {
                Icon(if (s.isFavourite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    if (s.isFavourite) "Remove from favourites" else "Add to favourites", tint = HealthColors.teal)
            }
        }
        HorizontalDivider(color = HealthColors.divider)

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(Space.l), verticalArrangement = Arrangement.spacedBy(Space.l)) {
            s.caution?.let { msg ->
                item {
                    Surface(shape = RoundedCornerShape(12.dp), color = HealthColors.moderate.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, HealthColors.moderate.copy(alpha = 0.5f))) {
                        Text("◆ $msg", color = HealthColors.bodyColor, fontSize = TypeScale.body, modifier = Modifier.padding(Space.m))
                    }
                }
            }
            item { PracticeGuideCard(p) }
            // Stage breakdown (scaled to the chosen base)
            item {
                SetupCard {
                    val unit = c.effectiveBaseSec
                    if (p.isMultiStage) {
                        Text("Stages (${p.stages.size}) · repeated ${c.passes}×", color = HealthColors.titleColor,
                            fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
                        val shown = if (stagesOpen) p.stages else p.stages.take(4)
                        shown.forEachIndexed { i, st ->
                            val secs = st.ratio.map { it * unit }
                            Column(Modifier.padding(top = Space.s)) {
                                Text("Stage ${i + 1}: ${st.cycles}× (${secs.joinToString("-") { BreathTimeline.fmt(it) }})",
                                    color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                                Text("${st.name} · In ${BreathTimeline.fmt(secs[0])}s · Hold ${BreathTimeline.fmt(secs[1])}s · " +
                                    "Out ${BreathTimeline.fmt(secs[2])}s · Empty ${BreathTimeline.fmt(secs[3])}s",
                                    color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                            }
                        }
                        if (p.stages.size > 4) TextButton(onClick = { stagesOpen = !stagesOpen }) {
                            Text(if (stagesOpen) "Show fewer" else "Show ${p.stages.size - 4} more stages")
                            Icon(if (stagesOpen) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
                        }
                    } else {
                        Text("Breath shape", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
                        val first = BreathTimeline.build(c.copy(cycles = 1, warmUp = false)).firstOrNull()?.cycleSec ?: emptyList()
                        PhaseValues(first)
                        if (p.holdOutRampFrom != null) Text("The empty pause grows from ${p.holdOutRampFrom}× to ${p.holdOutRampTo}× the base over the session.",
                            color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                    }
                }
            }
            // Controls
            item {
                SetupCard {
                    Text("Inhale base: ${BreathTimeline.fmt(c.baseInhaleSec)} s", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
                    Slider(value = c.baseInhaleSec.toFloat(), onValueChange = { viewModel.setBase(it.toDouble()) },
                        valueRange = BreathTimeline.MIN_BASE.toFloat()..BreathTimeline.MAX_BASE.toFloat(), steps = 17)
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        listOf(-0.5, -0.1, 0.1, 0.5).forEach { d ->
                            OutlinedButton(onClick = { viewModel.stepBase(d) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) {
                                Text((if (d > 0) "+" else "−") + BreathTimeline.fmt(kotlin.math.abs(d)))
                            }
                        }
                    }
                    Spacer(Modifier.height(Space.m))
                    Stepper("Cycles", c.cycles.toString(), { viewModel.stepCycles(false) }, { viewModel.stepCycles(true) })
                    Spacer(Modifier.height(Space.s))
                    Text("Duration: ${BreathTimeline.durationText(s.totalSec)}", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
                    Slider(value = (s.totalSec / 60.0).toFloat().coerceIn(1f, 30f), onValueChange = { viewModel.setDurationSec(it * 60.0) },
                        valueRange = 1f..30f)
                    Spacer(Modifier.height(Space.s))
                    Text("Level", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        Difficulty.entries.forEach { d ->
                            FilterChip(selected = c.difficulty == d, onClick = { viewModel.setDifficulty(d) },
                                label = { Text("${d.label.substringBefore(' ')} ${d.factor}×", fontSize = TypeScale.caption) })
                        }
                    }
                    Text(c.difficulty.label.substringAfter(' ') + ": every phase is ${c.difficulty.factor}× the base.",
                        color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                    Spacer(Modifier.height(Space.m))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Auto-increase difficulty", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                            Text("Eases in over the first fifth of each session, and adds 0.5 s to the base after every 3 full sessions " +
                                "(${s.completions} done).", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                        }
                        Switch(checked = s.autoIncrease, onCheckedChange = viewModel::setAutoIncrease)
                    }
                }
            }
            item {
                MyVersionsRow(versions, s.isRemembered, onApply = viewModel::applyOwnVersion,
                    onDelete = { viewModel.deleteOwnVersion(it); versions = viewModel.ownVersions() },
                    onSave = { viewModel.saveOwnVersion(it); versions = viewModel.ownVersions() }, onReset = viewModel::resetToDefault)
            }
            // Mudras in priority order
            item { Text("Suggested mudras (priority order)", color = HealthColors.titleColor, fontSize = TypeScale.section, fontWeight = FontWeight.SemiBold) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                    itemsIndexed(s.mudras) { i, m ->
                        val sel = i == s.selectedMudra
                        Surface(onClick = { viewModel.selectMudra(i) }, shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground,
                            border = BorderStroke(if (sel) 2.dp else 1.dp, if (sel) HealthColors.teal else HealthColors.cardBorder),
                            modifier = Modifier.width(260.dp)) {
                            Column(Modifier.padding(Space.l)) {
                                Text("#${i + 1} priority", color = if (sel) HealthColors.teal else HealthColors.subtitleColor,
                                    fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold)
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = Space.s)) {
                                    MudraIcon(m, if (sel) HealthColors.teal else HealthColors.bodyColor)
                                    Spacer(Modifier.width(Space.m))
                                    Column {
                                        Text(m.name, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
                                        Text(m.focus, color = HealthColors.subtitleColor, fontSize = TypeScale.caption, maxLines = 2)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            s.expandedMudra?.let { i ->
                s.mudras.getOrNull(i)?.let { m ->
                    item {
                        SetupCard {
                            Text("How to hold ${m.name}", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
                            m.steps.forEachIndexed { k, st -> Text("${k + 1}. $st", color = HealthColors.bodyColor, fontSize = TypeScale.body) }
                        }
                    }
                }
            }
        }

        if (p.advanced) Box(Modifier.padding(horizontal = Space.l)) { AdvancedConsent(consent) { consent = it } }
        Button(onClick = { viewModel.rememberCurrent(); onStart(c, s.mudras, s.selectedMudra) }, enabled = !p.advanced || consent,
            modifier = Modifier.fillMaxWidth().padding(Space.l).height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HealthColors.teal, contentColor = HealthColors.onAccent)) {
            Text("Start practice", fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(Space.s))
            Icon(Icons.Filled.PlayArrow, null)
        }
    }
}

@Composable
private fun SetupCard(content: @Composable ColumnScope.() -> Unit) = Surface(
    shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground, border = BorderStroke(1.dp, HealthColors.cardBorder),
    modifier = Modifier.fillMaxWidth()
) { Column(Modifier.padding(Space.l), content = content) }

@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = onMinus, modifier = Modifier.size(48.dp), contentPadding = PaddingValues(0.dp)) { Text("−") }
        Text(value, color = HealthColors.titleColor, fontSize = TypeScale.title, modifier = Modifier.widthIn(min = 56.dp).padding(horizontal = Space.s),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        OutlinedButton(onClick = onPlus, modifier = Modifier.size(48.dp), contentPadding = PaddingValues(0.dp)) { Text("+") }
    }

/** "6s Inhale · 10.5s Hold · 12s Exhale · 0s Empty" in four columns. */
@Composable
fun PhaseValues(secs: List<Double>) = Row(Modifier.fillMaxWidth().padding(top = Space.s)) {
    val labels = listOf("Inhale", "Hold", "Exhale", "Empty")
    val colors = listOf(HealthColors.teal, HealthColors.neutral, HealthColors.strained, HealthColors.subtitleColor)
    secs.forEachIndexed { i, v ->
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${BreathTimeline.fmt(v)}s", color = colors[i], fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
            Text(labels[i], color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
        }
    }
}
