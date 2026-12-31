package com.pulsehrv.app.mobile.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.strap.StrapLink
import com.pulsehrv.app.mobile.strap.savedStrap
import com.pulsehrv.app.mobile.ui.common.AppIcons
import kotlinx.coroutines.delay

/** [touching]: the strap says it feels skin. Null [bpm] = nothing is arriving. */
data class StrapShown(val bpm: Int?, val touching: Boolean = true, val connecting: Boolean = false, val setUp: Boolean = true)

private var seenAt by mutableLongStateOf(0L)

/** The strap sent a heart beat in the last minute, so it is on and near. */
fun strapSeenLately(now: Long = System.currentTimeMillis()) = now - seenAt < 60_000

/** Listens for the strap for as long as this is on screen; true once it has sent a heart beat. */
@Composable
fun rememberStrapHere(): Boolean {
    val context = LocalContext.current
    val address = savedStrap(context)
    DisposableEffect(address) {
        val link = address?.let { a ->
            StrapLink(context.applicationContext) { p -> if (p.bpm > 0 && p.contact) seenAt = System.currentTimeMillis() }.also { it.connect(a) }
        }
        onDispose { link?.close() }
    }
    return address != null && strapSeenLately()
}

/** The strap's state while Today is in front. The link is let go when it is not. */
@Composable
fun rememberStrapShown(): StrapShown {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var front by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) front = true else if (e == Lifecycle.Event.ON_PAUSE) front = false }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    val address = savedStrap(context) ?: return StrapShown(null, setUp = false)
    var last by remember { mutableStateOf<Pair<StrapShown, Long>?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var link by remember { mutableStateOf<StrapLink?>(null) }
    var since by remember { mutableLongStateOf(System.currentTimeMillis()) }
    DisposableEffect(front, address) {
        since = System.currentTimeMillis()
        val made = if (!front) null else StrapLink(context.applicationContext) { p ->
            last = StrapShown(p.bpm.takeIf { it > 0 && p.contact }, p.contact) to System.currentTimeMillis()
            if (p.bpm > 0 && p.contact) seenAt = System.currentTimeMillis()
        }.also { it.connect(address) }
        link = made
        onDispose { made?.close(); link = null }
    }
    LaunchedEffect(front) {
        while (front) {
            delay(2_000); now = System.currentTimeMillis()
            // Bluetooth switched off and on again from the shade: connect again.
            link?.let { if (it.state.value == StrapLink.State.BLUETOOTH_OFF || it.state.value == StrapLink.State.IDLE) it.connect(address) }
        }
    }
    return last?.takeIf { now - it.second < 8_000 }?.first ?: StrapShown(null, connecting = now - since < 8_000)
}

internal fun strapWords(s: StrapShown) = when {
    !s.setUp -> "Chest strap not set up on this phone yet."
    s.bpm != null -> "Chest strap connected, heart ${s.bpm} bpm"
    !s.touching -> "Chest strap found, but it does not feel your skin. Wet its pads."
    s.connecting -> "Looking for the chest strap…"
    else -> "Chest strap not connected. Wet its pads and put it on."
}

/** Green when beats arrive, grey otherwise. Tap: what it means. */
@Composable
internal fun StrapSymbol(s: StrapShown, onSetUp: () -> Unit = {}) {
    var open by remember { mutableStateOf(false) }
    // Two colours only (owner, 27 Dec 2026): green connected, grey not. Tapping says why.
    val fg = if (s.bpm != null) HealthColors.optimal else HealthColors.subtitleColor
    val words = strapWords(s)
    Box {
        Box(Modifier.size(48.dp).clip(CircleShape).background(fg.copy(alpha = 0.18f)).clickable(onClickLabel = "Strap status") { open = true }
            .semantics { contentDescription = words }, contentAlignment = Alignment.Center) {
            Icon(AppIcons.pulse, contentDescription = null, tint = fg, modifier = Modifier.size(26.dp))
        }
        DropdownMenu(open, onDismissRequest = { open = false }, containerColor = HealthColors.cardBackground) {
            Text(words, color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.padding(horizontal = Space.l, vertical = Space.s).widthIn(max = 260.dp))
            androidx.compose.material3.DropdownMenuItem(text = { Text(if (s.setUp) "Open strap screen" else "Connect the strap", color = HealthColors.teal, fontSize = TypeScale.body) }, onClick = { open = false; onSetUp() })
        }
    }
}
