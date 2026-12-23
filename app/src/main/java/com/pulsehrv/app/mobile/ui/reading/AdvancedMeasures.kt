package com.pulsehrv.app.mobile.ui.reading

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.*
import com.pulsehrv.app.mobile.insights.ReadingScores
import java.util.*
import kotlin.math.roundToInt

/** Specialist measures, each with one plain line. */
@Composable
fun AdvancedMeasures(s: MeasurementSession, b: ReadingInsights.Baseline? = null) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(HealthColors.innerSurface).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            fun f(v: Float, unit: String) = if (v > 0f) "%.1f".format(v) + unit else "n/a"
            val cv = ReadingScores.cvPct(s.sdnnStandard, s.meanIbiMs) ?: 0f
            val score = ReadingScores.hrvScore(s.rmssdStandard)
            val rest = b?.let { ReadingScores.restSharePct(s.rmssdStandard, s.heartRateAvg.toFloat(), s.baevskySi, it.rmssd, it.hr, it.si) }
            val inNormal = b?.let {
                ReadingScores.inNormalCount(listOf(
                    s.rmssdStandard to it.rmssd, s.sdnnStandard to it.sdnn, s.heartRateAvg.toFloat() to it.hr,
                    s.baevskySi to it.si, s.breathingRateAvg to it.breathing
                ))
            }
            listOfNotNull(
                Triple("HRV score", score?.let { "$it / 100 · ${ReadingScores.hrvScoreWord(it)}" } ?: "n/a", "RMSSD on a 0 to 100 scale (natural log), the way Elite HRV shows it. Most adults at rest sit between 50 and 70."),
                rest?.let { Triple("Rest vs alert", "$it% rest · ${100 - it}% alert", ReadingScores.balanceSentence(it) + " 50/50 means the same balance as your normal.") },
                inNormal?.takeIf { it.second > 0 }?.let { Triple("Measures in your normal", "${it.first} of ${it.second}", "RMSSD, SDNN, heart rate, stress index and breathing within 20% of your normal.") },
                Triple("Mean beat interval", if (s.meanIbiMs > 0) "${s.meanIbiMs} ms" else "n/a", "Average time between beats; 60000 divided by it is your heart rate."),
                Triple("pNN50", "%.0f%%".format(s.pnn50Standard), "Share of beat pairs that differ by more than 50 ms. Higher means more relaxed."),
                Triple("Mode", if (s.modaMs > 0) "${s.modaMs} ms" else "n/a", "The most common beat interval in the reading."),
                Triple("AMo50", f(s.amo50Pct, "%"), "How many beats sit at the most common interval. High values mean a rigid, stressed rhythm."),
                Triple("MxDMn", f(s.mxdmnSec * 1000f, " ms"), if (s.mathsVersion >= com.pulsehrv.app.HrvMaths.VERSION) "Spread of beat lengths (the middle 95 %, so one odd beat can't skew it). Wider usually means more flexibility." else "Spread between the longest and shortest beat. Wider usually means more flexibility."),
                Triple("CV", f(cv, "%"), "SDNN as a share of the mean interval, so people with different heart rates can be compared."),
                Triple("Stress index (Baevsky)", if (s.baevskySi > 0f) "${s.baevskySi.roundToInt()}" else "n/a", if (s.mathsVersion >= com.pulsehrv.app.HrvMaths.VERSION) "Combines Mode, AMo50 and MxDMn. About 60 to 175 at rest." else "Combines Mode, AMo50 and MxDMn. About 50 to 150 at rest."),
                Triple("LF/HF", if (s.lfHfRatio > 0f) "%.2f".format(s.lfHfRatio) else "n/a", "Low- to high-frequency power. A supporting hint of balance only."),
                Triple("Coherence", if (s.coherenceScore > 0) "${s.coherenceScore}" else "n/a", "How smooth and wave-like your rhythm is; slow breathing raises it."),
                Triple("Beats used", "${s.validIbiCount} of ${s.rawIbiCount}", "Clean beats kept after the artifact filter.")
            ).forEach { (name, value, line) ->
                Row {
                    Text(name, color = HealthColors.titleColor, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(value, color = HealthColors.teal, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold)
                }
                Text(line, color = HealthColors.bodyColor, fontSize = TypeScale.caption, lineHeight = 18.sp)
            }
    }
}
