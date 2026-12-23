package com.pulsehrv.app.mobile

/** Shape that goes with each tone, so status never depends on colour alone. */
fun toneSymbol(t: ReadingInsights.Tone) = when (t) {
    ReadingInsights.Tone.GOOD -> "●"
    ReadingInsights.Tone.MID -> "◆"
    ReadingInsights.Tone.LOW -> "▲"
}
