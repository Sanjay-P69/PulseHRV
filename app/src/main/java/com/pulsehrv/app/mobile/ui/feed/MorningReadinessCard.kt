package com.pulsehrv.app.mobile.ui.feed

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.insights.NightInsight

/** Top of the Feed in the morning: last night in one sentence plus two plain action chips. */
@Composable
fun MorningReadinessCard(night: NightInsight.Summary) {
    val r = NightInsight.readiness(night)
    val color = when (r.tone) {
        NightInsight.Tone.GOOD -> HealthColors.optimal
        NightInsight.Tone.MID -> HealthColors.moderate
        NightInsight.Tone.LOW -> HealthColors.strained
        NightInsight.Tone.NONE -> HealthColors.subtitleColor
    }
    Surface(
        shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder), modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("This morning", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            Text(night.title, color = color, fontSize = TypeScale.title, fontWeight = FontWeight.Bold)
            Text(r.sentence, color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 20.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionChip("Activity", r.activity, color, Modifier.weight(1f))
                ActionChip("Daily load", r.load, color, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ActionChip(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(HealthColors.innerSurface).padding(10.dp)) {
        Text(label, color = HealthColors.captionColor, fontSize = TypeScale.caption)
        Text(value, color = color, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
    }
}
