package com.pulsehrv.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.Text
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Round screen with black background, the clock at the top, and slots for ring, content and edge button. */
@Composable
internal fun WatchScaffold(
    showTime: Boolean = true,
    ring: (@Composable () -> Unit)? = null,
    edgeButton: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    Box(Modifier.fillMaxSize().background(WatchTheme.background)) {
        ring?.invoke()
        if (showTime) ClockText(Modifier.align(Alignment.TopCenter).padding(top = 9.dp))
        content()
        edgeButton?.invoke(this)
    }
}

@Composable
internal fun ClockText(modifier: Modifier = Modifier) {
    val fmt = remember { SimpleDateFormat("h:mm", Locale.getDefault()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(10_000L); now = System.currentTimeMillis() } }
    Text(fmt.format(Date(now)), modifier = modifier, style = WatchTheme.bodyMedium, color = WatchTheme.onSurfaceVariant)
}

/** Centred content area that clears the clock at the top and the edge button at the bottom. */
@Composable
internal fun BoxScope.CenterContent(top: Dp = 28.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = top, bottom = 62.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        content = content
    )
}

/**
 * Ring round the bezel with a 130° gap at the bottom, above the edge button.
 * [progress] 0..1 fills it from the lower left, clockwise; null draws the empty track only.
 */
@Composable
internal fun BezelRing(progress: Float?, color: Color) {
    Canvas(Modifier.fillMaxSize().padding(4.dp)) {
        val w = 5.dp.toPx()
        val inset = w / 2
        val topLeft = Offset(inset, inset)
        val sz = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
        drawArc(WatchTheme.surfaceContainerHigh, 155f, 230f, false, topLeft, sz, style = Stroke(w, cap = StrokeCap.Round))
        if (progress != null && progress > 0f) {
            drawArc(color, 155f, 230f * progress.coerceIn(0f, 1f), false, topLeft, sz, style = Stroke(w, cap = StrokeCap.Round))
        }
    }
}

/** Short scroll indicator at the right edge, for the actions list. */
@Composable
internal fun ScrollIndicator(fraction: Float) {
    Canvas(Modifier.fillMaxSize().padding(3.dp)) {
        val w = 4.dp.toPx()
        val topLeft = Offset(w / 2, w / 2)
        val sz = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
        drawArc(WatchTheme.surfaceContainerHigh, -25f, 50f, false, topLeft, sz, style = Stroke(w, cap = StrokeCap.Round))
        drawArc(WatchTheme.onSurfaceVariant, -25f + 29f * fraction.coerceIn(0f, 1f), 21f, false, topLeft, sz, style = Stroke(w, cap = StrokeCap.Round))
    }
}

enum class EdgeStyle { FILLED, TONAL, SURFACE }

/** The main action, hugging the bottom of the round screen. */
@Composable
internal fun BoxScope.EdgeButton(
    label: String,
    onClick: () -> Unit,
    style: EdgeStyle = EdgeStyle.FILLED,
    enabled: Boolean = true
) {
    val (bg, fg) = when {
        !enabled -> WatchTheme.surfaceContainer to WatchTheme.outline
        style == EdgeStyle.TONAL -> WatchTheme.primaryContainer to WatchTheme.onPrimaryContainer
        style == EdgeStyle.SURFACE -> WatchTheme.surfaceContainer to WatchTheme.onSurface
        else -> WatchTheme.primary to WatchTheme.onPrimary
    }
    Box(Modifier.matchParentSize().padding(3.dp).clip(CircleShape)) {
        Box(
            Modifier.align(Alignment.BottomCenter)
                .size(width = 163.dp, height = 59.dp)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(bg)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.BottomCenter
        ) {
            Text(label, style = WatchTheme.labelLarge, color = fg, modifier = Modifier.padding(bottom = 22.dp))
        }
    }
}

/** Small filled shape that tells the state apart without colour: circle, diamond or triangle. */
@Composable
internal fun StateShape(state: WatchState.State, size: Dp = 12.dp) {
    val c = WatchTheme.stateColor(state)
    Canvas(Modifier.size(size)) {
        when (state.tone) {
            WatchState.Tone.GOOD -> drawCircle(c, radius = this.size.minDimension * 0.34f)
            WatchState.Tone.MID -> drawPath(Path().apply {
                moveTo(this@Canvas.size.width / 2, 0f); lineTo(this@Canvas.size.width, this@Canvas.size.height / 2)
                lineTo(this@Canvas.size.width / 2, this@Canvas.size.height); lineTo(0f, this@Canvas.size.height / 2); close()
            }, c)
            WatchState.Tone.LOW -> drawPath(Path().apply {
                moveTo(this@Canvas.size.width / 2, this@Canvas.size.height * 0.12f)
                lineTo(this@Canvas.size.width, this@Canvas.size.height * 0.88f)
                lineTo(0f, this@Canvas.size.height * 0.88f); close()
            }, c)
        }
    }
}

/** State shape + word in the state colour (titleMedium). */
@Composable
internal fun StateLabel(state: WatchState.State) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        StateShape(state)
        Text(state.title, style = WatchTheme.titleMedium, color = WatchTheme.stateColor(state))
    }
}

/** Icon in a surfaceContainer circle, for empty and problem screens. */
@Composable
internal fun IconCircle(icon: ImageVector, tint: Color) {
    Box(
        Modifier.padding(bottom = 5.dp).size(44.dp).clip(CircleShape).background(WatchTheme.surfaceContainer),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp)) }
}

/** Icon + one line of bodyMedium, e.g. live heart rate or a status line. */
@Composable
internal fun IconLine(icon: ImageVector, tint: Color, text: String, color: Color = WatchTheme.onSurface, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        Text(text, style = WatchTheme.bodyMedium, color = color)
    }
}

@Composable
internal fun HeartRateLine(bpm: Int, modifier: Modifier = Modifier) =
    IconLine(Icons.Outlined.FavoriteBorder, WatchTheme.heart, if (bpm > 0) "$bpm bpm" else "-- bpm", modifier = modifier)

@Composable
internal fun Body(text: String, color: Color = WatchTheme.onSurfaceVariant, modifier: Modifier = Modifier) =
    Text(text, style = WatchTheme.bodyMedium, color = color, textAlign = TextAlign.Center, modifier = modifier)

/** Full-width rounded row button for the actions list (filledTonal look). */
@Composable
internal fun RowButton(
    label: String,
    secondary: String? = null,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    role: Role = Role.Button,
    onClick: () -> Unit
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp))
            .background(WatchTheme.surfaceContainer).clickable(role = role, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = WatchTheme.primary, modifier = Modifier.size(16.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = WatchTheme.labelMedium, color = WatchTheme.onSurface)
            if (secondary != null) Text(secondary, style = WatchTheme.bodyMedium, color = WatchTheme.onSurfaceVariant)
        }
        trailing?.invoke()
    }
}

/** Switch thumb/track drawn to the token colours. */
@Composable
internal fun SwitchMark(checked: Boolean) {
    Box(
        Modifier.size(width = 32.dp, height = 18.dp).clip(RoundedCornerShape(9.dp))
            .background(if (checked) WatchTheme.primary else WatchTheme.surfaceContainerHigh)
            .padding(2.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(Modifier.size(14.dp).clip(CircleShape).background(if (checked) WatchTheme.onPrimary else WatchTheme.outline))
    }
}
