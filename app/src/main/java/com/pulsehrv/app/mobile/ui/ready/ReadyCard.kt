package com.pulsehrv.app.mobile.ui.ready

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.HowItWorks
import com.pulsehrv.app.mobile.insights.NightHrv
import com.pulsehrv.app.mobile.insights.Ready
import com.pulsehrv.app.mobile.insights.ReadyCheck
import com.pulsehrv.app.mobile.insights.ReadyCheck.Level
import com.pulsehrv.app.mobile.insights.ReadyCheck.Mark
import com.pulsehrv.app.mobile.ui.common.*
import com.pulsehrv.app.mobile.ui.guide.InfoButton

@Composable
private fun colourOf(l: Level): Color = when (l) { Level.EASY -> HealthColors.neutral; Level.NORMAL -> HealthColors.teal; Level.HARD -> HealthColors.zones[1] }

/** "Ready for exercise?" at the top of Today: the answer and what to do. What it came from folds away (owner, 26 Dec 2026). */
@Composable
internal fun ReadyCard(r: Ready, modifier: Modifier = Modifier, startOpen: Boolean = false) {
    var more by rememberSaveable { mutableStateOf(startOpen) }
    PageCard(modifier) {
        Text("Ready for exercise?", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.semantics { heading() })
        Row(verticalAlignment = Alignment.CenterVertically) {
            when (r) {
                is Ready.Learning -> Word("Learning your normal", HealthColors.titleColor, Modifier.weight(1f, fill = false))
                is Ready.NoReading -> Word("No answer yet", HealthColors.titleColor, Modifier.weight(1f, fill = false))
                is Ready.Verdict -> Word(r.level.word, colourOf(r.level), Modifier.weight(1f, fill = false))
            }
            InfoButton(HowItWorks.Topic.ADVICE, "How this is decided")
        }
        when (r) {
            is Ready.Learning -> {
                val unit = if (r.camera) "mornings" else "nights"
                Body("${r.done} of ${NightHrv.MIN_NIGHTS} $unit done. The advice starts once PulseHRV knows your normal.", Modifier.padding(top = Space.xs))
                Progress(r.done / NightHrv.MIN_NIGHTS.toFloat(), Modifier.padding(top = Space.m))
            }
            is Ready.NoReading -> Body(r.why, Modifier.padding(top = Space.xs))
            is Ready.Verdict -> {
                Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Level.entries.forEach { l ->
                        val on = l == r.level
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(if (on) colourOf(l) else HealthColors.track))
                            Text(l.word, color = if (on) HealthColors.titleColor else HealthColors.subtitleColor, fontSize = TypeScale.caption,
                                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, textAlign = TextAlign.Center, modifier = Modifier.padding(top = Space.xs))
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().padding(top = Space.m).clip(RoundedCornerShape(16.dp)).background(HealthColors.innerSurface).padding(horizontal = 14.dp, vertical = Space.m)) {
                    Body(r.reason); Body(r.tip)
                }
                Row(Modifier.fillMaxWidth().padding(top = Space.xs).clickable { more = !more }.semantics { stateDescription = if (more) "Open" else "Closed" }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("What it is based on", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
                    Icon(if (more) AppIcons.up else AppIcons.down, null, tint = HealthColors.subtitleColor)
                }
                if (more) Checks(r.checks)
            }
        }
    }
}

@Composable
private fun Word(text: String, colour: Color, modifier: Modifier = Modifier) = Text(text, color = colour, fontSize = TypeScale.display, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold, modifier = modifier)

@Composable
internal fun Progress(part: Float, modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(HealthColors.track).clearAndSetSemantics { }) {
    Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(HealthColors.teal))
}

@Composable
private fun Checks(list: List<ReadyCheck.Check>) = list.forEach { c ->
    val (icon, tint, said) = when (c.mark) {
        Mark.FINE -> Triple(AppIcons.check, HealthColors.teal, "Fine")
        Mark.NOT_FINE -> Triple(AppIcons.down, HealthColors.moderate, "Not fine")
        Mark.UNKNOWN -> Triple(AppIcons.minus, HealthColors.subtitleColor, "Not known")
    }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp).semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(HealthColors.innerSurface), contentAlignment = Alignment.Center) { Icon(icon, said, tint = tint, modifier = Modifier.size(20.dp)) }
        Column(Modifier.weight(1f)) {
            Text(c.name, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, lineHeight = 21.sp)
            Small(c.detail)
        }
        Text(c.value, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
    }
}
