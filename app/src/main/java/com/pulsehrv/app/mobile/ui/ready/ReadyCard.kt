package com.pulsehrv.app.mobile.ui.ready

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.PersonalNormal
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.Ready
import com.pulsehrv.app.mobile.insights.ReadyCheck
import com.pulsehrv.app.mobile.insights.ReadyCheck.Level
import com.pulsehrv.app.mobile.insights.ReadyCheck.Mark
import com.pulsehrv.app.mobile.ui.common.*
import com.pulsehrv.app.mobile.ui.today.NormalStrip

@Composable
private fun colourOf(l: Level): Color = when (l) { Level.EASY -> HealthColors.neutral; Level.NORMAL -> HealthColors.teal; Level.HARD -> HealthColors.zones[1] }

/** "Ready for exercise?" at the top of Today. */
@Composable
internal fun ReadyCard(r: Ready, modifier: Modifier = Modifier) {
    var why by remember { mutableStateOf(false) }
    PageCard(modifier) {
        Text("Ready for exercise?", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.semantics { heading() })
        when (r) {
            is Ready.Learning -> {
                Word("Learning your usual", HealthColors.titleColor)
                Body("${r.done} of ${ReadyCheck.MORNINGS} mornings done. The answer starts once PulseHRV knows your usual morning HRV.", Modifier.padding(top = Space.xs))
                Progress(r.done / ReadyCheck.MORNINGS.toFloat(), Modifier.padding(top = Space.m))
            }
            Ready.NoReading -> {
                Word("No answer yet", HealthColors.titleColor)
                Body("No clear morning reading today. Take one now, before you exercise.", Modifier.padding(top = Space.xs))
            }
            is Ready.Verdict -> {
                Word(r.level.word, colourOf(r.level))
                Row(Modifier.fillMaxWidth().padding(top = Space.s).clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Level.entries.forEach { l ->
                        val on = l == r.level
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(if (on) colourOf(l) else HealthColors.track))
                            Text(l.word, color = if (on) HealthColors.titleColor else HealthColors.subtitleColor, fontSize = TypeScale.caption,
                                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, textAlign = TextAlign.Center, modifier = Modifier.padding(top = Space.xs))
                        }
                    }
                }
                Checks(r.checks)
                Column(Modifier.fillMaxWidth().padding(top = Space.l).clip(RoundedCornerShape(16.dp)).background(HealthColors.innerSurface).padding(horizontal = 14.dp, vertical = Space.m)) {
                    Body(r.reason); Body(r.tip)
                }
                TextButton(onClick = { why = true }, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = Space.xs).heightIn(min = 48.dp)) {
                    Text("How this is decided", color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
    if (why && r is Ready.Verdict) FullPage("How this is decided", { why = false }) { WhyContent(r) }
}

@Composable
private fun Word(text: String, colour: Color) = Text(text, color = colour, fontSize = TypeScale.display, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))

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

/** The page behind the card: this morning on the user's range, the checks and the rule in words. */
@Composable
internal fun ColumnScope.WhyContent(r: Ready.Verdict) {
    PageCard {
        Head("Morning HRV")
        Text("${r.hrv} ms", color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = Space.xs))
        NormalStrip(r.hrv.toFloat(), PersonalNormal.Range(r.low.toFloat(), r.high.toFloat(), 0), HealthColors.teal, HealthColors.cardBackground, Modifier.fillMaxWidth().padding(top = Space.s))
        Small("Shaded: your usual, ${r.low} to ${r.high} ms. It is the middle half of your clear readings at this time of day in the last 30 days.", Modifier.padding(top = Space.s))
    }
    PageCard { Head("The checks"); Checks(r.checks) }
    PageCard {
        Head("The rule")
        Rule(Level.HARD, "Every check is known and fine.")
        Rule(Level.NORMAL, "HRV is fine, but one other check is not, or is not known. Also when HRV is far above your usual.")
        Rule(Level.EASY, "HRV is below your usual, or both other checks are not fine, or you noted Unwell today, even when HRV is good.")
        Small("Sleep is not fine when it is more than ${ReadyCheck.SHORT_SLEEP_MIN} minutes under your usual. Effort is not fine when yesterday was above your usual workout day.", Modifier.padding(top = Space.m))
    }
    Small("A fitness guide, not medical advice. If you feel unwell, trust how you feel.", Modifier.padding(horizontal = Space.xs))
}

@Composable
private fun Head(text: String) = Text(text, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium, modifier = Modifier.semantics { heading() })

@Composable
private fun Rule(l: Level, text: String) = Row(Modifier.fillMaxWidth().padding(top = Space.m).semantics(mergeDescendants = true) { }, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
    Text(l.word, color = colourOf(l), fontSize = TypeScale.body, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.widthIn(min = 64.dp))
    Body(text, Modifier.weight(1f))
}
