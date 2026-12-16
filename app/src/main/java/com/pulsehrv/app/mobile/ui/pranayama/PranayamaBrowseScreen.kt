package com.pulsehrv.app.mobile.ui.pranayama

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.BreathTimeline
import com.pulsehrv.app.mobile.pranayama.PranayamaCatalog
import com.pulsehrv.app.mobile.pranayama.PranayamaRecommender
import com.pulsehrv.app.mobile.pranayama.RecommendInput
import com.pulsehrv.app.mobile.pranayama.SessionConfig
import java.util.Calendar

private val CONTEXTS = listOf("Morning Rest", "Work Focus", "Exercise", "High Stress", "Before Sleep", "Poor Sleep", "Impulse Control", "Quick Reset")

/** All 24 practices. Picking "what's going on" puts the best fits first; ones not advised now are marked. */
@Composable
fun PranayamaBrowseScreen(sessions: List<MeasurementSession>, onBack: () -> Unit, onOpen: (String) -> Unit) {
    BackHandler(onBack = onBack)
    var context by remember { mutableStateOf<String?>(null) }
    val input = remember(sessions, context) {
        RecommendInput.from(sessions, System.currentTimeMillis(), Calendar.getInstance().get(Calendar.HOUR_OF_DAY), context)
    }
    val ranked = remember(input) { PranayamaRecommender.rankPractices(input) }
    val list = if (context == null) PranayamaCatalog.all else ranked + PranayamaCatalog.all.filter { it !in ranked }

    Column(Modifier.fillMaxSize().background(HealthColors.background).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(Space.s), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = HealthColors.titleColor) }
            Text("Breathing practices", color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold)
        }
        LazyRow(contentPadding = PaddingValues(horizontal = Space.l), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            items(CONTEXTS) { t ->
                FilterChip(selected = context == t, onClick = { context = if (context == t) null else t }, label = { Text(t) })
            }
        }
        LazyColumn(contentPadding = PaddingValues(Space.l), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            items(list, key = { it.id }) { p ->
                val ok = PranayamaRecommender.allowed(p, input)
                val cfg = SessionConfig(p)
                val first = BreathTimeline.build(cfg.copy(cycles = 1)).firstOrNull()?.cycleSec ?: emptyList()
                Surface(onClick = { onOpen(p.id) }, shape = RoundedCornerShape(12.dp), color = HealthColors.cardBackground,
                    border = BorderStroke(1.dp, if (context != null && p == ranked.firstOrNull()) HealthColors.teal else HealthColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(Space.m)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(p.name, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            if (context != null && p == ranked.firstOrNull()) Text("Best fit", color = HealthColors.teal, fontSize = TypeScale.caption)
                        }
                        Text("${cfg.cycles} cycles · ${BreathTimeline.durationText(BreathTimeline.totalSec(cfg))}" +
                            if (p.isMultiStage) " · ${p.stages.size} stages" else " · ${BreathTimeline.ratioText(first)} s",
                            color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                        Text(p.tags.joinToString(" · "), color = HealthColors.captionColor, fontSize = TypeScale.caption)
                        if (!ok) Text("◆ Not advised right now", color = HealthColors.moderate, fontSize = TypeScale.caption)
                    }
                }
            }
        }
    }
}
