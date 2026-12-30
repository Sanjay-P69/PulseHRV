package com.pulsehrv.app.mobile.ui.reading

import com.pulsehrv.app.mobile.TypeScale

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.HrvMethods
import com.pulsehrv.app.MethodResult
import com.pulsehrv.app.mobile.HealthColors
import kotlin.math.roundToInt

/**
 * The same reading worked out by each HRV method, one row per method, so the methods can be
 * compared (and later one picked as the default). Draws only; numbers come from HrvMethods.
 */
@Composable
fun MethodComparison(results: List<MethodResult>, beatSource: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Compare methods", color = HealthColors.titleColor, fontWeight = FontWeight.Bold, fontSize = TypeScale.body)
        val used = if (beatSource == HrvMethods.SOURCE_PULSE) "our beat finder" else "the watch's own beats"
        Text("The same reading, worked out two ways. This reading's numbers come from $used.",
            color = HealthColors.captionColor, fontSize = TypeScale.caption)
        Row(Modifier.fillMaxWidth()) {
            Text("", Modifier.weight(1f))
            for (h in listOf("RMSSD", "SDNN", "HR", "Kept")) Cell(h, header = true)
        }
        for (r in results) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Text(r.method.title, Modifier.weight(1f), color = HealthColors.bodyColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                    if (r.available) {
                        Cell("${r.rmssd.roundToInt()}")
                        Cell("${r.sdnn.roundToInt()}")
                        Cell("${r.heartRate}")
                        Cell("${r.qualityPct}%")
                    } else {
                        Text("No data", color = HealthColors.captionColor, fontSize = TypeScale.caption)
                    }
                }
                Text(
                    if (r.available && r.isLowQuality) r.method.explain + " Low quality on this reading." else r.method.explain,
                    color = HealthColors.captionColor, fontSize = TypeScale.caption
                )
                if (!r.available) Text(
                    "Readings taken before this update don't have it.",
                    color = HealthColors.captionColor, fontSize = TypeScale.caption, modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Text("RMSSD and SDNN in ms, HR in beats per minute. Kept = share of beats left after cleaning.",
            color = HealthColors.captionColor, fontSize = TypeScale.caption)
    }
}

@Composable
private fun Cell(text: String, header: Boolean = false) {
    Text(
        text, Modifier.width(58.dp), textAlign = TextAlign.End, maxLines = 1, softWrap = false,
        color = if (header) HealthColors.captionColor else HealthColors.bodyColor,
        fontSize = if (header) TypeScale.caption else TypeScale.body,
        fontWeight = if (header) FontWeight.Normal else FontWeight.SemiBold
    )
}
