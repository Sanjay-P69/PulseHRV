package com.pulsehrv.app.mobile.ui.strap

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.strap.StrapLink

/** Seconds spent looking for the strap, then again before the watch starts (owner, 28 Dec 2026). */
internal const val STRAP_WAIT_SECONDS = 10

/** The one-tap button's steps: look for the strap, warn that the watch will measure, or say why it cannot. */
internal enum class FallbackStep { LOOKING, NOT_FOUND, CHECKING, WATCH_NOT_READY }

/** Why the strap is not being used. */
internal fun strapReason(link: StrapLink.State, contact: Boolean): String = when {
    link == StrapLink.State.BLUETOOTH_OFF -> "Bluetooth is off"
    link == StrapLink.State.CONNECTED && !contact -> "The strap does not feel your skin"
    else -> "Strap not found"
}

@Composable
internal fun FallbackView(
    step: FallbackStep, secondsLeft: Int, reason: String, watchBlocker: String?, hasWatch: Boolean,
    onNow: () -> Unit, onCancel: () -> Unit
) = Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.m)) {
    val headline = when (step) {
        FallbackStep.LOOKING -> "Looking for your strap"
        FallbackStep.NOT_FOUND -> "$reason. Taking the reading on the watch only."
        FallbackStep.CHECKING -> "Checking the watch…"
        FallbackStep.WATCH_NOT_READY -> watchBlocker?.let { "$it." } ?: "The watch is ready now."
    }
    Text(headline, color = HealthColors.titleColor, fontSize = TypeScale.headline, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    if (step == FallbackStep.LOOKING || step == FallbackStep.NOT_FOUND) {
        Text("$secondsLeft", color = HealthColors.titleColor, fontSize = 64.sp, fontWeight = FontWeight.Medium)
        Text(if (step == FallbackStep.LOOKING) "seconds" else "seconds until the watch starts", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
    }
    if (step == FallbackStep.NOT_FOUND) Text("Sit still and rest your arm.", color = HealthColors.titleColor, fontSize = TypeScale.body)
    if (step == FallbackStep.WATCH_NOT_READY && watchBlocker != null) Text("Then tap Try again.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
    if (hasWatch && step != FallbackStep.CHECKING) Big(
        when (step) {
            FallbackStep.LOOKING, FallbackStep.CHECKING -> "Use the watch now"
            FallbackStep.NOT_FOUND -> "Start now"
            FallbackStep.WATCH_NOT_READY -> "Try again"
        }, onNow
    )
    TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Text("Cancel", color = HealthColors.teal, fontSize = TypeScale.body)
    }
}
