package com.pulsehrv.app.mobile.ui.strap

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.strap.StrapPairs
import kotlin.math.abs
import kotlin.math.roundToInt

/** The strap reading and the watch reading of the same moment, side by side. */
@Composable
internal fun Result(strap: MeasurementSession, watch: MeasurementSession?, difference: StrapPairs.Difference?, hasWatch: Boolean, onAgain: () -> Unit) {
    Both("", "Strap", if (hasWatch || watch != null) "Watch" else null, head = true)
    val waiting = if (watch == null) "–" else null
    fun row(name: String, value: (MeasurementSession) -> String) = Triple(name, value(strap), if (hasWatch || watch != null) watch?.let(value) ?: waiting else null)
    listOf(row("HRV, ms") { "${it.rmssdStandard.roundToInt()}" }, row("Heart, bpm") { "${it.heartRateAvg}" }, row("SDNN, ms") { "${it.sdnnStandard.roundToInt()}" })
        .forEach { Both(it.first, it.second, it.third) }
    Say(if (strap.isLowQuality) "Weak strap signal: it is not counted." else "Saved. The strap figure is the one that counts.")
    if (watch?.isLowQuality == true) Say("The watch signal was weak.", small = true)
    else if (watch == null && hasWatch) Say("The watch reading has not arrived yet. It appears here when it does.", small = true)
    difference?.let {
        val way = if (it.rmssdMs == 0) "the same as" else "${abs(it.rmssdMs)} ms ${if (it.rmssdMs > 0) "higher than" else "lower than"}"
        Say("Over ${it.pairs} side-by-side ${if (it.pairs == 1) "reading" else "readings"}, the strap reads $way the watch on average." +
            if (it.pairs < 10) " Take 10 before judging." else "", small = true)
    }
    Big("Take another", onAgain)
}

@Composable
private fun Both(name: String, strap: String, watch: String?, head: Boolean = false) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    val size = if (head) TypeScale.body else TypeScale.headline
    Text(name, color = HealthColors.subtitleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1.2f))
    Text(strap, color = HealthColors.titleColor, fontSize = size, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
    watch?.let { Text(it, color = HealthColors.titleColor, fontSize = size, modifier = Modifier.weight(1f)) }
}
