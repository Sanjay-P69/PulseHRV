package com.pulsehrv.app.mobile.ui.strap

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.MeasurementSession
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.strap.StrapPairs
import kotlin.math.abs
import kotlin.math.roundToInt

private fun figures(s: MeasurementSession) = "HRV ${s.rmssdStandard.roundToInt()} ms · heart ${s.heartRateAvg} bpm"

/** The strap reading beside the watch reading of the same moment. */
@Composable
internal fun Result(strap: MeasurementSession, watch: MeasurementSession?, difference: StrapPairs.Difference?, hasWatch: Boolean, onAgain: () -> Unit) {
    Text("Polar H10", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
    Text(figures(strap), color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold)
    Say(if (strap.isLowQuality) "Weak signal: this one is not counted." else "Saved. This is the reading that counts.")
    if (watch != null) {
        Text("Watch, same time", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
        Say(figures(watch) + if (watch.isLowQuality) " (weak signal)" else "")
    } else if (hasWatch) Say("The watch reading has not arrived yet. It appears here when it does.", small = true)
    difference?.let {
        val way = if (it.rmssdMs == 0) "the same as" else "${abs(it.rmssdMs)} ms ${if (it.rmssdMs > 0) "higher than" else "lower than"}"
        Say("Over ${it.pairs} side-by-side ${if (it.pairs == 1) "reading" else "readings"}, the strap reads $way the watch on average." +
            if (it.pairs < 10) " Take 10 before judging." else "", small = true)
    }
    Big("Take another", onAgain)
}
