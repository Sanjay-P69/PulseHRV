package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.*
import com.pulsehrv.app.mobile.ui.common.*
import kotlinx.coroutines.launch

private val edges = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)

@Composable
private fun PageHead(title: String, sub: String) = Column(Modifier.padding(horizontal = 4.dp)) {
    BigTitle(title)
    Text(sub, color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 24.sp, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun H2(text: String) = Text(text, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 24.dp, bottom = 10.dp))

/** "5 min", "10 min 24 s" for a practice as it comes. */
/** "Last done Sat 20 Dec · 6 times this month"; null when never finished. */
internal fun doneLine(id: String): String? {
    val h = PracticeStore.loaded()?.history ?: return null
    val last = PracticeStats.lastDone(id, h) ?: return null
    val n = PracticeStats.timesThisMonth(id, h, java.time.LocalDate.now())
    val day = java.text.SimpleDateFormat("EEE d MMM", java.util.Locale.getDefault()).format(java.util.Date(last))
    return "Last done $day · " + if (n == 0) "not yet this month" else "$n ${if (n == 1) "time" else "times"} this month"
}

/** The length the user last set for it, else as it is made. */
internal fun practiceTime(p: PranayamaPractice) = BreathTimeline.durationText(BreathTimeline.totalSec(PracticeStats.configFor(p, PracticeStore.loaded()?.settings?.get(p.id))))

/** Every exercise in its six groups, or only the [section] that was tapped; a tap opens its page. */
@Composable
fun ExercisesScreen(modifier: Modifier, section: PracticeSection?, onBack: () -> Unit, onOpen: (String) -> Unit) = Column(modifier) {
    BackBar("Breathe", onBack)
    LazyColumn(contentPadding = edges) {
        item { PageHead(section?.label ?: "Breathing exercises", "Tap one to read its benefits and how to do it."); if (section != null) Spacer(Modifier.height(14.dp)) }
        (section?.let { listOf(it) } ?: PracticeSection.entries).forEach { sec ->
            item(key = sec.name) {
                if (section == null) GroupHead(sec.label)
                val ps = remember(sec) { PranayamaCatalog.inSection(sec) }
                ps.forEachIndexed { i, p -> ListRow(p.name, listOfNotNull(ExerciseInfos.of(p.id)?.goodFor ?: p.subtitle, doneLine(p.id)).joinToString("\n"), i, ps.size, onClick = { onOpen(p.id) }, value = practiceTime(p), valueColor = HealthColors.subtitleColor) }
            }
        }
    }
}

/** "In 4 s, hold 7 s, out 8 s". */
internal fun timing(p: PranayamaPractice): String {
    if (p.isMultiStage) return p.subtitle
    val s = BreathTimeline.build(SessionConfig(p)).let { all -> all.filter { it.cycle == 1 } }
    val last = BreathTimeline.build(SessionConfig(p)).let { all -> all.filter { it.cycle == all.last().cycle } }
    return breathText(s.map { it.type to it.durationSec }, last.map { it.type to it.durationSec })
}

internal fun breathText(first: List<Pair<BreathPhaseType, Double>>, last: List<Pair<BreathPhaseType, Double>> = first): String =
    BreathPhaseType.entries.mapNotNull { t ->
        val a = first.firstOrNull { it.first == t }?.second ?: 0.0; val b = last.firstOrNull { it.first == t }?.second ?: 0.0
        if (a <= 0.0 && b <= 0.0) return@mapNotNull null
        val word = when (t) { BreathPhaseType.INHALE -> "in"; BreathPhaseType.HOLD_IN -> "hold"; BreathPhaseType.EXHALE -> "out"; else -> "rest" }
        "$word ${BreathTimeline.fmt(a)}" + (if (kotlin.math.abs(a - b) > 0.05) " to ${BreathTimeline.fmt(b)}" else "") + " s"
    }.joinToString(", ").replaceFirstChar { it.uppercase() }

/** The breath drawn as a line: up is in, flat is a hold, down is out. */
@Composable
internal fun BreathLine(p: PranayamaPractice, modifier: Modifier) {
    val pts = remember(p.id) {
        val all = BreathTimeline.build(SessionConfig(p))
        // One breath of each stage (two of short ones); a single rhythm is shown twice.
        val show = if (p.isMultiStage) p.stages.flatMapIndexed { i, st ->
            val from = all.first { it.stageName == st.name }.cycle
            all.filter { it.cycle in from until from + if (st.ratio[0] * p.defaultBaseInhaleSec < 2 && i > 0) 2 else 1 }
        } else all.filter { it.cycle <= if (all.filter { q -> q.cycle == 1 }.sumOf { q -> q.durationSec } > 15) 1 else 2 }
        var t = 0.0
        buildList {
            add(0.0 to 0.0)
            show.forEach { ph -> t += ph.durationSec; val up = ph.type == BreathPhaseType.INHALE || ph.type == BreathPhaseType.HOLD_IN; add(t to if (up) BreathTimeline.peakOf(ph) else 0.0) }
        }
    }
    val line = HealthColors.teal; val words = "Breath line. ${timing(p)}"
    Canvas(modifier.semantics { contentDescription = words }) {
        val w = 5.dp.toPx(); val total = pts.last().first
        fun x(t: Double) = (w + t / total * (size.width - 2 * w)).toFloat()
        fun y(l: Double) = (size.height - w - l * (size.height - 2 * w)).toFloat()
        val path = Path().apply { pts.forEachIndexed { i, (t, l) -> if (i == 0) moveTo(x(t), y(l)) else lineTo(x(t), y(l)) } }
        drawPath(path, line, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun ExerciseInfoScreen(modifier: Modifier, practiceId: String, onBack: () -> Unit, onStart: () -> Unit) {
    val p = PranayamaCatalog.byId(practiceId) ?: return
    val info = ExerciseInfos.of(practiceId) ?: return
    val links = LocalUriHandler.current
    Column(modifier) {
        BackBar("Breathing exercises", onBack)
        LazyColumn(contentPadding = edges) {
            item { PageHead(p.name, "${info.otherName} · ${p.section.label}") }
            item {
                Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        BreathLine(p, Modifier.fillMaxWidth().height(84.dp))
                        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(practiceTime(p), color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                                Text(timing(p), color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp)
                                doneLine(p.id)?.let { Text(it, color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp) }
                            }
                            Button(onClick = onStart, modifier = Modifier.padding(start = 12.dp).heightIn(min = 52.dp), colors = ButtonDefaults.buttonColors(containerColor = HealthColors.teal, contentColor = HealthColors.onAccent)) {
                                Text("Start", fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
            item {
                H2("Benefits")
                Text("Good for: ${info.goodFor}", color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 24.sp, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
                Ticks(info.benefits)
            }
            item { H2("How to do it"); Steps(info.howTo) }
            // Only where a study of this exercise is listed; without one the section is left out (owner, 21 Dec).
            if (info.studiedItself) item {
                H2("What research shows")
                Column(Modifier.padding(horizontal = 4.dp)) {
                    Text(info.evidence.text, color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
                    if (info.evidence != Evidence.NONE) Text(info.research, color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 24.sp)
                    if (info.references.isNotEmpty()) {
                        Text("References", color = HealthColors.subtitleColor, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
                        info.references.forEach { r ->
                            Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { runCatching { links.openUri(r.url) } }, contentAlignment = Alignment.CenterStart) {
                                Text(r.title, color = HealthColors.teal, fontSize = TypeScale.body, lineHeight = 21.sp, textDecoration = TextDecoration.Underline)
                            }
                        }
                    }
                }
            }
            item { H2("Restrictions"); Restrictions(info.restrictions) }
        }
    }
}

/** The 31 mudras in their six groups. */
@Composable
fun MudrasScreen(modifier: Modifier, onBack: () -> Unit, onOpen: (String) -> Unit) = Column(modifier) {
    BackBar("Breathe", onBack)
    LazyColumn(contentPadding = edges) {
        item { PageHead("Mudras", "Tap one to read its benefits and how to do it.") }
        MudraInfos.groups.forEach { g ->
            item(key = g.name) {
                GroupHead(g.label)
                MudraInfos.inGroup(g).chunked(3).forEach { row ->
                    Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { m ->
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp, 24.dp, 4.dp, 4.dp)).clickable(role = Role.Button) { onOpen(m.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                MudraPicture(m, Modifier.fillMaxWidth().aspectRatio(1f))
                                Text(m.name.removeSuffix(" Mudra"), color = HealthColors.titleColor, fontSize = TypeScale.caption, letterSpacing = 0.sp, lineHeight = 18.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/** One mudra; a swipe left or right, or the arrows, goes to the next one in the order of the list. */
@Composable
fun MudraInfoScreen(modifier: Modifier, mudraId: String, onBack: () -> Unit, onUse: (String) -> Unit) {
    val order = remember { MudraInfos.groups.flatMap { MudraInfos.inGroup(it) } }
    val start = order.indexOfFirst { it.id == mudraId }
    if (start < 0) return
    val pager = rememberPagerState(start) { order.size }
    val scope = rememberCoroutineScope()
    Column(modifier) {
        BackBar("Mudras", onBack)
        HorizontalPager(pager, Modifier.weight(1f), key = { order[it].id }) { i ->
            MudraPage(order[i], "${i + 1} of ${order.size}", onUse = { onUse(order[i].id) },
                onPrevious = if (i == 0) null else ({ scope.launch { pager.animateScrollToPage(i - 1) } }), onNext = if (i == order.lastIndex) null else ({ scope.launch { pager.animateScrollToPage(i + 1) } }))
        }
    }
}

@Composable
private fun Arrow(icon: ImageVector, label: String, onClick: (() -> Unit)?) =
    FilledIconButton(onClick = onClick ?: {}, enabled = onClick != null, modifier = Modifier.size(48.dp),
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = HealthColors.innerSurface, contentColor = HealthColors.titleColor, disabledContainerColor = Color.Transparent, disabledContentColor = Color.Transparent)) { Icon(icon, label) }

@Composable
private fun MudraPage(m: Mudra, place: String, onUse: () -> Unit, onPrevious: (() -> Unit)?, onNext: (() -> Unit)?) {
    val info = MudraInfos.of(m.id) ?: return
    LazyColumn(Modifier.fillMaxSize(), contentPadding = edges) {
        item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { MudraPicture(m, Modifier.widthIn(max = 280.dp).fillMaxWidth(0.75f).aspectRatio(1f), corner = 32.dp, turn = true) } }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Arrow(AppIcons.previous, "Previous mudra", onPrevious)
                Text(place, color = HealthColors.subtitleColor, fontSize = TypeScale.body)
                Arrow(AppIcons.next, "Next mudra", onNext)
            }
        }
        item {
            Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 16.dp)) {
                BigTitle(m.name)
                Text(info.use, color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(top = 2.dp))
            }
            MainButton("Use in a practice", onClick = onUse)
        }
        item {
            H2("Benefits")
            Text("In yoga tradition it is used for:", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            Ticks(info.benefits)
        }
        item { H2("How to do it"); Steps(info.howTo) }
        item { H2("Restrictions"); Restrictions(info.restrictions) }
    }
}
