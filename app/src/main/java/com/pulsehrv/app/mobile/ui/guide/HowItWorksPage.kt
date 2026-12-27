package com.pulsehrv.app.mobile.ui.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.data.DayGuide
import com.pulsehrv.app.mobile.insights.HowItWorks
import com.pulsehrv.app.mobile.insights.HowItWorks.Topic
import com.pulsehrv.app.mobile.insights.Ready
import com.pulsehrv.app.mobile.insights.SleepScore
import com.pulsehrv.app.mobile.ui.common.*
import kotlinx.coroutines.flow.MutableStateFlow

/** Today's own figures for the page, worked out by Today. In memory only. */
object GuideNow {
    data class Figures(val ready: Ready? = null, val score: SleepScore.Score? = null, val compare: DayGuide.Comparison? = null)
    val figures = MutableStateFlow(Figures())
}

/** The round "i" beside a word: opens the one page that explains it, at the right topic. */
@Composable
fun InfoButton(topic: Topic, label: String, modifier: Modifier = Modifier, score: SleepScore.Score? = null) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = modifier.size(48.dp)) { Icon(AppIcons.info, label, tint = HealthColors.teal, modifier = Modifier.size(24.dp)) }
    if (open) HowItWorksDialog(topic, score) { open = false }
}

@Composable
fun HowItWorksDialog(topic: Topic?, score: SleepScore.Score? = null, onClose: () -> Unit) {
    val f by GuideNow.figures.collectAsState()
    FullPage("How PulseHRV works", onClose) { HowItWorksContent(topic, if (score != null) f.copy(score = score) else f) }
}

/** [first]: the topic that was asked about; it comes on top, already open. */
@Composable
internal fun ColumnScope.HowItWorksContent(first: Topic?, f: GuideNow.Figures) {
    if (first == null) Body("Every rule behind the words in this app. Tap one to read it.", Modifier.padding(horizontal = Space.xs))
    (listOfNotNull(first) + Topic.entries.filter { it != first }).forEach { t -> key(t) { TopicCard(t, HowItWorks.mine(t, f.ready, f.score), t == first) } }
    f.compare?.let { c ->
        PageCard {
            Title("Old way and new way on your days")
            Body("Over your last ${c.days} ${if (c.days == 1) "day" else "days"}, the word on single readings changed ${"%.1f".format(c.single)} times a day. The new advice would have changed ${"%.1f".format(c.advice)} times a day.", Modifier.padding(top = Space.xs))
        }
    }
    Small("Rules last changed on ${HowItWorks.CHANGED}. ${HowItWorks.WHAT}", Modifier.padding(horizontal = Space.xs))
}

@Composable
private fun Title(text: String, modifier: Modifier = Modifier) =
    Text(text, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = modifier.semantics { heading() })

@Composable
private fun TopicCard(t: Topic, mine: String?, startOpen: Boolean) {
    var open by remember { mutableStateOf(startOpen) }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground) {
        Column {
            Row(Modifier.fillMaxWidth().clickable { open = !open }.semantics { stateDescription = if (open) "Open" else "Closed" }.heightIn(min = 64.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Title(t.title, Modifier.weight(1f))
                Icon(if (open) AppIcons.up else AppIcons.down, null, tint = HealthColors.subtitleColor)
            }
            if (open) Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(Space.l)) {
                if (mine != null) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(HealthColors.innerSurface).padding(horizontal = 14.dp, vertical = Space.m)) {
                    Small("Your numbers"); Body(mine)
                }
                t.rules.forEach { RuleText(it) }
            }
        }
    }
}

@Composable
private fun RuleText(r: HowItWorks.Rule) = Column {
    val links = LocalUriHandler.current
    Text(if (r.research) "Research" else "Our choice", color = if (r.research) HealthColors.onTile else HealthColors.titleColor, fontSize = TypeScale.caption, fontWeight = FontWeight.Medium,
        modifier = Modifier.background(if (r.research) HealthColors.tile else HealthColors.innerSurface, CircleShape).padding(horizontal = 10.dp, vertical = 2.dp))
    Body(r.text, Modifier.padding(top = Space.s))
    Small(r.why, Modifier.padding(top = 2.dp))
    if (r.link != null) TextButton(onClick = { runCatching { links.openUri(r.link) } }, contentPadding = PaddingValues(0.dp), modifier = Modifier.heightIn(min = 48.dp)) {
        Text(if (r.research) "Read the source" else "Read more", color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
    }
}
