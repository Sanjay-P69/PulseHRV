package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.*
import com.pulsehrv.app.mobile.ui.common.BackBar
import kotlinx.coroutines.delay

/**
 * Five seconds to settle before the first breath: the hand position, large, with how to hold it. "Wait" stops the count
 * until "Start now". No benefits here: only what to do.
 */
@Composable
fun GetReady(config: SessionConfig, mudra: Mudra?, onBack: () -> Unit, onGo: () -> Unit) {
    var left by remember { mutableIntStateOf(READY_SEC) }
    var waiting by remember { mutableStateOf(false) }
    LaunchedEffect(waiting) { while (!waiting && left > 0) { delay(1000); left-- }; if (!waiting && left <= 0) onGo() }
    val p = config.practice
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        BackBar(p.name, onBack, strong = true) {
            Text(if (p.isMultiStage) "${config.passes} ${if (config.passes == 1) "set" else "sets"}" else "${config.cycles} breaths", color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.padding(end = 8.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (waiting) "Take your time" else "Get ready", color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.Medium)
            Box(Modifier.padding(top = 12.dp).size(120.dp).clip(CircleShape).background(HealthColors.measure).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = if (waiting) "Waiting" else "$left seconds" },
                contentAlignment = Alignment.Center) {
                Text(if (waiting) "…" else "$left", color = HealthColors.onMeasure, fontSize = 64.sp, fontWeight = FontWeight.SemiBold, style = TextStyle(fontFeatureSettings = "tnum"))
            }
            if (mudra != null) {
                MudraPicture(mudra, Modifier.padding(top = 20.dp).fillMaxWidth(0.7f).aspectRatio(1f), ring = true, turn = true)
                Text(mudra.name, color = HealthColors.titleColor, fontSize = TypeScale.section, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp))
                (MudraInfos.of(mudra.id)?.howTo ?: mudra.steps).take(3).forEachIndexed { i, line ->
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(HealthColors.tile), contentAlignment = Alignment.Center) { Text("${i + 1}", color = HealthColors.onTile, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
                        Text(line, color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 22.sp, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            } else Text("Sit tall, shoulders loose, and breathe normally.", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(top = 24.dp))
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(onClick = { waiting = !waiting }, modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = HealthColors.tile, contentColor = HealthColors.onTile)) { Text(if (waiting) "Count again" else "Wait", fontSize = TypeScale.title) }
            Button(onClick = onGo, modifier = Modifier.weight(1f).heightIn(min = 56.dp), colors = ButtonDefaults.buttonColors(containerColor = HealthColors.teal, contentColor = HealthColors.onAccent)) {
                Text("Start now", fontSize = TypeScale.title, fontWeight = FontWeight.Medium)
            }
        }
    }
}

private const val READY_SEC = 5
